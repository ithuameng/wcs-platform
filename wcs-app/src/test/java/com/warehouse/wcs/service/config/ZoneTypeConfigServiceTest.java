package com.warehouse.wcs.service.config;

import com.warehouse.wcs.entity.ZoneTypeEntity;
import com.warehouse.wcs.mapper.ZoneTypeMapper;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneTypeConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * 库位区域类型配置服务单元测试
 */
@ExtendWith(MockitoExtension.class)
class ZoneTypeConfigServiceTest {

    @Mock
    private ZoneTypeMapper mapper;

    private ZoneTypeConfigService service;

    @BeforeEach
    void setUp() {
        service = new ZoneTypeConfigService(mapper);
    }

    // ==================== reload ====================

    @Test
    void reload_loadsEnabledZones() {
        ZoneTypeEntity e1 = entity("INBOUND_BUFFER", "入库缓存区", "BUFFER", "FREE,HAS_RACK", 1, true);
        ZoneTypeEntity e2 = entity("DOCK", "接驳位", "DOCK", "FREE,HAS_RACK", 2, true);
        ZoneTypeEntity e3 = entity("STORAGE", "存储区", "STORAGE", "FREE,HAS_RACK,HAS_RACK_GOODS", 3, true);
        when(mapper.selectList(null)).thenReturn(Arrays.asList(e1, e2, e3));

        service.reload();

        List<ZoneTypeConfig> all = service.getAll();
        assertThat(all).hasSize(3);
        assertThat(all.get(0).getZoneCode()).isEqualTo("INBOUND_BUFFER");
        assertThat(all.get(1).getZoneCode()).isEqualTo("DOCK");
        assertThat(all.get(2).getZoneCode()).isEqualTo("STORAGE");
    }

    @Test
    void reload_skipsDisabledZones() {
        ZoneTypeEntity e1 = entity("INBOUND_BUFFER", "入库缓存区", "BUFFER", "FREE", 1, true);
        ZoneTypeEntity e2 = entity("DEPRECATED", "已废弃", "BUFFER", "FREE", 99, false);
        when(mapper.selectList(null)).thenReturn(Arrays.asList(e1, e2));

        service.reload();

        assertThat(service.getAll()).hasSize(1);
        assertThat(service.getByCode("DEPRECATED")).isNull();
    }

    @Test
    void reload_emptyDb_doesNotUpdate() {
        when(mapper.selectList(null)).thenReturn(Collections.emptyList());

        // should not crash or update configMap
        service.reload();

        assertThat(service.getAll()).isEmpty();
    }

    // ==================== getByCode ====================

    @Test
    void getByCode_knownCode_returnsConfig() {
        when(mapper.selectList(null)).thenReturn(Collections.singletonList(
                entity("INBOUND_BUFFER", "入库缓存区", "BUFFER", "FREE,HAS_RACK", 1, true)));
        service.reload();

        ZoneTypeConfig config = service.getByCode("INBOUND_BUFFER");

        assertThat(config).isNotNull();
        assertThat(config.getZoneName()).isEqualTo("入库缓存区");
        assertThat(config.isBuffer()).isTrue();
    }

    @Test
    void getByCode_unknownCode_returnsNull() {
        service.reload();

        assertThat(service.getByCode("UNKNOWN")).isNull();
    }

    // ==================== getAllZoneCodes ====================

    @Test
    void getAllZoneCodes_returnsAllKeys() {
        when(mapper.selectList(null)).thenReturn(Arrays.asList(
                entity("BUF", "缓存区", "BUFFER", "FREE", 1, true),
                entity("DOCK", "接驳位", "DOCK", "FREE,HAS_RACK", 2, true)));
        service.reload();

        Set<String> codes = service.getAllZoneCodes();

        assertThat(codes).containsExactlyInAnyOrder("BUF", "DOCK");
    }

    // ==================== isValidZone ====================

    @Test
    void isValidZone_exists_returnsTrue() {
        when(mapper.selectList(null)).thenReturn(Collections.singletonList(
                entity("DOCK", "接驳位", "DOCK", "FREE", 1, true)));
        service.reload();

        assertThat(service.isValidZone("DOCK")).isTrue();
        assertThat(service.isValidZone("UNKNOWN")).isFalse();
    }

