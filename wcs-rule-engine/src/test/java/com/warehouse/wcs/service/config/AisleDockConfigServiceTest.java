package com.warehouse.wcs.service.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.AisleDockConfigEntity;
import com.warehouse.wcs.mapper.AisleDockConfigMapper;
import com.warehouse.wcs.model.AisleDockConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 巷道指定接驳位配置服务单元测试
 */
@ExtendWith(MockitoExtension.class)
class AisleDockConfigServiceTest {

    @Mock
    private AisleDockConfigMapper mapper;

    private AisleDockConfigService service;

    @BeforeEach
    void setUp() {
        service = new AisleDockConfigService(mapper);
    }

    // ==================== reloadCache ====================

    @Test
    void reloadCache_loadsAllFromDb() {
        AisleDockConfigEntity e1 = entity("A01", true, "D1,D2", true, "D3");
        AisleDockConfigEntity e2 = entity("A02", false, "", true, "D4,D5");
        when(mapper.selectList(null)).thenReturn(Arrays.asList(e1, e2));

        service.reloadCache();

        AisleDockConfig c1 = service.getByAisle("A01");
        assertThat(c1.isInboundEnabled()).isTrue();
        assertThat(c1.getInboundDockCodes()).containsExactly("D1", "D2");
        assertThat(c1.isOutboundEnabled()).isTrue();
        assertThat(c1.getOutboundDockCodes()).containsExactly("D3");

        AisleDockConfig c2 = service.getByAisle("A02");
        assertThat(c2.isInboundEnabled()).isFalse();
        assertThat(c2.getInboundDockCodes()).isEmpty();
        assertThat(c2.getOutboundDockCodes()).containsExactly("D4", "D5");
    }

    @Test
    void reloadCache_emptyDb_clearsCache() {
        // preload some data
        when(mapper.selectList(null)).thenReturn(Collections.singletonList(entity("A01", true, "D1", false, "")));
        service.reloadCache();

        // reload with empty
        when(mapper.selectList(null)).thenReturn(Collections.emptyList());
        service.reloadCache();

        AisleDockConfig config = service.getByAisle("A01");
        assertThat(config.getInboundDockCodes()).isEmpty();
        assertThat(config.getOutboundDockCodes()).isEmpty();
    }

    // ==================== getByAisle ====================

    @Test
    void getByAisle_knownAisle_returnsConfig() {
        when(mapper.selectList(null)).thenReturn(Collections.singletonList(entity("A01", true, "D1", false, "")));
        service.reloadCache();

        AisleDockConfig config = service.getByAisle("A01");
        assertThat(config.getAisleCode()).isEqualTo("A01");
        assertThat(config.isInboundEnabled()).isTrue();
    }

    @Test
    void getByAisle_unknownAisle_returnsEmptyConfig() {
        service.reloadCache();

        AisleDockConfig config = service.getByAisle("UNKNOWN");

        assertThat(config).isNotNull();
        assertThat(config.getAisleCode()).isEqualTo("UNKNOWN");
        assertThat(config.getInboundDockCodes()).isEmpty();
        assertThat(config.getOutboundDockCodes()).isEmpty();
    }

    // ==================== listAll ====================

    @Test
    void listAll_returnsAllCachedConfigs() {
        when(mapper.selectList(null)).thenReturn(Arrays.asList(
                entity("A01", true, "D1", false, ""),
                entity("A02", false, "", true, "D3")
        ));
        service.reloadCache();

        List<AisleDockConfig> all = service.listAll();

        assertThat(all).hasSize(2);
        assertThat(all).extracting(AisleDockConfig::getAisleCode).containsExactlyInAnyOrder("A01", "A02");
    }

    // ==================== getConfiguredAisles ====================

    @Test
    void getConfiguredAisles_returnsCacheKeys() {
        when(mapper.selectList(null)).thenReturn(Collections.singletonList(entity("A01", true, "D1", false, "")));
        service.reloadCache();

        Set<String> aisles = service.getConfiguredAisles();

        assertThat(aisles).containsExactly("A01");
    }

    // ==================== save (insert) ====================

