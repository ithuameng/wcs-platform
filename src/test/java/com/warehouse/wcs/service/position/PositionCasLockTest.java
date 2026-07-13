package com.warehouse.wcs.service.position;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneType;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Position 内存 CAS 原子锁单测（纯对象，无外部依赖）。
 *
 * 覆盖数据一致性根基：
 *  - casLock：状态匹配且未锁 → 成功；状态不符/被他人锁 → 失败
 *  - casLock 可重入（同 taskId 预锁放行）
 *  - unlockAndSetState：token 匹配且 zone 合法 → 释放；否则拒绝
 *  - updatePreLockState：仅 LOCKED + token 匹配 + zone 合法
 *  - updateState：zone 非法状态被忽略
 *  - restoreLock：重启恢复活锁
 *  - 并发竞争：50 线程抢同一锁，仅 1 个成功（互斥性）
 */
class PositionCasLockTest {

    private Position free(String code, ZoneType zone) {
        return new Position(code, zone, PositionState.FREE, "A", 1, 1, 1);
    }

    @Test
    void casLock_success_whenStateMatchesAndUnlocked() {
        Position p = free("P1", ZoneType.DOCK);
        assertThat(p.casLock(PositionState.FREE, "T1")).isTrue();
        assertThat(p.getState()).isEqualTo(PositionState.LOCKED);
        assertThat(p.getLockedByTask()).isEqualTo("T1");
        assertThat(p.getPreLockState()).isEqualTo(PositionState.FREE);
    }

    @Test
    void casLock_fails_whenStateMismatch() {
        Position p = free("P1", ZoneType.DOCK);
        assertThat(p.casLock(PositionState.HAS_RACK, "T1")).isFalse();
        assertThat(p.getState()).isEqualTo(PositionState.FREE);
        assertThat(p.getLockedByTask()).isNull();
    }

    @Test
    void casLock_fails_whenLockedByOther() {
        Position p = free("P1", ZoneType.DOCK);
        p.casLock(PositionState.FREE, "T1");
        // 期望状态仍是 FREE，但实际已是 LOCKED，且 lockedBy=T1
        assertThat(p.casLock(PositionState.FREE, "T2")).isFalse();
        assertThat(p.getLockedByTask()).isEqualTo("T1");
    }

    @Test
    void casLock_reentrant_sameTaskSucceeds() {
        Position p = free("P1", ZoneType.DOCK);
        p.casLock(PositionState.FREE, "T1");
        // 编排阶段预锁后，执行阶段用同 token 再次锁定应可重入
        assertThat(p.casLock(PositionState.LOCKED, "T1")).isTrue();
    }

    @Test
    void unlockAndSetState_success_withMatchingToken() {
        Position p = free("P1", ZoneType.DOCK);
        p.casLock(PositionState.FREE, "T1");
        assertThat(p.unlockAndSetState(PositionState.HAS_RACK, "T1")).isTrue();
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK);
        assertThat(p.getLockedByTask()).isNull();
    }

    @Test
    void unlockAndSetState_fails_withWrongToken() {
        Position p = free("P1", ZoneType.DOCK);
        p.casLock(PositionState.FREE, "T1");
        assertThat(p.unlockAndSetState(PositionState.HAS_RACK, "T2")).isFalse();
        assertThat(p.getState()).isEqualTo(PositionState.LOCKED);
        assertThat(p.getLockedByTask()).isEqualTo("T1");
    }

    @Test
    void unlockAndSetState_fails_withInvalidZoneState() {
        // STORAGE 区永久禁止 HAS_RACK
        Position p = new Position("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1, 1, 1);
        p.casLock(PositionState.FREE, "T1");
        assertThat(p.unlockAndSetState(PositionState.HAS_RACK, "T1")).isFalse();
        assertThat(p.getState()).isEqualTo(PositionState.LOCKED);
    }

    @Test
    void unlockAndSetState_fails_withNullState() {
        Position p = free("P1", ZoneType.DOCK);
        p.casLock(PositionState.FREE, "T1");
        assertThat(p.unlockAndSetState(null, "T1")).isFalse();
    }

    @Test
    void updatePreLockState_success_keepsLock() {
        Position p = free("P1", ZoneType.DOCK);
        p.casLock(PositionState.FREE, "T1");
        assertThat(p.updatePreLockState(PositionState.HAS_RACK, "T1")).isTrue();
        assertThat(p.getPreLockState()).isEqualTo(PositionState.HAS_RACK);
        assertThat(p.getState()).isEqualTo(PositionState.LOCKED);
        assertThat(p.getLockedByTask()).isEqualTo("T1");
    }

    @Test
    void updatePreLockState_fails_whenNotLocked() {
        Position p = free("P1", ZoneType.DOCK);
        assertThat(p.updatePreLockState(PositionState.HAS_RACK, "T1")).isFalse();
    }

    @Test
    void updatePreLockState_fails_withWrongToken() {
        Position p = free("P1", ZoneType.DOCK);
        p.casLock(PositionState.FREE, "T1");
        assertThat(p.updatePreLockState(PositionState.HAS_RACK, "T2")).isFalse();
    }

    @Test
    void updateState_validAndInvalidZoneState() {
        Position p = new Position("S1", ZoneType.STORAGE, PositionState.FREE, "A", 1, 1, 1);
        p.casLock(PositionState.FREE, "T1");
        p.updateState(PositionState.HAS_RACK_GOODS); // STORAGE 合法
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(p.getLockedByTask()).isNull();

        Position p2 = new Position("S2", ZoneType.STORAGE, PositionState.FREE, "A", 1, 1, 1);
        p2.casLock(PositionState.FREE, "T1");
        p2.updateState(PositionState.HAS_RACK); // STORAGE 禁止，保持原状
        assertThat(p2.getState()).isEqualTo(PositionState.LOCKED);
    }

    @Test
    void restoreLock_recoversLiveLock() {
        Position p = free("P1", ZoneType.DOCK);
        p.restoreLock("T1", PositionState.HAS_RACK, 123L);
        assertThat(p.getState()).isEqualTo(PositionState.LOCKED);
        assertThat(p.getLockedByTask()).isEqualTo("T1");
        assertThat(p.getPreLockState()).isEqualTo(PositionState.HAS_RACK);
    }

    @Test
    void casLock_concurrent_mutualExclusion() throws InterruptedException {
        Position p = free("P1", ZoneType.DOCK);
        int threads = 50;
        AtomicInteger success = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        for (int i = 0; i < threads; i++) {
            final String task = "T" + i;
            new Thread(() -> {
                try {
                    start.await();
                    if (p.casLock(PositionState.FREE, task)) {
                        success.incrementAndGet();
                    }
                } catch (InterruptedException ignored) {
                } finally {
                    done.countDown();
                }
            }).start();
        }
        start.countDown();
        assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
        // 仅 1 个线程能抢到锁，保证并发互斥
        assertThat(success.get()).isEqualTo(1);
        assertThat(p.getLockedByTask()).isNotNull();
    }
}
