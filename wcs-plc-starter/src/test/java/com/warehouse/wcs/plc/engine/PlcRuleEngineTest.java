package com.warehouse.wcs.plc.engine;

import com.warehouse.wcs.plc.core.PlcRuleActionExecutor;
import com.warehouse.wcs.plc.core.PlcIoRouter;
import com.warehouse.wcs.plc.entity.PlcRuleConditionEntity;
import com.warehouse.wcs.plc.entity.PlcRuleEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcRuleService;
import com.warehouse.wcs.plc.service.PlcRuleFireHistoryService;
import com.warehouse.wcs.plc.service.PlcRuleActionLogService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.DisplayName;

/**
 * {@link PlcRuleEngine} 单测（不依赖真实 PLC 连接）：
 * <ul>
 *   <li>TRUE/FALSE 布尔条件、GT 数值条件求值</li>
 *   <li>logic_expr 逻辑表达式（a OR b）</li>
 *   <li>EDGE 边沿触发：仅上升沿触发一次</li>
 *   <li>LEVEL 电平触发：每拍（冷却=0）均触发</li>
 * </ul>
 */
class PlcRuleEngineTest {

    private PlcRuleEngine engineWith(PlcRuleActionExecutor... executors) {
        return new PlcRuleEngine(mock(PlcRuleService.class), mock(PlcVariableService.class),
                mock(PlcIoRouter.class), mock(PlcRuleFireHistoryService.class),
                mock(PlcRuleActionLogService.class), java.util.Arrays.asList(executors));
    }

    private PlcRuleEntity rule(String code, String triggerMode) {
        PlcRuleEntity r = new PlcRuleEntity();
        r.setId(1L);
        r.setRuleCode(code);
        r.setTriggerMode(triggerMode);
        r.setActionType("EVENT");
        return r;
    }

    private PlcRuleConditionEntity cond(String varName, String op, String alias) {
        PlcRuleConditionEntity c = new PlcRuleConditionEntity();
        c.setDeviceCode("D1");
        c.setVarName(varName);
        c.setOperator(op);
        c.setAlias(alias);
        return c;
    }

    private PlcVariableEntity boolVar(String addr) {
        PlcVariableEntity v = new PlcVariableEntity();
        v.setVarAddress(addr);
        v.setDataType("BOOL");
        return v;
    }

    @Test
    void evaluate_trueCondition_isSatisfiedAndCapturesAlias() {
        PlcRuleEntity rule = rule("R1", "EDGE");
        PlcRuleConditionEntity c = cond("v1", "TRUE", "arrived");
        PlcRuleService rs = mock(PlcRuleService.class);
        when(rs.listConditions(1L)).thenReturn(Collections.singletonList(c));
        PlcVariableService vs = mock(PlcVariableService.class);
        when(vs.getByVarName("D1", "v1")).thenReturn(boolVar("DB1.DBX0.0"));
        PlcIoRouter io = mock(PlcIoRouter.class);
        when(io.read(eq("D1"), eq("DB1.DBX0.0"), eq(PlcDataType.BOOL), any())).thenReturn(Boolean.TRUE);

        PlcRuleEngine engine = new PlcRuleEngine(rs, vs, io, mock(PlcRuleFireHistoryService.class),
                mock(PlcRuleActionLogService.class), Collections.emptyList());
        PlcRuleEngine.RuleEvalResult r = engine.evaluate(rule, false);

        assertThat(r.isSatisfied()).isTrue();
        assertThat(r.getCaptured().get("arrived")).isEqualTo(Boolean.TRUE);
    }

    @Test
    void evaluate_falseCondition_notSatisfied() {
        PlcRuleEntity rule = rule("R1", "EDGE");
        PlcRuleConditionEntity c = cond("v1", "FALSE", "arrived");
        PlcRuleService rs = mock(PlcRuleService.class);
        when(rs.listConditions(1L)).thenReturn(Collections.singletonList(c));
        PlcVariableService vs = mock(PlcVariableService.class);
        when(vs.getByVarName("D1", "v1")).thenReturn(boolVar("DB1.DBX0.0"));
        PlcIoRouter io = mock(PlcIoRouter.class);
        when(io.read(any(), any(), any(), any())).thenReturn(Boolean.TRUE);

        PlcRuleEngine engine = new PlcRuleEngine(rs, vs, io, mock(PlcRuleFireHistoryService.class),
                mock(PlcRuleActionLogService.class), Collections.emptyList());
        PlcRuleEngine.RuleEvalResult r = engine.evaluate(rule, false);

        assertThat(r.isSatisfied()).isFalse();
    }

