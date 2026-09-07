package com.warehouse.wcs.plc;

import com.warehouse.wcs.plc.entity.PlcRuleConditionEntity;
import com.warehouse.wcs.plc.entity.PlcRuleEntity;
import com.warehouse.wcs.plc.controller.PlcRuleController;
import com.warehouse.wcs.plc.engine.PlcRuleEngine;
import com.warehouse.wcs.plc.service.PlcRuleService;
import com.warehouse.wcs.plc.service.PlcRuleWriteService;
import com.warehouse.wcs.plc.service.PlcRuleFireHistoryService;
import com.warehouse.wcs.plc.service.PlcRuleActionLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PlcRuleControllerTest {

    private PlcRuleService ruleService;
    private PlcRuleEngine ruleEngine;
    private PlcRuleWriteService writeService;
    private PlcRuleFireHistoryService fireHistoryService;
    private PlcRuleActionLogService actionLogService;
    private PlcRuleController controller;

    @BeforeEach
    void setUp() {
        ruleService = mock(PlcRuleService.class);
        ruleEngine = mock(PlcRuleEngine.class);
        writeService = mock(PlcRuleWriteService.class);
        fireHistoryService = mock(PlcRuleFireHistoryService.class);
        actionLogService = mock(PlcRuleActionLogService.class);
        controller = new PlcRuleController(ruleService, ruleEngine, writeService, fireHistoryService, actionLogService);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object o) {
        return (Map<String, Object>) o;
    }

    @Test
    @DisplayName("保存规则：返回字段名需与前端一致(triggerMode/debounceMs/logicExpr)")
    void saveRule_fieldNames_match() {
        PlcRuleEntity r = new PlcRuleEntity();
        r.setRuleCode("R1");
        r.setRuleName("规则1");
        r.setTriggerMode("LEVEL");
        r.setDebounceMs(500);
        r.setLogicExpr("A AND B");
        r.setEnabled(true);
        when(ruleService.saveRule(any())).thenReturn(r);

        Map<String, Object> resp = asMap(controller.saveRule(r));
        assertThat(resp.get("success")).isEqualTo(true);
        Map<String, Object> data = asMap(resp.get("data"));
        // 关键：前端依赖这些 key（此前曾误用 triggerType/cooldownMs 导致丢数据）
        assertThat(data.get("triggerMode")).isEqualTo("LEVEL");
        assertThat(data.get("debounceMs")).isEqualTo(500);
        assertThat(data.get("logicExpr")).isEqualTo("A AND B");
    }

    @Test
    @DisplayName("规则列表：conditionCount 来自条件数")
    void listRule_conditionCount() {
        PlcRuleEntity r = new PlcRuleEntity();
        r.setId(7L);
        r.setRuleCode("R1");
        when(ruleService.listAll()).thenReturn(Collections.singletonList(r));
        PlcRuleConditionEntity c1 = new PlcRuleConditionEntity();
        c1.setId(1L);
        c1.setRuleId(7L);
        PlcRuleConditionEntity c2 = new PlcRuleConditionEntity();
        c2.setId(2L);
        c2.setRuleId(7L);
        when(ruleService.listConditions(7L)).thenReturn(Arrays.asList(c1, c2));

        Map<String, Object> resp = asMap(controller.listRule());
        List<?> rows = (List<?>) resp.get("data");
        Map<String, Object> row = asMap(rows.get(0));
        assertThat(row.get("conditionCount")).isEqualTo(2);
    }

    @Test
    @DisplayName("删除规则：按 Long id 删除")
    void deleteRule_longId() {
        when(ruleService.deleteRule(5L)).thenReturn(true);
        Map<String, Object> resp = asMap(controller.deleteRule(5L));
        assertThat(resp.get("success")).isEqualTo(true);
        verify(ruleService).deleteRule(5L);
    }

    @Test
    @DisplayName("保存条件：返回保存后的实体")
    void saveCondition_ok() {
        PlcRuleConditionEntity c = new PlcRuleConditionEntity();
        c.setRuleId(1L);
        c.setVarName("v1");
        when(ruleService.saveCondition(any())).thenReturn(c);

        Map<String, Object> resp = asMap(controller.saveCondition(c));
        assertThat(resp.get("success")).isEqualTo(true);
        assertThat(resp.get("data")).isNotNull();
    }

    @Test
    @DisplayName("条件列表：按 ruleId 查询")
    void listCondition_ok() {
        PlcRuleConditionEntity c = new PlcRuleConditionEntity();
        c.setId(3L);
        c.setRuleId(1L);
        when(ruleService.listConditions(1L)).thenReturn(Collections.singletonList(c));

        Map<String, Object> resp = asMap(controller.listCondition(1L));
        assertThat((List<?>) resp.get("data")).hasSize(1);
    }

    @Test
    @DisplayName("删除条件：按 Long id 删除")
    void deleteCondition_ok() {
        when(ruleService.deleteCondition(2L)).thenReturn(true);
        Map<String, Object> resp = asMap(controller.deleteCondition(2L));
        assertThat(resp.get("success")).isEqualTo(true);
    }

    @Test
    @DisplayName("手动评估：返回 satisfied 与 detail")
    void evaluate_ok() {
        PlcRuleEntity r = new PlcRuleEntity();
        r.setRuleCode("R1");
        when(ruleService.getByCode("R1")).thenReturn(r);

        PlcRuleEngine.RuleEvalResult res = mock(PlcRuleEngine.RuleEvalResult.class);
        when(res.isSatisfied()).thenReturn(true);
        when(res.getCaptured()).thenReturn(new HashMap<>());
        when(res.getDetail()).thenReturn(new ArrayList<>());
        when(ruleEngine.evaluate(any(), eq(false))).thenReturn(res);

        Map<String, Object> resp = asMap(controller.evaluate("R1"));
        assertThat(resp.get("success")).isEqualTo(true);
        Map<String, Object> data = asMap(resp.get("data"));
        assertThat(data.get("satisfied")).isEqualTo(true);
    }

    @Test
    @DisplayName("手动评估：规则不存在返回失败")
    void evaluate_missing() {
        when(ruleService.getByCode("NOPE")).thenReturn(null);
        Map<String, Object> resp = asMap(controller.evaluate("NOPE"));
        assertThat(resp.get("success")).isEqualTo(false);
    }

    @Test
    @DisplayName("写回动作：保存与列表")
    void write_save_and_list() {
        com.warehouse.wcs.plc.entity.PlcRuleWriteEntity w = new com.warehouse.wcs.plc.entity.PlcRuleWriteEntity();
        w.setRuleId(1L);
        when(writeService.save(any())).thenReturn(w);
        Map<String, Object> resp = asMap(controller.saveWrite(w));
        assertThat(resp.get("success")).isEqualTo(true);

        com.warehouse.wcs.plc.entity.PlcRuleWriteEntity w2 = new com.warehouse.wcs.plc.entity.PlcRuleWriteEntity();
        w2.setId(9L);
        w2.setRuleId(1L);
        when(writeService.listByRuleId(1L)).thenReturn(Collections.singletonList(w2));
        Map<String, Object> resp2 = asMap(controller.listWrite(1L));
        assertThat((List<?>) resp2.get("data")).hasSize(1);
    }
}
