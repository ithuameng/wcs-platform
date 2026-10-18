package com.warehouse.wcs.service.position;

import com.warehouse.wcs.mapper.LocationMapper;
import com.warehouse.wcs.mapper.TaskStepMapper;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * PositionService 锁委托与批量回滚单测（mock 掉 DB Mapper，仅测内存逻辑）。
 *
 * 覆盖数据一致性关键路径：
 *  - lockPosition / unlockPosition 委托给 Position.casLock / unlockAndSetState
 *  - 锁不存在的库位 / 已锁库位 的安全处理
 *  - rollbackPositionsByTaskNo：按 taskNo 批量回滚到 preLockState，不触碰他人锁
 *  - forceUnlockAll：批量强制解锁
 */
class PositionServiceTest {

    private PositionService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        LocationMapper locMapper = mock(LocationMapper.class);
        TaskStepMapper stepMapper = mock(TaskStepMapper.class);
        service = new PositionService(locMapper, stepMapper);
    }

    @SuppressWarnings("unchecked")
    private void inject(Position p) throws Exception {
        Field f = PositionService.class.getDeclaredField("positionMap");
        f.setAccessible(true);
        ((Map<String, Position>) f.get(service)).put(p.getPositionCode(), p);
    }

    @Test
    void lockPosition_delegatesToCasLock() throws Exception {
        Position p = new Position("D1", ZoneType.DOCK, PositionState.FREE, "A", 1, 1, 1);
        inject(p);

        assertThat(service.lockPosition("D1", PositionState.FREE, "T1")).isTrue();
        assertThat(p.getState()).isEqualTo(PositionState.LOCKED);
        // 已被 T1 锁定，T2 不能再锁
        assertThat(service.lockPosition("D1", PositionState.FREE, "T2")).isFalse();
    }

    @Test
    void lockPosition_nonExistent_returnsFalse() {
        assertThat(service.lockPosition("NO_SUCH", PositionState.FREE, "T1")).isFalse();
    }

    @Test
    void unlockPosition_withMatchingToken() throws Exception {
        Position p = new Position("D1", ZoneType.DOCK, PositionState.FREE, "A", 1, 1, 1);
        inject(p);
        service.lockPosition("D1", PositionState.FREE, "T1");

        assertThat(service.unlockPosition("D1", PositionState.HAS_RACK, "T1")).isTrue();
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK);
        assertThat(p.getLockedByTask()).isNull();
    }

    @Test
    void rollbackPositionsByTaskNo_onlyTargetTask() throws Exception {
        Position a = new Position("D1", ZoneType.DOCK, PositionState.FREE, "A", 1, 1, 1);
        a.casLock(PositionState.FREE, "T1"); // preLockState=FREE
        Position b = new Position("D2", ZoneType.DOCK, PositionState.FREE, "A", 1, 1, 1);
        b.casLock(PositionState.FREE, "T1");
        Position c = new Position("D3", ZoneType.DOCK, PositionState.FREE, "A", 1, 1, 1);
        c.casLock(PositionState.FREE, "OTHER"); // 他人锁，不应被回滚
        inject(a);
        inject(b);
        inject(c);

        int n = service.rollbackPositionsByTaskNo("T1");

        assertThat(n).isEqualTo(2);
        assertThat(a.getState()).isEqualTo(PositionState.FREE);
        assertThat(b.getState()).isEqualTo(PositionState.FREE);
        assertThat(a.getLockedByTask()).isNull();
        // 他人锁保持不变
        assertThat(c.getState()).isEqualTo(PositionState.LOCKED);
        assertThat(c.getLockedByTask()).isEqualTo("OTHER");
    }

    @Test
    void rollbackPositionsByTaskNo_nullTaskNo_returnsZero() {
        assertThat(service.rollbackPositionsByTaskNo(null)).isEqualTo(0);
    }

    @Test
    void forceUnlockAll_releasesAllLocks() throws Exception {
        Position a = new Position("D1", ZoneType.DOCK, PositionState.FREE, "A", 1, 1, 1);
        a.casLock(PositionState.FREE, "T1");
        Position b = new Position("D2", ZoneType.DOCK, PositionState.FREE, "A", 1, 1, 1);
        b.casLock(PositionState.FREE, "T2");
        inject(a);
        inject(b);

        int n = service.forceUnlockAll();
        assertThat(n).isEqualTo(2);
        assertThat(a.getState()).isEqualTo(PositionState.FREE);
        assertThat(b.getState()).isEqualTo(PositionState.FREE);
    }
}
