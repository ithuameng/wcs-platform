package com.warehouse.wcs.service.task;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.config.spi.SceneConfigProvider;
import com.warehouse.wcs.service.exception.ExceptionService;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.position.PositionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChainCancelCompensationTest {

    private PositionService positionService;
    private CompensationService compensationService;
    private Map<String, Position> positions;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        positionService = mock(PositionService.class);
        ObjectProvider<SceneConfigProvider> sceneProvider = mock(ObjectProvider.class);
        when(sceneProvider.getIfAvailable()).thenReturn(null);
        TaskPlanStore taskPlanStore = mock(TaskPlanStore.class);
        ExceptionService exceptionService = mock(ExceptionService.class);
        TaskStepRuntimeStore runtimeStore = mock(TaskStepRuntimeStore.class);
        doNothing().when(runtimeStore).update(anyString(), any(), any(), anyString());

        compensationService = new CompensationService(
                sceneProvider, positionService, taskPlanStore, exceptionService, runtimeStore);

        positions = new LinkedHashMap<>();
        when(positionService.getAllPositions()).thenReturn(positions);
        when(positionService.getPosition(org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(inv -> positions.get(inv.getArgument(0)));
    }

    private void addStackPosition(String code, String stack, int depth, PositionState state) {
        positions.put(code, new Position(code, "STORAGE", state,
                null, depth, depth, 2, "L01", stack, depth));
    }

    private void addDock(String code) {
        positions.put(code, new Position(code, "DOCK", PositionState.FREE,
                null, null, null, 2, "L01", null, null));
    }

    private TaskStep step(String taskNo, int stepNo, String role, String from, String to,
                          StepStatus status, String chainNo) {
        TaskStep s = new TaskStep("STEP-" + stepNo, taskNo, stepNo, StepKind.VEHICLE_MOVE,
                StepType.CARRY.name(), null,
                from, to,
                "REHANDLE_OUT".equals(role) ? PositionState.HAS_RACK_GOODS : null,
                PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                "{}", null, null, "L01");
        s.setStepRole(role);
        s.setChainNo(chainNo);
        s.setSeqNo(stepNo);
        s.setStatus(status);
        return s;
    }

    @Test
    @DisplayName("链取消：REHANDLE_OUT 已完成但未回迁 → 生成接驳位支架回迁补偿")
    void buildsRehandleBackForStrandedDock() {
        addStackPosition("S1-D01", "L01-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S1-D04", "L01-S01", 4, PositionState.FREE);
        addStackPosition("S1-D05", "L01-S01", 5, PositionState.FREE);
        addDock("TP-1");

        TaskPlan plan = new TaskPlan("T9");
        plan.setChainNo("CH-9");
        plan.addStep(step("T9", 1, "REHANDLE_OUT", "S1-D04", "TP-1", StepStatus.DONE, "CH-9"));
        plan.addStep(step("T9", 2, "TARGET_MOVE", "S1-D01", "SHIP-1", StepStatus.DONE, "CH-9"));
        // 原计划的回迁步骤被取消（未执行），支架仍压在接驳位上
        plan.addStep(step("T9", 3, "REHANDLE_BACK", "TP-1", "S1-D04", StepStatus.CANCELLED, "CH-9"));

        List<TaskStep> comps = compensationService.buildChainRehandleBacks(plan);

        assertThat(comps).hasSize(1);
        TaskStep comp = comps.get(0);
        assertThat(comp.getFromPosition()).isEqualTo("TP-1");
        // 回迁落点 = 原栈最外 FREE 空位（depth5）
        assertThat(comp.getToPosition()).isEqualTo("S1-D05");
        assertThat(comp.getStepRole()).isEqualTo("REHANDLE_BACK");
        assertThat(comp.getChainNo()).isEqualTo("CH-9");
        assertThat(comp.getTaskNo()).isEqualTo("T9");
        assertThat(comp.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(comp.getAfterFromState()).isEqualTo(PositionState.FREE);
        // expect 留空：补偿不走执行前置校验
        assertThat(comp.getExpectFromState()).isNull();
        assertThat(comp.getExpectToState()).isNull();

        // 无下发通道（stepExecutor 为 null）时仅构造不下发，不抛异常
        assertThat(compensationService.compensateChainCancellation(plan)).isEqualTo(1);
    }

    @Test
    @DisplayName("链取消：支架已回迁（REHANDLE_BACK 已完成）→ 无需补偿")
    void noCompensationWhenDockAlreadyReturned() {
        addStackPosition("S1-D01", "L01-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S1-D04", "L01-S01", 4, PositionState.FREE);
        addStackPosition("S1-D05", "L01-S01", 5, PositionState.FREE);
        addDock("TP-1");

        TaskPlan plan = new TaskPlan("T9");
        plan.setChainNo("CH-9");
        plan.addStep(step("T9", 1, "REHANDLE_OUT", "S1-D04", "TP-1", StepStatus.DONE, "CH-9"));
        plan.addStep(step("T9", 2, "TARGET_MOVE", "S1-D01", "SHIP-1", StepStatus.DONE, "CH-9"));
        plan.addStep(step("T9", 3, "REHANDLE_BACK", "TP-1", "S1-D04", StepStatus.DONE, "CH-9"));

        assertThat(compensationService.buildChainRehandleBacks(plan)).isEmpty();
        assertThat(compensationService.compensateChainCancellation(plan)).isZero();
    }

    @Test
    @DisplayName("普通任务取消（无 LIFO 角色）→ 空操作")
    void noOpForNonLifoPlan() {
        TaskPlan plan = new TaskPlan("T10");
        plan.addStep(step("T10", 1, null, "A", "B", StepStatus.DONE, null));

        assertThat(compensationService.buildChainRehandleBacks(plan)).isEmpty();
    }
}
