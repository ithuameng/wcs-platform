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

    @Test
    @DisplayName("无遮挡出库：只生成 TARGET_MOVE")
    void outboundWithoutBlockers() {
        addStackPosition("S1-D03-F02", "L01", "L01-S01", 3, PositionState.HAS_RACK_GOODS);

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
}
