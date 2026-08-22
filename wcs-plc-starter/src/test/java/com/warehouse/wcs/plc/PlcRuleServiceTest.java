package com.warehouse.wcs.plc;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.plc.entity.PlcRuleConditionEntity;
import com.warehouse.wcs.plc.entity.PlcRuleEntity;
import com.warehouse.wcs.plc.mapper.PlcRuleConditionMapper;
import com.warehouse.wcs.plc.mapper.PlcRuleMapper;
import com.warehouse.wcs.plc.service.PlcRuleService;
import com.warehouse.wcs.plc.service.PlcRuleWriteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class PlcRuleServiceTest {

    private PlcRuleMapper ruleMapper;
    private PlcRuleConditionMapper conditionMapper;
    private PlcRuleWriteService writeService;
    private PlcRuleService service;

    @BeforeEach
    void setUp() {
        ruleMapper = mock(PlcRuleMapper.class);
        conditionMapper = mock(PlcRuleConditionMapper.class);
        writeService = mock(PlcRuleWriteService.class);
        service = new PlcRuleService(ruleMapper, conditionMapper, writeService);
    }

    private PlcRuleEntity rule(String code) {
        PlcRuleEntity r = new PlcRuleEntity();
        r.setRuleCode(code);
        r.setRuleName("规则-" + code);
        r.setTriggerMode("EDGE");
        r.setDebounceMs(1000);
        return r;
    }

    @Test
    @DisplayName("saveRule 已存在则 updateById，否则 insert")
    void saveRule_upsert() {
        when(ruleMapper.selectOne(any())).thenReturn(null);
        when(ruleMapper.insert(any(PlcRuleEntity.class))).thenReturn(1);
        service.saveRule(rule("R1"));
        verify(ruleMapper).insert(any(PlcRuleEntity.class));

        PlcRuleEntity existing = rule("R1");
        existing.setId(5L);
        when(ruleMapper.selectOne(any())).thenReturn(existing);
        service.saveRule(rule("R1"));
        verify(ruleMapper).updateById(argThat((PlcRuleEntity e) -> 5L == e.getId()));
    }

    @Test
    @DisplayName("deleteRule 级联删除条件与写回动作")
    void deleteRule_cascades() {
        when(conditionMapper.delete(any())).thenReturn(2);
        when(ruleMapper.deleteById(3L)).thenReturn(1);
        assertThat(service.deleteRule(3L)).isTrue();
        verify(conditionMapper).delete(any());
        verify(writeService).deleteByRuleId(3L);
        verify(ruleMapper).deleteById(3L);
    }

    @Test
    @DisplayName("deleteRule 不存在返回 false")
    void deleteRule_missing() {
        when(ruleMapper.deleteById(9L)).thenReturn(0);
        assertThat(service.deleteRule(9L)).isFalse();
    }

    @Test
    @DisplayName("saveCondition 有 id 走 update，无 id 走 insert")
    void saveCondition_upsert() {
        PlcRuleConditionEntity c = new PlcRuleConditionEntity();
        c.setRuleId(1L);
        c.setVarName("v1");
        when(conditionMapper.insert(any(PlcRuleConditionEntity.class))).thenReturn(1);
        service.saveCondition(c);
        verify(conditionMapper).insert(any(PlcRuleConditionEntity.class));

        c.setId(7L);
        service.saveCondition(c);
        verify(conditionMapper).updateById(argThat((PlcRuleConditionEntity e) -> 7L == e.getId()));
    }

    @Test
    @DisplayName("deleteCondition 删除成功返回 true")
    void deleteCondition_ok() {
        when(conditionMapper.deleteById(anyLong())).thenReturn(1);
        assertThat(service.deleteCondition(2L)).isTrue();
    }

    @Test
    @DisplayName("reloadCache 后 listAll / listConditions 正确")
    void cache_afterReload() {
        PlcRuleEntity r = rule("R1");
        r.setId(11L);
        r.setEnabled(true);
        when(ruleMapper.selectList(any())).thenReturn(Collections.singletonList(r));
        PlcRuleConditionEntity c1 = new PlcRuleConditionEntity();
        c1.setId(1L);
        c1.setRuleId(11L);
        c1.setVarName("v1");
        PlcRuleConditionEntity c2 = new PlcRuleConditionEntity();
        c2.setId(2L);
        c2.setRuleId(11L);
        c2.setVarName("v2");
        when(conditionMapper.selectList(any())).thenReturn(Arrays.asList(c1, c2));

        service.reloadCache();
        assertThat(service.listAll()).hasSize(1);
        assertThat(service.listConditions(11L)).hasSize(2);
        assertThat(service.getByCode("R1")).isNotNull();
        assertThat(service.listEnabled()).hasSize(1); // enabled 字段未设置(=null) -> 视为停用
    }
}