    @Test
    void evaluate_numericGt_isSatisfied() {
        PlcRuleEntity rule = rule("R1", "EDGE");
        PlcRuleConditionEntity c = cond("v1", "GT", "temp");
        c.setExpectedValue("10");
        PlcRuleService rs = mock(PlcRuleService.class);
        when(rs.listConditions(1L)).thenReturn(Collections.singletonList(c));
        PlcVariableService vs = mock(PlcVariableService.class);
        when(vs.getByVarName("D1", "v1")).thenReturn(boolVar("DB1.DBD0"));
        PlcIoRouter io = mock(PlcIoRouter.class);
        when(io.read(any(), any(), any(), any())).thenReturn(20);

        PlcRuleEngine engine = new PlcRuleEngine(rs, vs, io, mock(PlcRuleFireHistoryService.class),
                mock(PlcRuleActionLogService.class), Collections.emptyList());
        PlcRuleEngine.RuleEvalResult r = engine.evaluate(rule, false);

        assertThat(r.isSatisfied()).isTrue();
    }

    @Test
    void evaluate_logicExprOr_combinesConditions() {
        PlcRuleEntity rule = rule("R1", "EDGE");
        rule.setLogicExpr("a OR b");
        PlcRuleConditionEntity ca = cond("va", "TRUE", "a");
        PlcRuleConditionEntity cb = cond("vb", "FALSE", "b");
        PlcRuleService rs = mock(PlcRuleService.class);
        when(rs.listConditions(1L)).thenReturn(java.util.Arrays.asList(ca, cb));
        PlcVariableService vs = mock(PlcVariableService.class);
        when(vs.getByVarName(anyString(), anyString())).thenReturn(boolVar("DB1.DBX0.0"));
        PlcIoRouter io = mock(PlcIoRouter.class);
        when(io.read(any(), any(), any(), any())).thenReturn(Boolean.TRUE);

        PlcRuleEngine engine = new PlcRuleEngine(rs, vs, io, mock(PlcRuleFireHistoryService.class),
                mock(PlcRuleActionLogService.class), Collections.emptyList());
        PlcRuleEngine.RuleEvalResult r = engine.evaluate(rule, false);

        assertThat(r.isSatisfied()).isTrue(); // a=true, b=false → a OR b = true
    }

    @Test
    void edgeTrigger_firesOnlyOnRisingEdge() {
        PlcRuleEntity rule = rule("R1", "EDGE");
        PlcRuleConditionEntity c = cond("v1", "TRUE", "arrived");
        PlcRuleService rs = mock(PlcRuleService.class);
        when(rs.listConditions(1L)).thenReturn(Collections.singletonList(c));
        PlcVariableService vs = mock(PlcVariableService.class);
        when(vs.getByVarName("D1", "v1")).thenReturn(boolVar("DB1.DBX0.0"));
        PlcIoRouter io = mock(PlcIoRouter.class);
        when(io.read(any(), any(), any(), any())).thenReturn(Boolean.TRUE);
        PlcRuleActionExecutor exec = mock(PlcRuleActionExecutor.class);
        when(exec.getActionType()).thenReturn("EVENT");

        PlcRuleEngine engine = new PlcRuleEngine(rs, vs, io, mock(PlcRuleFireHistoryService.class),
                mock(PlcRuleActionLogService.class), Collections.singletonList(exec));
        engine.evaluate(rule, true);
        engine.evaluate(rule, true);

        verify(exec, times(1)).execute(any(), anyString(), any());
    }

    @Test
    void levelTrigger_firesEveryTickWhenCooldownZero() {
        PlcRuleEntity rule = rule("R1", "LEVEL");
        rule.setCooldownMs(0);
        PlcRuleConditionEntity c = cond("v1", "TRUE", "arrived");
        PlcRuleService rs = mock(PlcRuleService.class);
        when(rs.listConditions(1L)).thenReturn(Collections.singletonList(c));
        PlcVariableService vs = mock(PlcVariableService.class);
        when(vs.getByVarName("D1", "v1")).thenReturn(boolVar("DB1.DBX0.0"));
        PlcIoRouter io = mock(PlcIoRouter.class);
        when(io.read(any(), any(), any(), any())).thenReturn(Boolean.TRUE);
        PlcRuleActionExecutor exec = mock(PlcRuleActionExecutor.class);
        when(exec.getActionType()).thenReturn("EVENT");

        PlcRuleEngine engine = new PlcRuleEngine(rs, vs, io, mock(PlcRuleFireHistoryService.class),
                mock(PlcRuleActionLogService.class), Collections.singletonList(exec));
        engine.evaluate(rule, true);
        engine.evaluate(rule, true);

        verify(exec, times(2)).execute(any(), anyString(), any());
    }
}
