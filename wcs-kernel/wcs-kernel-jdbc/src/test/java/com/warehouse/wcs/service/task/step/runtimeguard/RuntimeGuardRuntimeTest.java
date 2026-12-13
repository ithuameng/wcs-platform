package com.warehouse.wcs.service.task.step.runtimeguard;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.service.task.step.StepCompletionGateway;
import com.warehouse.wcs.service.task.step.StepContext;
import com.warehouse.wcs.service.task.step.signal.PlcSignalBridge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** {@link RuntimeGuardRuntime} 单测：条件求值择一分支、跳过段持久化、异常兜底。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RuntimeGuardRuntimeTest {

    @Mock
    private TaskPlanStore taskPlanStore;
    @Mock
    private PositionService positionService;
    @Mock
    private StepCompletionGateway gateway;
    @Mock
    private PlcSignalBridge signalBridge;
    @Mock
    private ObjectProvider<PlcSignalBridge> signalBridgeProvider;

    private RuntimeGuardRuntime runtime;
    private TaskPlan plan;

    @BeforeEach
    void setUp() {
        runtime = new RuntimeGuardRuntime(taskPlanStore, positionService, signalBridgeProvider);
        plan = new TaskPlan("T-RG");
        plan.setTaskType("入库");
        plan.setToCode("RACK-01");
        when(taskPlanStore.getPlan("T-RG")).thenReturn(plan);
        when(signalBridgeProvider.getIfAvailable()).thenReturn(signalBridge);
        when(signalBridge.isAvailable()).thenReturn(true);
    }

    private TaskStep guardStep(String conditionExpression, String onEvalError) {
        JSONObject condition = new JSONObject();
        if (conditionExpression != null) {
            condition.set("expression", conditionExpression);
        }
        return guardStep(condition, onEvalError);
    }

    /** 结构化 rows 条件的守卫步骤 */
    private TaskStep guardStep(JSONObject condition, String onEvalError) {
        JSONObject cfg = new JSONObject();
        cfg.set("condition", condition);
        cfg.set("onEvalError", onEvalError);
        cfg.set("trueFirstStepNo", 2);
        cfg.set("trueLastStepNo", 3);
        cfg.set("falseFirstStepNo", 4);
        cfg.set("falseLastStepNo", 5);
        cfg.set("joinStepNo", 6);
        return new TaskStep("STEP_RG", "T-RG", 1, StepKind.RUNTIME_GUARD, null, cfg.toString(),
                null, null, null, null, null, null, null, null, null, null);
    }

    private void fillPlan() {
        fillPlan(guardStep("hasTargetCode == true", "FAIL"));
    }

    private void fillPlan(TaskStep guard) {
        // stepNo 1=守卫, 2~3=pass 分支, 4~5=fail 分支, 6=汇聚后
        plan.addStep(guard);
        for (int i = 2; i <= 6; i++) {
            plan.addStep(new TaskStep("STEP_" + i, "T-RG", i, StepKind.SIGNAL_WRITE, null, "{}",
                    null, null, null, null, null, null, null, null, null, null));
        }
    }

    private static JSONObject signalRowsCond() {
        JSONObject row = new JSONObject();
        row.set("field", "signals['gate.ng']");
        row.set("op", "eq");
        row.set("value", "1");
        JSONArray rows = new JSONArray();
        rows.add(row);
        JSONObject cond = new JSONObject();
        cond.set("logic", "AND");
        cond.set("rows", rows);
        return cond;
    }

    @Test
    @DisplayName("supportedKinds 仅 RUNTIME_GUARD")
    void supportedKinds() {
        assertThat(runtime.supportedKinds()).containsExactly("RUNTIME_GUARD");
    }

    @Test
    @DisplayName("条件满足：跳过 fail 分支(4~5)，pass 分支保持 PENDING，守卫完成")
    void matchedSkipsFalseBranch() {
        fillPlan();
        runtime.start(new StepContext(guardStep("hasTargetCode == true", "FAIL"), gateway));

        assertThat(step(4).getStatus()).isEqualTo(StepStatus.SKIPPED);
        assertThat(step(5).getStatus()).isEqualTo(StepStatus.SKIPPED);
        assertThat(step(2).getStatus()).isEqualTo(StepStatus.PENDING);
        assertThat(step(3).getStatus()).isEqualTo(StepStatus.PENDING);
        verify(taskPlanStore).onStepSkipped(step(4));
        verify(taskPlanStore).onStepSkipped(step(5));
        verify(gateway).complete(any(TaskStep.class));
        verify(gateway, never()).failStep(any(), anyString());
        // getReadySteps 连续跨过 SKIPPED（指针此时还在守卫位，模拟 onStepCompleted 后）
        plan.onStepCompleted(guardStep("hasTargetCode == true", "FAIL"));
        assertThat(plan.getReadySteps()).containsExactly(step(2));
    }

    @Test
    @DisplayName("条件不满足：跳过 pass 分支(2~3)，fail 分支保持 PENDING")
    void unmatchedSkipsTrueBranch() {
        fillPlan();
        runtime.start(new StepContext(guardStep("hasTargetCode == false", "FAIL"), gateway));

        assertThat(step(2).getStatus()).isEqualTo(StepStatus.SKIPPED);
        assertThat(step(3).getStatus()).isEqualTo(StepStatus.SKIPPED);
        assertThat(step(4).getStatus()).isEqualTo(StepStatus.PENDING);
        verify(taskPlanStore).onStepSkipped(step(2));
        verify(taskPlanStore).onStepSkipped(step(3));
    }

    @Test
    @DisplayName("表达式求值异常 + onEvalError=FAIL → failStep，不跳过任何分支")
    void evalErrorFail() {
        fillPlan();
        runtime.start(new StepContext(guardStep("undefinedProperty == 'x'", "FAIL"), gateway));

        verify(gateway).failStep(any(TaskStep.class), anyString());
        verify(gateway, never()).complete(any());
        assertThat(step(2).getStatus()).isEqualTo(StepStatus.PENDING);
        assertThat(step(4).getStatus()).isEqualTo(StepStatus.PENDING);
    }

    @Test
    @DisplayName("表达式求值异常 + onEvalError=FALSE → 按不满足分支继续")
    void evalErrorAsFalse() {
        fillPlan();
        runtime.start(new StepContext(guardStep("undefinedProperty == 'x'", "FALSE"), gateway));

        assertThat(step(2).getStatus()).isEqualTo(StepStatus.SKIPPED);
        assertThat(step(4).getStatus()).isEqualTo(StepStatus.PENDING);
        verify(gateway).complete(any(TaskStep.class));
    }

    @Test
    @DisplayName("信号条件（表达式）：PLC 布尔 true 归一为 1 → 命中 pass 分支")
    void matchedBySignalExpression() {
        fillPlan();
        when(signalBridge.readSignal("gate", "ng")).thenReturn("true");
        runtime.start(new StepContext(guardStep("signals['gate.ng'] == '1'", "FAIL"), gateway));

        verify(signalBridge).readSignal("gate", "ng");
        assertThat(step(2).getStatus()).isEqualTo(StepStatus.PENDING);
        assertThat(step(4).getStatus()).isEqualTo(StepStatus.SKIPPED);
    }

    @Test
    @DisplayName("信号条件（结构化 rows）：读取点位值并分流")
    void matchedBySignalRows() {
        fillPlan(guardStep(signalRowsCond(), "FAIL"));
        when(signalBridge.readSignal("gate", "ng")).thenReturn("1");
        runtime.start(new StepContext(guardStep(signalRowsCond(), "FAIL"), gateway));

        verify(signalBridge).readSignal("gate", "ng");
        assertThat(step(4).getStatus()).isEqualTo(StepStatus.SKIPPED);
        assertThat(step(2).getStatus()).isEqualTo(StepStatus.PENDING);
    }

    @Test
    @DisplayName("信号条件：点位值为 0 → 走 fail 分支")
    void unmatchedBySignal() {
        fillPlan();
        when(signalBridge.readSignal("gate", "ng")).thenReturn("0");
        runtime.start(new StepContext(guardStep("signals['gate.ng'] == '1'", "FAIL"), gateway));

        assertThat(step(2).getStatus()).isEqualTo(StepStatus.SKIPPED);
        assertThat(step(4).getStatus()).isEqualTo(StepStatus.PENDING);
    }

    @Test
    @DisplayName("PLC 桥接不可用：信号取值为 null，按不满足走 fail 分支且不报错")
    void signalBridgeUnavailable() {
        fillPlan();
        when(signalBridgeProvider.getIfAvailable()).thenReturn(null);
        runtime.start(new StepContext(guardStep("signals['gate.ng'] == '1'", "FAIL"), gateway));

        assertThat(step(2).getStatus()).isEqualTo(StepStatus.SKIPPED);
        assertThat(step(4).getStatus()).isEqualTo(StepStatus.PENDING);
        verify(gateway).complete(any(TaskStep.class));
        verify(gateway, never()).failStep(any(), anyString());
    }

    @Test
    @DisplayName("forceComplete（异常中心人工放行）：重新求值择一分支，不会双分支都执行")
    void forceCompleteReevaluatesBranch() {
        fillPlan();
        runtime.forceComplete(new StepContext(guardStep("hasTargetCode == true", "FAIL"), gateway));

        assertThat(step(2).getStatus()).isEqualTo(StepStatus.PENDING);
        assertThat(step(3).getStatus()).isEqualTo(StepStatus.PENDING);
        assertThat(step(4).getStatus()).isEqualTo(StepStatus.SKIPPED);
        assertThat(step(5).getStatus()).isEqualTo(StepStatus.SKIPPED);
        verify(gateway).complete(any(TaskStep.class));
    }

    @Test
    @DisplayName("无任务计划 → failStep")
    void noPlan() {
        when(taskPlanStore.getPlan("T-RG")).thenReturn(null);
        runtime.start(new StepContext(guardStep("hasTargetCode == true", "FAIL"), gateway));
        verify(gateway).failStep(any(TaskStep.class), anyString());
    }

    private TaskStep step(int stepNo) {
        return plan.getAllSteps().stream().filter(s -> s.getStepNo() == stepNo).findFirst().orElseThrow();
    }
}