    // ==================== getBufferZoneCodes ====================

    @Test
    void getBufferZoneCodes_filtersByBufferCategory() {
        when(mapper.selectList(null)).thenReturn(Arrays.asList(
                entity("INBOUND_BUFFER", "入库缓存区", "BUFFER", "FREE", 1, true),
                entity("OUTBOUND_BUFFER", "出库缓存区", "BUFFER", "FREE,HAS_RACK", 2, true),
                entity("DOCK", "接驳位", "DOCK", "FREE,HAS_RACK", 3, true)));
        service.reload();

        Set<String> buffers = service.getBufferZoneCodes();

        assertThat(buffers).containsExactlyInAnyOrder("INBOUND_BUFFER", "OUTBOUND_BUFFER");
    }

    // ==================== getDockZoneCodes ====================

    @Test
    void getDockZoneCodes_filtersByDockCategory() {
        when(mapper.selectList(null)).thenReturn(Arrays.asList(
                entity("DOCK_A", "接驳位A", "DOCK", "FREE,HAS_RACK", 1, true),
                entity("DOCK_B", "接驳位B", "DOCK", "FREE", 2, true),
                entity("BUF", "缓存区", "BUFFER", "FREE", 3, true)));
        service.reload();

        Set<String> docks = service.getDockZoneCodes();

        assertThat(docks).containsExactlyInAnyOrder("DOCK_A", "DOCK_B");
    }

    // ==================== isCategory ====================

    @Test
    void isCategory_matchesCorrectly() {
        when(mapper.selectList(null)).thenReturn(Collections.singletonList(
                entity("DOCK", "接驳位", "DOCK", "FREE", 1, true)));
        service.reload();

        assertThat(service.isCategory("DOCK", "DOCK")).isTrue();
        assertThat(service.isCategory("DOCK", "BUFFER")).isFalse();
        assertThat(service.isCategory("UNKNOWN", "DOCK")).isFalse();
    }

    // ==================== isValidState ====================

    @Test
    void isValidState_allowedState_returnsTrue() {
        when(mapper.selectList(null)).thenReturn(Collections.singletonList(
                entity("STORAGE", "存储区", "STORAGE", "FREE,HAS_RACK,HAS_RACK_GOODS", 1, true)));
        service.reload();

        assertThat(service.isValidState("STORAGE", PositionState.FREE)).isTrue();
        assertThat(service.isValidState("STORAGE", PositionState.HAS_RACK_GOODS)).isTrue();
        assertThat(service.isValidState("STORAGE", PositionState.LOCKED)).isFalse();
    }

    @Test
    void isValidState_nullState_returnsFalse() {
        when(mapper.selectList(null)).thenReturn(Collections.singletonList(
                entity("BUF", "缓存", "BUFFER", "FREE", 1, true)));
        service.reload();

        assertThat(service.isValidState("BUF", null)).isFalse();
    }

    @Test
    void isValidState_unknownZone_returnsFalse() {
        service.reload();

        assertThat(service.isValidState("UNKNOWN", PositionState.FREE)).isFalse();
    }

    // ==================== parseStates (via reload) ====================

    @Test
    void reload_emptyAllowedStates_allowsAllStates() {
        ZoneTypeEntity e = entity("ANY_ZONE", "任意区", "BUFFER", "", 1, true);
        when(mapper.selectList(null)).thenReturn(Collections.singletonList(e));

        service.reload();

        ZoneTypeConfig config = service.getByCode("ANY_ZONE");
        // empty -> all PositionState values
        assertThat(config.getAllowedStates()).contains(PositionState.FREE, PositionState.HAS_RACK,
                PositionState.HAS_RACK_GOODS, PositionState.LOCKED);
    }

    // ==================== helper ====================

    private ZoneTypeEntity entity(String code, String name, String category, String allowedStates,
                                   int sortOrder, boolean enabled) {
        ZoneTypeEntity e = new ZoneTypeEntity();
        e.setZoneCode(code);
        e.setZoneName(name);
        e.setZoneCategory(category);
        e.setAllowedStates(allowedStates);
        e.setSortOrder(sortOrder);
        e.setEnabled(enabled);
        return e;
    }
}
