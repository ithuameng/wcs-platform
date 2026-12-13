package com.warehouse.wcs.service.position;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.warehouse.wcs.entity.LocationLockEntity;
import com.warehouse.wcs.mapper.LocationLockMapper;
import com.warehouse.wcs.model.LockReleaseMode;
import com.warehouse.wcs.model.LocationLock;
import com.warehouse.wcs.model.LocationLockType;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 业务锁服务单测（P4-3）：正常加锁 / 幂等 / 参数非法 / 到期释放三类路径。
 *
 * <p>DB 与库位缓存用 Mockito 替身，只验证服务自身语义：加锁是否落内存并推给
 * {@link Position}、到期是否只回收 TIME 锁、重复调用是否幂等、DB 行丢失时内存是否自愈。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LocationLockServiceTest {

    private static final String P1 = "P1";
    private static final String P2 = "P2";

    @Mock
    private LocationLockMapper lockMapper;

    @Mock
    private PositionService positionService;

    private LocationLockService service;

    @BeforeEach
    void setUp() {
        service = new LocationLockService(lockMapper, positionService);
        // 模拟数据库填充 create_time
        when(lockMapper.insert(any(LocationLockEntity.class))).thenAnswer(inv -> {
            LocationLockEntity entity = inv.getArgument(0);
            entity.setCreateTime(LocalDateTime.now());
            return 1;
        });
        when(lockMapper.delete(any(Wrapper.class))).thenReturn(1);
    }

    private Position stubPosition(String code) {
        Position position = new Position(code, "TEST", PositionState.FREE, "A", 1, 1, 1);
        when(positionService.getPosition(code)).thenReturn(position);
        return position;
    }

    // ==================== 正常路径 ====================

    @Test
    @DisplayName("加锁：落库、进内存索引、并挂到库位对象上")
    void lockPersistsAndPushesToPosition() {
        Position position = stubPosition(P1);

        LocationLock lock = service.lock(P1, LocationLockType.QC, "待质检判定",
                LockReleaseMode.TIME, System.currentTimeMillis() + 60_000L, "QC-001", "admin");

        assertThat(lock.getLockId()).isNotBlank();
        assertThat(lock.getLockType()).isEqualTo(LocationLockType.QC);
        assertThat(lock.getReleaseMode()).isEqualTo(LockReleaseMode.TIME);
        assertThat(lock.getReleaseAt()).isNotNull();
        assertThat(lock.getLockedBy()).isEqualTo("admin");

        assertThat(service.hasLock(P1)).isTrue();
        assertThat(service.summary(P1)).isEqualTo(LocationLockType.QC.getDesc());
        assertThat(service.listByLocation(P1)).hasSize(1);

        // 关键：库位对象必须同步拿到锁，否则 casLock / 门禁看不到
        assertThat(position.hasBusinessLock()).isTrue();
        assertThat(position.getBusinessLocks()).hasSize(1);
        verify(lockMapper, times(1)).insert(any(LocationLockEntity.class));
    }

    @Test
    @DisplayName("幂等：同库位+同类型+同单号重复加锁返回同一把锁，不重复落库")
    void lockIsIdempotentByRef() {
        stubPosition(P1);

        LocationLock first = service.lock(P1, LocationLockType.HOLD, "盘点冻结",
                LockReleaseMode.MANUAL, null, "STOCKTAKE-1", "admin");
        LocationLock second = service.lock(P1, LocationLockType.HOLD, "盘点冻结",
                LockReleaseMode.MANUAL, null, "STOCKTAKE-1", "admin");

        assertThat(second.getLockId()).isEqualTo(first.getLockId());
        assertThat(service.listByLocation(P1)).hasSize(1);
        verify(lockMapper, times(1)).insert(any(LocationLockEntity.class));
    }

    @Test
    @DisplayName("同库位不同类型可并存（QC + HOLD）")
    void differentTypesCoexistOnSameLocation() {
        stubPosition(P1);

        service.lock(P1, LocationLockType.QC, "待质检", LockReleaseMode.MANUAL, null, null, "admin");
        service.lock(P1, LocationLockType.HOLD, "盘点", LockReleaseMode.MANUAL, null, null, "admin");

        assertThat(service.listByLocation(P1)).hasSize(2);
        // summary 为"加锁时间倒序"拼接（最新在前），两条同毫秒内顺序不保证——只断言内容包含两种锁
        String summary = service.summary(P1);
        assertThat(summary).isNotNull();
        assertThat(summary.split("\\+")).containsExactlyInAnyOrder(
                LocationLockType.QC.getDesc(), LocationLockType.HOLD.getDesc());
    }

    @Test
    @DisplayName("MANUAL 模式即使传了释放时间也会被降级，不参与自动释放")
    void manualModeIgnoresReleaseAt() {
        stubPosition(P1);

        LocationLock lock = service.lock(P1, LocationLockType.ISOLATION, "异常货待处理",
                LockReleaseMode.MANUAL, System.currentTimeMillis() + 60_000L, null, "admin");

        assertThat(lock.getReleaseAt()).isNull();
        assertThat(lock.isExpired(Long.MAX_VALUE)).isFalse();
    }

    // ==================== 失败路径 ====================

    @Test
    @DisplayName("加锁失败：库位不存在")
    void lockRejectsUnknownLocation() {
        when(positionService.getPosition("NOPE")).thenReturn(null);

        assertThatThrownBy(() -> service.lock("NOPE", LocationLockType.HOLD, "x",
                LockReleaseMode.MANUAL, null, null, "admin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("库位不存在");
        assertThat(service.hasLock("NOPE")).isFalse();
    }

    @Test
    @DisplayName("加锁失败：TIME 模式未给释放时间")
    void lockRejectsTimeModeWithoutReleaseAt() {
        stubPosition(P1);

        assertThatThrownBy(() -> service.lock(P1, LocationLockType.HOLD, "x",
                LockReleaseMode.TIME, null, null, "admin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("必须指定释放时间");
    }

    @Test
    @DisplayName("加锁失败：释放时间已过去（加了等于没加）")
    void lockRejectsPastReleaseAt() {
        stubPosition(P1);

        assertThatThrownBy(() -> service.lock(P1, LocationLockType.HOLD, "x",
                LockReleaseMode.TIME, System.currentTimeMillis() - 1000L, null, "admin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("必须晚于当前时间");
    }

    @Test
    @DisplayName("加锁失败：锁类型为空")
    void lockRejectsNullType() {
        stubPosition(P1);

        assertThatThrownBy(() -> service.lock(P1, null, "x",
                LockReleaseMode.MANUAL, null, null, "admin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("锁类型不能为空");
    }

    // ==================== 超时 / 到期路径 ====================

    @Test
    @DisplayName("到期巡检：只回收 TIME 模式，MANUAL 即使过了时间也不动")
    void releaseExpiredReleasesOnlyTimeMode() {
        Position p1 = stubPosition(P1);
        Position p2 = stubPosition(P2);

        long now = System.currentTimeMillis();
        when(lockMapper.selectList(null)).thenReturn(Arrays.asList(
                entity("LOCK-TIME", P1, LocationLockType.QC, LockReleaseMode.TIME, now - 5_000L),
                entity("LOCK-MANUAL", P2, LocationLockType.HOLD, LockReleaseMode.MANUAL, now - 5_000L)));
        when(lockMapper.delete(any(Wrapper.class))).thenReturn(1);

        service.initLocks();
        assertThat(service.hasLock(P1)).isTrue();
        assertThat(service.hasLock(P2)).isTrue();

        service.releaseExpired();

        // TIME 到期 → 释放
        assertThat(service.hasLock(P1)).isFalse();
        assertThat(p1.hasBusinessLock()).isFalse();
        // MANUAL 的 releaseAt 只是提醒 → 保留
        assertThat(service.hasLock(P2)).isTrue();
        assertThat(p2.hasBusinessLock()).isTrue();

        verify(lockMapper, times(1)).delete(any(Wrapper.class));
    }

    @Test
    @DisplayName("未到期的 TIME 锁不会被巡检误释放")
    void releaseExpiredKeepsFutureTimeLock() {
        stubPosition(P1);
        when(lockMapper.selectList(null)).thenReturn(Collections.singletonList(
                entity("LOCK-FUTURE", P1, LocationLockType.QC, LockReleaseMode.TIME,
                        System.currentTimeMillis() + 3_600_000L)));

        service.initLocks();
        service.releaseExpired();

        assertThat(service.hasLock(P1)).isTrue();
        verify(lockMapper, times(0)).delete(any(Wrapper.class));
    }

    @Test
    @DisplayName("人工释放：DB 行已不存在时也清理内存，避免幽灵锁永久阻塞")
    void releaseCleansMemoryWhenRowAlreadyGone() {
        stubPosition(P1);
        LocationLock lock = service.lock(P1, LocationLockType.HOLD, "盘点",
                LockReleaseMode.MANUAL, null, "STOCKTAKE-2", "admin");
        when(lockMapper.delete(any(Wrapper.class))).thenReturn(0);

        boolean released = service.release(lock.getLockId(), "admin");

        assertThat(released).isFalse();
        assertThat(service.hasLock(P1)).isFalse();
    }

    @Test
    @DisplayName("按库位+类型批量释放，其他类型保持不变")
    void releaseByLocationFiltersByType() {
        stubPosition(P1);
        LocationLock qc = service.lock(P1, LocationLockType.QC, "待质检",
                LockReleaseMode.EVENT, null, "QC-9", "admin");
        service.lock(P1, LocationLockType.HOLD, "盘点", LockReleaseMode.MANUAL, null, null, "admin");
        when(lockMapper.delete(any(Wrapper.class))).thenReturn(1);

        int released = service.releaseByLocation(P1, LocationLockType.QC, "system");

        assertThat(released).isEqualTo(1);
        assertThat(service.hasLock(P1)).isTrue();
        assertThat(service.listByLocation(P1)).hasSize(1);
        assertThat(service.listByLocation(P1).get(0).getLockId()).isNotEqualTo(qc.getLockId());
        assertThat(service.summary(P1)).isEqualTo(LocationLockType.HOLD.getDesc());
    }

    private static LocationLockEntity entity(String lockId, String code, LocationLockType type,
                                             LockReleaseMode mode, Long releaseAt) {
        LocationLockEntity entity = new LocationLockEntity();
        entity.setLockId(lockId);
        entity.setLocationCode(code);
        entity.setLockType(type.name());
        entity.setReleaseMode(mode.name());
        entity.setReleaseAt(releaseAt);
        entity.setLockedBy("admin");
        entity.setCreateTime(LocalDateTime.now());
        return entity;
    }
}
