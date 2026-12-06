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

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 批量删除库位单测：选中即删、锁定/业务锁跳过、不存在计数、空选择拒绝。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LocationManageServiceBatchDeleteTest {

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

    private static Map<String, Object> body(List<String> codes) {
        Map<String, Object> m = new HashMap<>();
        m.put("codes", codes);
        return m;
    }

    @Test
    @DisplayName("批量删除选中的库位，锁定/业务锁与不存在的库位跳过")
    void deletesSelectedAndSkipsProtected() {
        add("ST-01", "STORAGE", PositionState.FREE);
        add("ST-02", "STORAGE", PositionState.FREE);
        add("DK-01", "DOCK", PositionState.FREE);
        when(locationLockService.hasLock("ST-02")).thenReturn(true);

        Map<String, Object> res = service.batchDeleteLocations(
                body(Arrays.asList("ST-01", "ST-02", "DK-01", "NOT-EXIST")));

        assertThat(res.get("success")).isEqualTo(true);
        assertThat(res.get("deleted")).isEqualTo(2);
        assertThat(res.get("skippedLocked")).isEqualTo(1);
        assertThat(res.get("skippedMissing")).isEqualTo(1);
        assertThat(String.valueOf(res.get("message"))).contains("ST-02").contains("不存在");
        assertThat(positionService.getPosition("ST-01")).isNull();
        assertThat(positionService.getPosition("DK-01")).isNull();
        assertThat(positionService.getPosition("ST-02")).isNotNull();
        verify(locationMapper, times(1)).delete(any());
    }

    @Test
    @DisplayName("只选到任务锁定库位时不删除，返回失败")
    void failsWhenAllLocked() {
        add("ST-01", "STORAGE", PositionState.LOCKED);

        Map<String, Object> res = service.batchDeleteLocations(body(Arrays.asList("ST-01")));

        assertThat(res.get("success")).isEqualTo(false);
        assertThat(res.get("deleted")).isEqualTo(0);
        assertThat(String.valueOf(res.get("message"))).contains("跳过锁定");
        assertThat(positionService.getPosition("ST-01")).isNotNull();
        verify(locationMapper, times(0)).delete(any());
    }

    @Test
    @DisplayName("空选择直接拒绝")
    void rejectsEmptySelection() {
        Map<String, Object> res = service.batchDeleteLocations(body(Collections.emptyList()));

        assertThat(res.get("success")).isEqualTo(false);
        assertThat(String.valueOf(res.get("message"))).contains("请先选择");
    }
}