    @Test
    void save_newConfig_insertsAndCaches() {
        when(mapper.selectOne(any())).thenReturn(null);
        when(mapper.insert(any(AisleDockConfigEntity.class))).thenReturn(1);

        AisleDockConfig input = AisleDockConfig.builder()
                .aisleCode("A03")
                .inboundEnabled(true)
                .inboundDockCodes(new LinkedHashSet<>(Arrays.asList("D1", "D2")))
                .outboundEnabled(false)
                .outboundDockCodes(Collections.emptySet())
                .build();

        AisleDockConfig result = service.save(input);

        assertThat(result.getAisleCode()).isEqualTo("A03");
        assertThat(result.getInboundDockCodes()).containsExactly("D1", "D2");
        // verify cache is updated
        AisleDockConfig cached = service.getByAisle("A03");
        assertThat(cached).isSameAs(result);
    }

    // ==================== save (update) ====================

    @Test
    void save_existingConfig_updatesAndCaches() {
        AisleDockConfigEntity existing = entity("A01", true, "D1", false, "");
        when(mapper.selectOne(any())).thenReturn(existing);
        when(mapper.update(any(), any())).thenReturn(1);

        AisleDockConfig input = AisleDockConfig.builder()
                .aisleCode("A01")
                .inboundEnabled(false)
                .inboundDockCodes(new LinkedHashSet<>(Arrays.asList("D5")))
                .outboundEnabled(true)
                .outboundDockCodes(new LinkedHashSet<>(Arrays.asList("D6")))
                .build();

        AisleDockConfig result = service.save(input);

        verify(mapper).update(any(AisleDockConfigEntity.class), any());
        verify(mapper, never()).insert(any(AisleDockConfigEntity.class));
        AisleDockConfig cached = service.getByAisle("A01");
        assertThat(cached.isInboundEnabled()).isFalse();
        assertThat(cached.getOutboundDockCodes()).containsExactly("D6");
    }

    // ==================== delete ====================

    @Test
    void delete_existingAisle_returnsTrueRemovesFromCache() {
        when(mapper.selectList(null)).thenReturn(Collections.singletonList(entity("A01", true, "D1", false, "")));
        service.reloadCache();
        when(mapper.delete(any())).thenReturn(1);

        boolean deleted = service.delete("A01");

        assertThat(deleted).isTrue();
        AisleDockConfig cached = service.getByAisle("A01");
        assertThat(cached.getInboundDockCodes()).isEmpty(); // returns empty config
    }

    @Test
    void delete_unknownAisle_returnsFalse() {
        when(mapper.delete(any())).thenReturn(0);

        boolean deleted = service.delete("UNKNOWN");

        assertThat(deleted).isFalse();
    }

    // ==================== saveAll ====================

    @Test
    void saveAll_batchSavesEachConfig() {
        when(mapper.selectOne(any())).thenReturn(null);
        when(mapper.insert(any(AisleDockConfigEntity.class))).thenReturn(1);

        List<AisleDockConfig> configs = Arrays.asList(
                AisleDockConfig.builder().aisleCode("A01").inboundEnabled(true)
                        .inboundDockCodes(new LinkedHashSet<>(Arrays.asList("D1"))).outboundEnabled(false)
                        .outboundDockCodes(Collections.emptySet()).build(),
                AisleDockConfig.builder().aisleCode("A02").inboundEnabled(false)
                        .inboundDockCodes(Collections.emptySet()).outboundEnabled(true)
                        .outboundDockCodes(new LinkedHashSet<>(Arrays.asList("D2"))).build()
        );

        service.saveAll(configs);

        verify(mapper, times(2)).insert(any(AisleDockConfigEntity.class));
        assertThat(service.getConfiguredAisles()).containsExactlyInAnyOrder("A01", "A02");
    }

    // ==================== helper ====================

    private AisleDockConfigEntity entity(String aisle, boolean inEnabled, String inCodes,
                                          boolean outEnabled, String outCodes) {
        AisleDockConfigEntity e = new AisleDockConfigEntity();
        e.setAisleCode(aisle);
        e.setInboundEnabled(inEnabled);
        e.setInboundDockCodes(inCodes);
        e.setOutboundEnabled(outEnabled);
        e.setOutboundDockCodes(outCodes);
        return e;
    }
}
