package com.warehouse.wcs.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 库位业务锁与任务锁的并存语义（P4-3）。
 *
 * <p>这一层的正确性直接决定门禁是否有效：业务锁只挂在 {@link Position} 上，
 * 如果 {@code casLock} 不认它，那么"库位无业务锁"这条证就是空的。</p>
 */
class PositionBusinessLockTest {

    private static Position freePosition() {
        return new Position("P1", "TEST", PositionState.FREE, "A", 1, 1, 1);
    }

    private static LocationLock holdLock() {
        return new LocationLock("L1", "P1", LocationLockType.HOLD, "盘点冻结",
                LockReleaseMode.MANUAL, null, null, "admin", System.currentTimeMillis());
    }

    private static LocationLock qcLock() {
        return new LocationLock("L2", "P1", LocationLockType.QC, "待质检判定",
                LockReleaseMode.TIME, System.currentTimeMillis() + 3_600_000L,
                "QC-20261116-001", "admin", System.currentTimeMillis());
    }

    @Test
    @DisplayName("正常路径：无业务锁时 CAS 加锁成功")
    void casLockSucceedsWhenNoBusinessLock() {
        Position position = freePosition();

        assertThat(position.casLock(PositionState.FREE, "T1")).isTrue();
        assertThat(position.getState()).isEqualTo(PositionState.LOCKED);
        assertThat(position.getLockedByTask()).isEqualTo("T1");
        assertThat(position.hasBusinessLock()).isFalse();
        assertThat(position.businessLockSummary()).isNull();
    }

    @Test
    @DisplayName("失败路径：有业务锁时 CAS 加锁被拒，且不改动状态")
    void casLockFailsWhenBusinessLockPresent() {
        Position position = freePosition();
        position.setBusinessLocks(Collections.singletonList(holdLock()));

        assertThat(position.casLock(PositionState.FREE, "T1")).isFalse();
        assertThat(position.getState()).isEqualTo(PositionState.FREE);
        assertThat(position.getLockedByTask()).isNull();
    }

    @Test
    @DisplayName("并存互不干扰：在途任务不受新补的业务锁影响，新任务被拦")
    void inFlightTaskStaysReentrantEvenIfBusinessLockAdded() {
        Position position = freePosition();
        assertThat(position.casLock(PositionState.FREE, "T1")).isTrue();

        // 任务执行期间被补打 QC 锁（质检扣留）
        position.setBusinessLocks(Collections.singletonList(qcLock()));

        // 在途任务继续走完（可重入优先于业务锁）
        assertThat(position.casLock(PositionState.LOCKED, "T1")).isTrue();
        // 新任务不得再占用
        assertThat(position.casLock(PositionState.LOCKED, "T2")).isFalse();
    }

    @Test
    @DisplayName("防御性：setBusinessLocks 做拷贝且对外不可变")
    void setBusinessLocksCopiesDefensively() {
        Position position = freePosition();
        List<LocationLock> source = new ArrayList<>();
        source.add(holdLock());

        position.setBusinessLocks(source);
        source.clear();

        assertThat(position.getBusinessLocks()).hasSize(1);
        assertThatThrownBy(() -> position.getBusinessLocks().add(qcLock()))
                .isInstanceOf(UnsupportedOperationException.class);

        position.setBusinessLocks(null);
        assertThat(position.hasBusinessLock()).isFalse();
        assertThat(position.getBusinessLocks()).isEmpty();
    }

    @Test
    @DisplayName("摘要：多把锁按类型描述用 + 连接")
    void businessLockSummaryJoinsTypeDescs() {
        Position position = freePosition();
        position.setBusinessLocks(Arrays.asList(holdLock(), qcLock()));

        assertThat(position.businessLockSummary())
                .isEqualTo(LocationLockType.HOLD.getDesc() + "+" + LocationLockType.QC.getDesc());
    }

    @Test
    @DisplayName("释放后库位恢复可用")
    void casLockSucceedsAgainAfterBusinessLockReleased() {
        Position position = freePosition();
        position.setBusinessLocks(Collections.singletonList(qcLock()));
        assertThat(position.casLock(PositionState.FREE, "T1")).isFalse();

        position.setBusinessLocks(Collections.emptyList());
        assertThat(position.casLock(PositionState.FREE, "T1")).isTrue();
    }
}
