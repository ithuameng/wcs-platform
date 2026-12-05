package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.position.PositionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LifoChainPlannerTest {

    private PositionService positionService;
    private OrchestrationFailureContext failureContext;
    private LifoChainPlanner planner;
    private Map<String, Position> positions;

    @BeforeEach
    void setUp() {
        positionService = mock(PositionService.class);
        failureContext = new OrchestrationFailureContext();
        planner = new LifoChainPlanner(positionService, failureContext);
        positions = new LinkedHashMap<>();
        when(positionService.getAllPositions()).thenReturn(positions);
        when(positionService.getPosition(org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(inv -> positions.get(inv.getArgument(0)));
    }

    private void addStackPosition(String code, String lane, String stack, int depth,
                                  PositionState state) {
        positions.put(code, new Position(code, "STORAGE", state,
                null, depth, depth, 2, lane, stack, depth));
    }

    private void addDock(String code, String lane, int layer) {
        positions.put(code, new Position(code, "DOCK", PositionState.FREE,
                null, null, null, layer, lane, null, null));
    }

    /** 发货位/出库缓存位（非 DOCK 区，不参与接驳位选取；非 STORAGE 区不触发存储区状态收敛） */
    private void addShip(String code, String lane) {
        positions.put(code, new Position(code, "OUTBOUND_BUFFER", PositionState.FREE,
                null, null, null, 1, lane, null, null));
    }

    @Test
    @DisplayName("无遮挡出库：只生成 TARGET_MOVE")
    void outboundWithoutBlockers() {
        addStackPosition("S1-D03-F02", "L01", "L01-S01", 3, PositionState.HAS_RACK_GOODS);
        addShip("SHIP-1", "L01");

        TaskPlan plan = planner.planOutbound("T1", "S1-D03-F02", "SHIP-1");

        assertThat(plan).isNotNull();
        assertThat(plan.getAllSteps()).hasSize(1);
        assertThat(plan.getAllSteps().get(0).getStepRole()).isEqualTo("TARGET_MOVE");
        assertThat(plan.getAllSteps().get(0).getFromPosition()).isEqualTo("S1-D03-F02");
        assertThat(plan.getAllSteps().get(0).getToPosition()).isEqualTo("SHIP-1");
    }

    @Test
    @DisplayName("外侧两个遮挡：生成 REHANDLE_OUT → TARGET_MOVE → REHANDLE_BACK")
    void outboundWithTwoBlockers() {
        addStackPosition("S1-D03-F02", "L01", "L01-S01", 3, PositionState.HAS_RACK_GOODS);
        addStackPosition("S1-D04-F02", "L01", "L01-S01", 4, PositionState.HAS_RACK_GOODS);
        addStackPosition("S1-D05-F02", "L01", "L01-S01", 5, PositionState.HAS_RACK_GOODS);
        addDock("TP-1", "L01", 2);
        addDock("TP-2", "L01", 2);
        addShip("SHIP-1", "L01");

        TaskPlan plan = planner.planOutbound("T2", "S1-D03-F02", "SHIP-1");

        assertThat(plan).isNotNull();
        List<TaskStep> steps = plan.getAllSteps();
        assertThat(steps).hasSize(5);
        assertThat(steps).extracting(TaskStep::getStepRole)
                .containsExactly("REHANDLE_OUT", "REHANDLE_OUT", "TARGET_MOVE", "REHANDLE_BACK", "REHANDLE_BACK");
        assertThat(steps.get(0).getFromPosition()).isEqualTo("S1-D05-F02");
        assertThat(steps.get(0).getToPosition()).isEqualTo("TP-1");
        assertThat(steps.get(1).getFromPosition()).isEqualTo("S1-D04-F02");
        assertThat(steps.get(1).getToPosition()).isEqualTo("TP-2");
        assertThat(steps.get(2).getFromPosition()).isEqualTo("S1-D03-F02");
        assertThat(steps.get(2).getToPosition()).isEqualTo("SHIP-1");
        assertThat(steps.get(3).getFromPosition()).isEqualTo("TP-1");
        assertThat(steps.get(3).getToPosition()).isEqualTo("S1-D05-F02");
        assertThat(steps.get(4).getFromPosition()).isEqualTo("TP-2");
        assertThat(steps.get(4).getToPosition()).isEqualTo("S1-D04-F02");
    }

    @Test
    @DisplayName("接驳位不足：规划失败")
    void outboundFailsWhenDocksInsufficient() {
        addStackPosition("S1-D03-F02", "L01", "L01-S01", 3, PositionState.HAS_RACK_GOODS);
        addStackPosition("S1-D04-F02", "L01", "L01-S01", 4, PositionState.HAS_RACK_GOODS);
        addStackPosition("S1-D05-F02", "L01", "L01-S01", 5, PositionState.HAS_RACK_GOODS);
        addDock("TP-1", "L01", 2);
        addShip("SHIP-1", "L01");

        TaskPlan plan = planner.planOutbound("T3", "S1-D03-F02", "SHIP-1");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("接驳位不足");
    }

    @Test
    @DisplayName("入库：选择目标栈下一个可用空位")
    void inboundPicksNextFreeDepth() {
        addStackPosition("S2-D01-F02", "L01", "L02-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S2-D02-F02", "L01", "L02-S01", 2, PositionState.FREE);
        addStackPosition("S2-D03-F02", "L01", "L02-S01", 3, PositionState.FREE);
        addDock("TP-1", "L01", 2);

        TaskPlan plan = planner.planInbound("T4", "TP-1", "L02-S01");

        assertThat(plan).isNotNull();
        assertThat(plan.getAllSteps()).hasSize(1);
        assertThat(plan.getAllSteps().get(0).getToPosition()).isEqualTo("S2-D02-F02");
        assertThat(plan.getAllSteps().get(0).getStepRole()).isEqualTo("INBOUND");
    }

    @Test
    @DisplayName("移库跨栈：源端解阻 + 目标栈最外空位")
    void moveCrossStack() {
        // 源栈：目标 depth1，外侧 depth2/3 遮挡
        addStackPosition("SA-D1", "L01", "L01-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("SA-D2", "L01", "L01-S01", 2, PositionState.HAS_RACK_GOODS);
        addStackPosition("SA-D3", "L01", "L01-S01", 3, PositionState.HAS_RACK_GOODS);
        // 目标栈：depth1 占用，depth2 FREE
        addStackPosition("SB-D1", "L01", "L02-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("SB-D2", "L01", "L02-S01", 2, PositionState.FREE);
        addDock("TP-1", "L01", 2);
        addDock("TP-2", "L01", 2);

        TaskPlan plan = planner.planMove("T5", "SA-D1", "L02-S01");

        assertThat(plan).isNotNull();
        List<TaskStep> steps = plan.getAllSteps();
        // 2 个遮挡倒出 + 1 个移库 + 2 个回迁
        assertThat(steps).hasSize(5);
        assertThat(steps).extracting(TaskStep::getStepRole)
                .containsExactly("REHANDLE_OUT", "REHANDLE_OUT", "MOVE", "REHANDLE_BACK", "REHANDLE_BACK");
        assertThat(steps.get(2).getFromPosition()).isEqualTo("SA-D1");
        assertThat(steps.get(2).getToPosition()).isEqualTo("SB-D2");
        // 回迁落点在源栈内
        assertThat(steps.get(3).getToPosition()).isEqualTo("SA-D3");
        assertThat(steps.get(4).getToPosition()).isEqualTo("SA-D2");
    }

    @Test
    @DisplayName("同 depth 唯一性校验：栈内深度重复时规划失败")
    void duplicateDepthFailsPlanning() {
        addStackPosition("S3-A", "L01", "L03-S01", 2, PositionState.HAS_RACK_GOODS);
        addStackPosition("S3-B", "L01", "L03-S01", 2, PositionState.FREE);  // 深度冲突
        addDock("TP-1", "L01", 2);

        TaskPlan plan = planner.planOutbound("T6", "S3-A", "SHIP-1");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("深度重复");
    }

    @Test
    @DisplayName("出库目标传栈编码：选目标栈最外 FREE 空位")
    void outboundToStackPicksOutermostFree() {
        addStackPosition("S5-A", "L01", "L05-S01", 1, PositionState.HAS_RACK_GOODS);
        addDock("TP-1", "L01", 2);
        // 目标发货栈：depth1~3 已堆放，4~5 空
        addStackPosition("SHIP-A", "L01", "L05-SHIP", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("SHIP-B", "L01", "L05-SHIP", 2, PositionState.HAS_RACK_GOODS);
        addStackPosition("SHIP-C", "L01", "L05-SHIP", 3, PositionState.HAS_RACK_GOODS);
        addStackPosition("SHIP-D", "L01", "L05-SHIP", 4, PositionState.FREE);
        addStackPosition("SHIP-E", "L01", "L05-SHIP", 5, PositionState.FREE);

        TaskPlan plan = planner.planOutbound("T11", "S5-A", "L05-SHIP");

        assertThat(plan).isNotNull();
        assertThat(plan.getAllSteps()).hasSize(1);
        assertThat(plan.getAllSteps().get(0).getStepRole()).isEqualTo("TARGET_MOVE");
        // 最外 FREE 空位（depth5），不遮挡已有支架、不被后续堆放埋住
        assertThat(plan.getAllSteps().get(0).getToPosition()).isEqualTo("SHIP-E");
    }

    @Test
    @DisplayName("出库目标传具体库位：保持精确落点语义")
    void outboundToExactPositionUnchanged() {
        addStackPosition("S5b-A", "L01", "L05b-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("SHIP-1", "L01", "L05b-SHIP", 1, PositionState.FREE);

        TaskPlan plan = planner.planOutbound("T11b", "S5b-A", "SHIP-1");

        assertThat(plan).isNotNull();
        assertThat(plan.getAllSteps().get(0).getToPosition()).isEqualTo("SHIP-1");
    }

    @Test
    @DisplayName("出库目标栈已满：规划失败")
    void outboundToFullStackFails() {
        addStackPosition("S6-A", "L01", "L06-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("SHIP-F", "L01", "L06-SHIP", 1, PositionState.HAS_RACK_GOODS);

        TaskPlan plan = planner.planOutbound("T12", "S6-A", "L06-SHIP");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("无可用空位");
    }

    @Test
    @DisplayName("出库目标与源同栈：拒绝（同栈移动是移库语义）")
    void outboundToSameStackRejected() {
        addStackPosition("S7-A", "L01", "L07-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S7-B", "L01", "L07-S01", 2, PositionState.FREE);

        TaskPlan plan = planner.planOutbound("T13", "S7-A", "L07-S01");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("同栈");
    }

    @Test
    @DisplayName("planByDirection：按方向码分发到对应规划方法")
    void planByDirectionRoutes() {
        addStackPosition("S4-D1", "L01", "L04-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S4-D2", "L01", "L04-S01", 2, PositionState.FREE);
        addDock("TP-1", "L01", 2);
        addShip("SHIP-1", "L01");

        TaskPlan out = planner.planByDirection("LIFO_OUTBOUND", "T7", "S4-D1", "SHIP-1");
        assertThat(out).isNotNull();
        assertThat(out.getAllSteps().get(0).getStepRole()).isEqualTo("TARGET_MOVE");

        TaskPlan in = planner.planByDirection("LIFO_INBOUND", "T8", "TP-1", "L04-S01");
        assertThat(in).isNotNull();
        assertThat(in.getAllSteps().get(0).getStepRole()).isEqualTo("INBOUND");

        assertThat(planner.planByDirection("UNKNOWN_DIR", "T9", "S4-D1", "SHIP-1")).isNull();
        assertThat(planner.getLastFailureSummary()).contains("未知 LIFO 方向");
    }
}
