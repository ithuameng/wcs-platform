package com.warehouse.wcs.service.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.CustomStrategyEntity;
import com.warehouse.wcs.mapper.CustomStrategyMapper;
import com.warehouse.wcs.model.CustomStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 自定义策略管理服务单元测试
 */
@ExtendWith(MockitoExtension.class)
class CustomStrategyServiceTest {

    @Mock
    private CustomStrategyMapper mapper;

    private CustomStrategyService service;

    @BeforeEach
    void setUp() {
        service = new CustomStrategyService(mapper);
    }

    // ==================== listEnabled ====================

    @Test
    void listEnabled_returnsOnlyEnabled() {
        CustomStrategyEntity e1 = entity(1L, "FastInbound", "快速入库", "INBOUND", "[]", true);
        CustomStrategyEntity e2 = entity(2L, "SlowInbound", "慢入库", "INBOUND", "[]", false);
        when(mapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(Arrays.asList(e1));

        List<CustomStrategy> result = service.listEnabled();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getStrategyName()).isEqualTo("FastInbound");
        assertThat(result.get(0).isEnabled()).isTrue();
    }

    @Test
    void listEnabled_noneEnabled_returnsEmptyList() {
        when(mapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(Collections.emptyList());

        List<CustomStrategy> result = service.listEnabled();

        assertThat(result).isEmpty();
    }

    // ==================== listAll ====================

    @Test
    void listAll_returnsAllEntities() {
        CustomStrategyEntity e1 = entity(1L, "S1", "策略1", "INBOUND", "[]", true);
        CustomStrategyEntity e2 = entity(2L, "S2", "策略2", "OUTBOUND", "[]", false);
        when(mapper.selectList(null)).thenReturn(Arrays.asList(e1, e2));

        List<CustomStrategyEntity> all = service.listAll();

        assertThat(all).hasSize(2);
    }

    // ==================== getByName ====================

    @Test
    void getByName_knownName_returnsModel() {
        CustomStrategyEntity e = entity(1L, "MyStrategy", "我的策略", "MOVE", "[]", true);
        when(mapper.selectOne(any())).thenReturn(e);

        CustomStrategy result = service.getByName("MyStrategy");

        assertThat(result).isNotNull();
        assertThat(result.getStrategyName()).isEqualTo("MyStrategy");
        assertThat(result.getDisplayName()).isEqualTo("我的策略");
        assertThat(result.getTaskType()).isEqualTo("MOVE");
    }

    @Test
    void getByName_unknownName_returnsNull() {
        when(mapper.selectOne(any())).thenReturn(null);

        assertThat(service.getByName("NotFound")).isNull();
    }

    // ==================== getById ====================

    @Test
    void getById_returnsEntity() {
        CustomStrategyEntity e = entity(42L, "S42", "策略42", "INBOUND", "[]", true);
        when(mapper.selectById(42L)).thenReturn(e);

        CustomStrategyEntity result = service.getById(42L);

        assertThat(result).isSameAs(e);
    }

    // ==================== saveOrUpdate ====================

    @Test
    void saveOrUpdate_insertNew_returnsEntity() {
        CustomStrategyEntity input = entity(null, "NewStrategy", "新策略", "INBOUND", "[]", true);
        when(mapper.insert(input)).thenReturn(1);

        CustomStrategyEntity result = service.saveOrUpdate(input);

        verify(mapper).insert(input);
        verify(mapper, never()).updateById(any(CustomStrategyEntity.class));
        assertThat(result).isSameAs(input);
    }

    @Test
    void saveOrUpdate_updateExisting_returnsEntity() {
        CustomStrategyEntity input = entity(1L, "ExistingStrategy", "已有策略", "OUTBOUND", "[]", true);
        when(mapper.updateById(input)).thenReturn(1);

        CustomStrategyEntity result = service.saveOrUpdate(input);

        verify(mapper).updateById(input);
        verify(mapper, never()).insert(any(CustomStrategyEntity.class));
        assertThat(result).isSameAs(input);
    }

    // ==================== delete ====================

    @Test
    void delete_existing_returnsTrue() {
        when(mapper.deleteById(1L)).thenReturn(1);

        assertThat(service.delete(1L)).isTrue();
    }

    @Test
    void delete_notExisting_returnsFalse() {
        when(mapper.deleteById(99L)).thenReturn(0);

        assertThat(service.delete(99L)).isFalse();
    }

    // ==================== toModel - step parsing ====================

    @Test
    void toModel_withStepDefinitions_parsesSteps() {
        String stepJson = "["
                + "{\"stepNo\":1,\"stepType\":\"CARRY\",\"fromZone\":\"DOCK\",\"fromExpect\":\"HAS_RACK\","
                + "\"fromAfter\":\"FREE\",\"toZone\":\"INBOUND_BUFFER\",\"toExpect\":\"FREE\","
                + "\"toAfter\":\"HAS_RACK_GOODS\",\"label\":\"入库搬运\"},"
                + "{\"stepNo\":2,\"stepType\":\"LATENT\",\"fromZone\":\"INBOUND_BUFFER\","
                + "\"fromExpect\":\"HAS_RACK_GOODS\",\"fromAfter\":\"HAS_RACK\",\"toZone\":\"STORAGE\","
                + "\"toExpect\":\"FREE\",\"toAfter\":\"HAS_RACK_GOODS\",\"label\":\"潜伏顶升入库\","
                + "\"usePrevToAsFrom\":true}"
                + "]";
        CustomStrategyEntity entity = entity(1L, "TwoStep", "两步策略", "INBOUND", stepJson, true);

        CustomStrategy model = service.toModel(entity);

        assertThat(model.getSteps()).hasSize(2);

        CustomStrategy.StepDef step1 = model.getSteps().get(0);
        assertThat(step1.getStepNo()).isEqualTo(1);
        assertThat(step1.getStepType()).isEqualTo("CARRY");
        assertThat(step1.getFromZone()).isEqualTo("DOCK");
        assertThat(step1.getToZone()).isEqualTo("INBOUND_BUFFER");
        assertThat(step1.getLabel()).isEqualTo("入库搬运");
        assertThat(step1.isUsePrevToAsFrom()).isFalse();

        CustomStrategy.StepDef step2 = model.getSteps().get(1);
        assertThat(step2.getStepNo()).isEqualTo(2);
        assertThat(step2.getStepType()).isEqualTo("LATENT");
        assertThat(step2.isUsePrevToAsFrom()).isTrue();
    }

    @Test
    void toModel_withFallbackSources_parsesCorrectly() {
        String stepJson = "["
                + "{\"stepNo\":1,\"stepType\":\"CARRY\",\"fromZone\":\"DOCK\",\"fromExpect\":\"HAS_RACK\","
                + "\"toZone\":\"OUTBOUND_BUFFER\",\"toExpect\":\"FREE\","
                + "\"fallbackSources\":["
                + "{\"zone\":\"OUTBOUND_BUFFER\",\"expectState\":\"HAS_RACK_GOODS\",\"scope\":\"NEAREST_AISLE\"},"
                + "{\"zone\":\"DOCK\",\"expectState\":\"HAS_RACK\",\"scope\":\"SAME_AISLE\"}"
                + "]}"
                + "]";
        CustomStrategyEntity entity = entity(1L, "FallbackStrategy", "降级策略", "OUTBOUND", stepJson, true);

        CustomStrategy model = service.toModel(entity);

        assertThat(model.getSteps()).hasSize(1);
        CustomStrategy.StepDef step = model.getSteps().get(0);
        assertThat(step.getFallbackSources()).hasSize(2);
        assertThat(step.getFallbackSources().get(0).getZone()).isEqualTo("OUTBOUND_BUFFER");
        assertThat(step.getFallbackSources().get(1).getScope()).isEqualTo("SAME_AISLE");
    }

    @Test
    void toModel_withAdvancedFields_parsesCorrectly() {
        String stepJson = "["
                + "{\"stepNo\":1,\"stepType\":\"CARRY\",\"fromZone\":\"DOCK\",\"fromExpect\":\"HAS_RACK\","
                + "\"toZone\":\"INBOUND_BUFFER\",\"toExpect\":\"FREE\","
                + "\"excludeCodes\":\"B001,B002\",\"primaryScope\":\"NEAREST_AISLE\","
                + "\"useStepToAsFrom\":0,\"dynamicSourceAfter\":true}"
                + "]";
        CustomStrategyEntity entity = entity(1L, "AdvancedStrategy", "高级策略", "INBOUND", stepJson, true);

        CustomStrategy model = service.toModel(entity);

        CustomStrategy.StepDef step = model.getSteps().get(0);
        assertThat(step.getExcludeCodes()).isEqualTo("B001,B002");
        assertThat(step.getPrimaryScope()).isEqualTo("NEAREST_AISLE");
        assertThat(step.isDynamicSourceAfter()).isTrue();
    }

    @Test
    void toModel_nullStepDefinitions_returnsEmptySteps() {
        CustomStrategyEntity entity = entity(1L, "NoSteps", "无步骤", "MOVE", null, true);

        CustomStrategy model = service.toModel(entity);

        assertThat(model.getSteps()).isEmpty();
    }

    @Test
    void toModel_emptyStepDefinitions_returnsEmptySteps() {
        CustomStrategyEntity entity = entity(1L, "NoSteps", "无步骤", "MOVE", "", true);

        CustomStrategy model = service.toModel(entity);

        assertThat(model.getSteps()).isEmpty();
    }

    @Test
    void toModel_disabledEntity_mapsCorrectly() {
        CustomStrategyEntity entity = entity(1L, "Disabled", "已禁用", "INBOUND", "[]", false);

        CustomStrategy model = service.toModel(entity);

        assertThat(model.isEnabled()).isFalse();
    }

    // ==================== helper ====================

    private CustomStrategyEntity entity(Long id, String name, String displayName, String taskType,
                                         String stepDefinitions, boolean enabled) {
        CustomStrategyEntity e = new CustomStrategyEntity();
        e.setId(id);
        e.setStrategyName(name);
        e.setDisplayName(displayName);
        e.setTaskType(taskType);
        e.setStepDefinitions(stepDefinitions);
        e.setEnabled(enabled);
        return e;
    }
}
