package com.warehouse.wcs.service.position;

import com.warehouse.wcs.mapper.LocationMapper;
import com.warehouse.wcs.mapper.TaskStepMapper;
import com.warehouse.wcs.model.Position;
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
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * LIFO 批量生成：栈编码必须按层隔离（同 stack 不同层不能共用 stack_code）。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LocationManageServiceLifoGenerateTest {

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
        positionService = new PositionService(locationMapper, taskStepMapper);
        service = new LocationManageService(positionService, locationMapper, zoneTypeConfigService, locationLockService);
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }

    private Map<String, Object> body(int layerMin, int layerMax) {
        return map(
                "zoneType", "STORAGE",
                "state", "FREE",
                "globalPrefix", "B",
                "separator", "-",
                "stackMode", "RANGE",
                "lane", map("prefix", "L", "pad", 2, "min", 1, "max", 1),
                "stack", map("prefix", "S", "pad", 2, "min", 1, "max", 1),
                "depth", map("prefix", "D", "pad", 2, "min", 1, "max", 2),
                "grid", map("layerPrefix", "F", "pad", 2, "min", layerMin, "max", layerMax)
        );
    }

    @Test
    @DisplayName("多层生成时栈编码按层区分，不再共用同一栈")
    void stackCodeIncludesLayer() {
        Map<String, Object> res = service.batchGenerateLifo(body(1, 2));

        assertThat(res.get("success")).isEqualTo(true);
        assertThat(res.get("generated")).isEqualTo(4);

        Position layer1 = positionService.getPosition("B-L01-S01-D01-F01");
        Position layer2 = positionService.getPosition("B-L01-S01-D01-F02");
        assertThat(layer1).isNotNull();
        assertThat(layer2).isNotNull();
        assertThat(layer1.getLayerNo()).isEqualTo(1);
        assertThat(layer2.getLayerNo()).isEqualTo(2);
        assertThat(layer1.getStackCode()).isEqualTo("L01-S01-F01");
        assertThat(layer2.getStackCode()).isEqualTo("L01-S01-F02");
        assertThat(layer1.getStackCode()).isNotEqualTo(layer2.getStackCode());
    }

    @Test
    @DisplayName("单层生成同样带层后缀，避免后续多层生成时编码歧义")
    void singleLayerAlsoCarriesLayerSuffix() {
        Map<String, Object> res = service.batchGenerateLifo(body(1, 1));

        assertThat(res.get("generated")).isEqualTo(2);
        assertThat(positionService.getPosition("B-L01-S01-D01-F01").getStackCode())
                .isEqualTo("L01-S01-F01");
        assertThat(positionService.getPosition("B-L01-S01-D02-F01").getStackCode())
                .isEqualTo("L01-S01-F01");
    }
}
