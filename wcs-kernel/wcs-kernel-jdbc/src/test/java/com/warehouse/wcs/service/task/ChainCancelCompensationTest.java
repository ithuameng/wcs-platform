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

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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

    private void injectStepExecutor(StepExecutor stepExecutor) throws Exception {
        Field field = CompensationService.class.getDeclaredField("stepExecutor");
        field.setAccessible(true);
        field.set(compensationService, stepExecutor);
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
        // 回迁落点 = 最外已占深度之后的第一个可达 FREE（depth4），压实而非回原位
        assertThat(comp.getToPosition()).isEqualTo("S1-D04");
        assertThat(comp.getStepRole()).isEqualTo("REHANDLE_BACK");
        assertThat(comp.getChainNo()).isEqualTo("CH-9");
        assertThat(comp.getTaskNo()).isEqualTo("T9");
        assertThat(comp.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(comp.getAfterFromState()).isEqualTo(PositionState.FREE);
        // expect 留空：补偿不走执行前置校验
        assertThat(comp.getExpectFromState()).isNull();
        assertThat(comp.getExpectToState()).isNull();

        // 无下发通道（stepExecutor 为 null）时仅构造不下发，返回实际下发数 0
        assertThat(compensationService.compensateChainCancellation(plan)).isZero();
    }

    @Test
    @DisplayName("链取消：有下发通道时实际下发补偿，返回值等于下发数")
    void dispatchesRehandleBackWhenExecutorAvailable() throws Exception {
        addStackPosition("S1-D01", "L01-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S1-D04", "L01-S01", 4, PositionState.FREE);
        addDock("TP-1");

        StepExecutor stepExecutor = mock(StepExecutor.class);
        injectStepExecutor(stepExecutor);

        TaskPlan plan = new TaskPlan("T9");
        plan.setChainNo("CH-9");
        plan.addStep(step("T9", 1, "REHANDLE_OUT", "S1-D04", "TP-1", StepStatus.DONE, "CH-9"));
        plan.addStep(step("T9", 2, "REHANDLE_BACK", "TP-1", "S1-D04", StepStatus.CANCELLED, "CH-9"));

        assertThat(compensationService.compensateChainCancellation(plan)).isEqualTo(1);
        verify(stepExecutor, times(1)).dispatchExternalCompensation(any(TaskStep.class), any(TaskStep.class));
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

    @Test
    @DisplayName("链取消多接驳位：按 LIFO 逆序回迁，且不重复占用同一落点")
    void buildsRehandleBacksInLifoOrder() {
        addStackPosition("S2-D01", "L01-S02", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S2-D03", "L01-S02", 3, PositionState.FREE);
        addStackPosition("S2-D04", "L01-S02", 4, PositionState.FREE);
        addStackPosition("S2-D05", "L01-S02", 5, PositionState.FREE);
        addDock("TP-1");
        addDock("TP-2");

        TaskPlan plan = new TaskPlan("T11");
        plan.setChainNo("CH-11");
        // 放入顺序：TP-1 → TP-2；取消时最后放入的 TP-2 必须先回迁
        plan.addStep(step("T11", 1, "REHANDLE_OUT", "S2-D04", "TP-1", StepStatus.DONE, "CH-11"));
        plan.addStep(step("T11", 2, "REHANDLE_OUT", "S2-D05", "TP-2", StepStatus.DONE, "CH-11"));

        List<TaskStep> comps = compensationService.buildChainRehandleBacks(plan);

        assertThat(comps).hasSize(2);
        assertThat(comps.get(0).getFromPosition()).isEqualTo("TP-2");
        assertThat(comps.get(0).getToPosition()).isEqualTo("S2-D03");
        assertThat(comps.get(1).getFromPosition()).isEqualTo("TP-1");
        assertThat(comps.get(1).getToPosition()).isEqualTo("S2-D04");
    }

    @Test
    @DisplayName("链取消补偿：外侧支架未倒完时，回迁到可达的最里空位而非最外空位")
    void compensationUsesReachableInnerSlot() {
        addStackPosition("S4-D01", "L01-S04", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S4-D02", "L01-S04", 2, PositionState.HAS_RACK_GOODS);
        addStackPosition("S4-D03", "L01-S04", 3, PositionState.FREE);
        addStackPosition("S4-D04", "L01-S04", 4, PositionState.FREE);
        addDock("TP-9");

        TaskPlan plan = new TaskPlan("T12");
        plan.setChainNo("CH-12");
        plan.addStep(step("T12", 1, "REHANDLE_OUT", "S4-D03", "TP-9", StepStatus.DONE, "CH-12"));

        List<TaskStep> comps = compensationService.buildChainRehandleBacks(plan);

        assertThat(comps).hasSize(1);
        // depth2 仍占用，depth3 才是可达的最里空位；不应放到更外的 depth4
        assertThat(comps.get(0).getToPosition()).isEqualTo("S4-D03");
    }

    @Test
    @DisplayName("LIFO 补偿落点写状态使用放行开关，普通路径仍走默认校验")
    void lifoCompensationUsesScopedStateWrite() {
        addStackPosition("S1-D04", "L01-S01", 4, PositionState.FREE);

        TaskStep comp = new TaskStep("COMP-1", "T20", 1, StepKind.VEHICLE_MOVE,
                StepType.CARRY.name(), null, "TP-1", "S1-D04",
                null, null, PositionState.FREE, PositionState.HAS_RACK,
                "{}", null, null, "L01");
        comp.setChainNo("CH-20");
        TaskStep origin = step("T20", 1, "REHANDLE_OUT", "S1-D04", "TP-1",
                StepStatus.DONE, "CH-20");

        compensationService.complete(comp, origin);

        verify(positionService).updateState("S1-D04", PositionState.HAS_RACK, true);
    }
}
