package com.warehouse.wcs.service.position;

import com.warehouse.wcs.mapper.LocationMapper;
import com.warehouse.wcs.mapper.TaskStepMapper;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.service.config.ZoneTypeConfigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Collections;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 清空库位表单测：全量删除 + 内存同步 / 锁定与业务锁整体拒绝。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LocationManageServiceClearTest {

    @Mock
    private LocationMapper locationMapper;

    @Mock
    private TaskStepMapper taskStepMapper;

    @Mock
    private ZoneTypeConfigService zoneTypeConfigService;

    @Mock
    private LocationLockService locationLockService;

    private PositionService positionService;
    private LocationManageService service;

    @BeforeEach
    void setUp() {
        when(zoneTypeConfigService.getAll()).thenReturn(Collections.emptyList());
        when(locationLockService.hasLock(anyString())).thenReturn(false);
        positionService = new PositionService(locationMapper, taskStepMapper);
        service = new LocationManageService(positionService, locationMapper, zoneTypeConfigService, locationLockService);
    }

    private void add(String code, String zone, PositionState state) {
        positionService.addPosition(new Position(code, zone, state,
                null, 1, 1, 1, "L01", "L01", 1));
    }

    @Test
    @DisplayName("清空全部库位并同步内存，数据库按批删除")
    void clearsAllPositions() {
        add("ST-01", "STORAGE", PositionState.FREE);
        add("ST-02", "STORAGE", PositionState.HAS_RACK_GOODS);
        add("DK-01", "DOCK", PositionState.FREE);

        Map<String, Object> res = service.clearLocations();

        assertThat(res.get("success")).isEqualTo(true);
        assertThat(res.get("cleared")).isEqualTo(3);
        assertThat(positionService.getAllPositions()).isEmpty();
        verify(locationMapper, times(1)).delete(any());
    }

    @Test
    @DisplayName("有业务锁时整体拒绝，一个库位都不删")
    void refusesWhenBusinessLocked() {
        add("ST-01", "STORAGE", PositionState.FREE);
        add("ST-02", "STORAGE", PositionState.FREE);
        when(locationLockService.hasLock("ST-02")).thenReturn(true);

        Map<String, Object> res = service.clearLocations();

        assertThat(res.get("success")).isEqualTo(false);
        assertThat(String.valueOf(res.get("message"))).contains("业务锁").contains("ST-02");
        assertThat(positionService.getPosition("ST-01")).isNotNull();
        assertThat(positionService.getPosition("ST-02")).isNotNull();
        verify(locationMapper, times(0)).delete(any());
    }

    @Test
    @DisplayName("有任务锁定库位时整体拒绝")
    void refusesWhenTaskLocked() {
        add("ST-01", "STORAGE", PositionState.LOCKED);

        Map<String, Object> res = service.clearLocations();

        assertThat(res.get("success")).isEqualTo(false);
        assertThat(String.valueOf(res.get("message"))).contains("锁定");
        assertThat(positionService.getPosition("ST-01")).isNotNull();
    }

    @Test
    @DisplayName("空表时清空返回 0 条")
    void clearsEmptyTable() {
        Map<String, Object> res = service.clearLocations();

        assertThat(res.get("success")).isEqualTo(true);
        assertThat(res.get("cleared")).isEqualTo(0);
    }
}
