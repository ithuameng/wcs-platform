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
        addStackPosition(code, "STORAGE", lane, stack, depth, state);
    }

    /** 指定区域类型的栈位（一层 BUFFER 区栈允许 HAS_RACK 空架，STORAGE 禁止） */
    private void addStackPosition(String code, String zone, String lane, String stack, int depth,
                                  PositionState state) {
        positions.put(code, new Position(code, zone, state,
                null, depth, depth, 2, lane, stack, depth));
    }

    private void addDock(String code, String lane, int layer) {
        positions.put(code, new Position(code, "DOCK", PositionState.FREE,
                null, null, null, layer, lane, null, null));
    }

    /** 指定楼层的栈位（一层/二层同层接驳测试用） */
    private void addStackPosition(String code, String zone, String lane, int layer,
                                  String stack, int depth, PositionState state) {
        positions.put(code, new Position(code, zone, state,
                null, depth, depth, layer, lane, stack, depth));
    }

    /** 带栈/深度的 DOCK 位：验证接驳栈内 LIFO */
    private void addDockStack(String code, String lane, int layer, String stack, int depth,
                              PositionState state) {
        positions.put(code, new Position(code, "DOCK", state,
                null, depth, depth, layer, lane, stack, depth));
    }

    /** 发货位/出库缓存位（非 DOCK 区，不参与接驳位选取；非 STORAGE 区不触发存储区状态收敛） */
    private void addShip(String code, String lane) {
        positions.put(code, new Position(code, "OUTBOUND_BUFFER", PositionState.FREE,
                null, null, null, 1, lane, null, null));
    }

    /** 给库位打 QC 业务锁（模拟质检扣留/人工挂起，库位状态仍是 FREE） */
    private void addBusinessLock(String code) {
        positions.get(code).setBusinessLocks(java.util.List.of(new com.warehouse.wcs.model.LocationLock(
                "LK-" + code, code, com.warehouse.wcs.model.LocationLockType.QC,
                "质检扣留", com.warehouse.wcs.model.LockReleaseMode.MANUAL,
                null, null, "tester", System.currentTimeMillis())));
    }

    /** 模拟库位被其他任务占用中（编排期预锁/执行中） */
    private void lockByOtherTask(String code) {
        positions.get(code).restoreLock("OTHER-TASK", positions.get(code).getState(),
                System.currentTimeMillis());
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
        // DOCK 栈 LIFO：后放入 TP-2 的支架先回迁；源栈压实到腾空的目标位 S1-D03-F02
        assertThat(steps.get(3).getFromPosition()).isEqualTo("TP-2");
        assertThat(steps.get(3).getToPosition()).isEqualTo("S1-D03-F02");
        assertThat(steps.get(4).getFromPosition()).isEqualTo("TP-1");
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
        // 回迁落点在源栈内；DOCK 栈 LIFO + 源栈压实：TP-2 → SA-D1，TP-1 → SA-D2
        assertThat(steps.get(3).getToPosition()).isEqualTo("SA-D1");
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
    @DisplayName("出库目标传栈编码：选目标栈「先里后外」压实后的第一个 FREE 空位")
    void outboundToStackPicksInnermostFree() {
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
        // 先里后外：紧贴现占用位的最里 FREE（depth4），不在栈内留不可达空洞
        assertThat(plan.getAllSteps().get(0).getToPosition()).isEqualTo("SHIP-D");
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

    // ==================== 边界找茬：出库 ====================

    @Test
    @DisplayName("出库源位为空（FREE）：拒绝——无货无架无内容可出")
    void outboundSourceFreeRejected() {
        addStackPosition("S8-A", "L01", "L08-S01", 1, PositionState.FREE);
        addShip("SHIP-8", "L01");

        TaskPlan plan = planner.planOutbound("T14", "S8-A", "SHIP-8");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("源位为空");
    }

    @Test
    @DisplayName("出库源位被其他任务锁定（LOCKED）：拒绝——防止两个任务同时动同一支架")
    void outboundSourceLockedRejected() {
        addStackPosition("S8b-A", "L01", "L08b-S01", 1, PositionState.HAS_RACK_GOODS);
        lockByOtherTask("S8b-A");

        TaskPlan plan = planner.planOutbound("T14b", "S8b-A", "SHIP-8");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("源位被其他任务锁定");
    }

    @Test
    @DisplayName("出库源位不是栈位：拒绝")
    void outboundSourceNotStackPositionRejected() {
        addDock("TP-9", "L01", 2);

        TaskPlan plan = planner.planOutbound("T15", "TP-9", "SHIP-8");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("不是 LIFO 栈位");
    }

    @Test
    @DisplayName("出库源位不存在：拒绝")
    void outboundSourceNotExistRejected() {
        TaskPlan plan = planner.planOutbound("T16", "NOPE-X", "SHIP-8");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("出库源位不存在");
    }

    @Test
    @DisplayName("出库精确目标位已被占用：拒绝——防止 AGV 把货放到有货的位上")
    void outboundExactTargetOccupiedRejected() {
        addStackPosition("S9-A", "L01", "L09-S01", 1, PositionState.HAS_RACK_GOODS);
        positions.put("SHIP-9", new Position("SHIP-9", "OUTBOUND_BUFFER",
                PositionState.HAS_RACK_GOODS, null, null, null, 1, "L01", null, null));

        TaskPlan plan = planner.planOutbound("T17", "S9-A", "SHIP-9");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("目标位不可用");
    }

    @Test
    @DisplayName("出库精确目标位被其他任务锁定：拒绝")
    void outboundExactTargetLockedRejected() {
        addStackPosition("S9b-A", "L01", "L09b-S01", 1, PositionState.HAS_RACK_GOODS);
        addShip("SHIP-9b", "L01");
        lockByOtherTask("SHIP-9b");

        TaskPlan plan = planner.planOutbound("T17b", "S9b-A", "SHIP-9b");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("目标位不可用");
    }

    @Test
    @DisplayName("出库目标位有业务锁（QC 扣留）：拒绝")
    void outboundExactTargetBusinessLockRejected() {
        addStackPosition("S9c-A", "L01", "L09c-S01", 1, PositionState.HAS_RACK_GOODS);
        addShip("SHIP-9c", "L01");
        addBusinessLock("SHIP-9c");

        TaskPlan plan = planner.planOutbound("T17c", "S9c-A", "SHIP-9c");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("业务锁");
    }

    @Test
    @DisplayName("出库精确目标与源同栈：拒绝（同栈移动是移库语义）")
    void outboundExactTargetSameStackRejected() {
        addStackPosition("S10-A", "L01", "L10-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S10-B", "L01", "L10-S01", 2, PositionState.FREE);

        TaskPlan plan = planner.planOutbound("T20", "S10-A", "S10-B");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("同栈");
    }

    @Test
    @DisplayName("目标是接驳位时，倒出支架不得占用目标接驳位（排除目标位选接驳位）")
    void outboundDockExcludesTargetDock() {
        addStackPosition("S11-A", "L01", "L11-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S11-B", "L01", "L11-S01", 2, PositionState.HAS_RACK_GOODS);
        // 目标接驳位编码字母序在前：不排除时倒出支架会被错误地放到目标位上
        positions.put("A-DOCK", new Position("A-DOCK", "DOCK", PositionState.FREE,
                null, null, null, 2, "L01", null, null));
        positions.put("B-DOCK", new Position("B-DOCK", "DOCK", PositionState.FREE,
                null, null, null, 2, "L01", null, null));

        TaskPlan plan = planner.planOutbound("T19", "S11-A", "A-DOCK");

        assertThat(plan).isNotNull();
        List<TaskStep> steps = plan.getAllSteps();
        assertThat(steps).hasSize(3);
        // 倒出支架去备用接驳位，目标位留给目标货物
        assertThat(steps.get(0).getToPosition()).isEqualTo("B-DOCK");
        assertThat(steps.get(1).getToPosition()).isEqualTo("A-DOCK");
    }

    @Test
    @DisplayName("倒出接驳位有业务锁：跳过，选下一个可用接驳位")
    void outboundSkipsBusinessLockedDock() {
        addStackPosition("S16c-A", "L01", "L16c-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S16c-B", "L01", "L16c-S01", 2, PositionState.HAS_RACK_GOODS);
        addDock("A-DOCK", "L01", 2);
        addDock("B-DOCK", "L01", 2);
        addShip("SHIP-1", "L01");
        addBusinessLock("A-DOCK");

        TaskPlan plan = planner.planOutbound("T26", "S16c-A", "SHIP-1");

        assertThat(plan).isNotNull();
        assertThat(plan.getAllSteps().get(0).getToPosition()).isEqualTo("B-DOCK");
    }

    // ==================== 边界找茬：移库 ====================

    @Test
    @DisplayName("移库同栈：拒绝")
    void moveSameStackRejected() {
        addStackPosition("S12-A", "L01", "L12-S01", 1, PositionState.HAS_RACK_GOODS);

        TaskPlan plan = planner.planMove("T21", "S12-A", "L12-S01");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("同栈移库");
    }

    @Test
    @DisplayName("移库源位为空（FREE）：拒绝")
    void moveSourceFreeRejected() {
        addStackPosition("S12b-A", "L01", "L12b-S01", 1, PositionState.FREE);

        TaskPlan plan = planner.planMove("T21b", "S12b-A", "L12b-S02");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("源位为空");
    }

    @Test
    @DisplayName("移库源位被其他任务锁定：拒绝")
    void moveSourceLockedRejected() {
        addStackPosition("S12c-A", "L01", "L12c-S01", 1, PositionState.HAS_RACK_GOODS);
        lockByOtherTask("S12c-A");

        TaskPlan plan = planner.planMove("T21c", "S12c-A", "L12c-S02");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("移库源位被其他任务锁定");
    }

    @Test
    @DisplayName("移库目标栈已满：拒绝")
    void moveTargetStackFullRejected() {
        addStackPosition("S13-A", "L01", "L13-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S13-T1", "L01", "L13-S02", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S13-T2", "L01", "L13-S02", 2, PositionState.HAS_RACK_GOODS);

        TaskPlan plan = planner.planMove("T22", "S13-A", "L13-S02");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("目标栈无可入库位");
    }

    @Test
    @DisplayName("移库目标栈不存在（无任何库位）：拒绝")
    void moveTargetStackNonexistentRejected() {
        addStackPosition("S13b-A", "L01", "L13b-S01", 1, PositionState.HAS_RACK_GOODS);

        TaskPlan plan = planner.planMove("T22b", "S13b-A", "L13b-NOPE");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("目标栈无可入库位");
        // 栈整体不存在时 pickNextFreeDepth 也返回 null，同样归入"目标容量不足"：
        // 等库位补建或目标栈释放后重试即可，故与"栈已满"共用 40903
        assertThat(failureContext.getLastFailureCode())
            .isEqualTo(OrchestrationFailureContext.CODE_TARGET_FULL);
    }

    @Test
    @DisplayName("目标容量不足带结构化码 40903：上层据此自动排队重试")
    void targetCapacityFailureCarriesStructuredCode() {
        addStackPosition("S15-A", "L01", "L15-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S15-T1", "L01", "L15-S02", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S15-T2", "L01", "L15-S02", 2, PositionState.HAS_RACK_GOODS);

        TaskPlan plan = planner.planMove("T23", "S15-A", "L15-S02");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("目标栈无可入库位");
        assertThat(failureContext.getLastFailureCode())
            .isEqualTo(OrchestrationFailureContext.CODE_TARGET_FULL);
    }

    @Test
    @DisplayName("永久性失败不带结构化码：不得被上层误判为可排队重试")
    void permanentFailureKeepsNullCode() {
        addStackPosition("S15b-A", "L01", "L15b-S01", 1, PositionState.HAS_RACK_GOODS);

        // 同栈移库属永久性拒绝（不支持），不带码——上层应判失败而非排队
        TaskPlan plan = planner.planMove("T23b", "S15b-A", "L15b-S01");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("同栈移库暂不支持");
        assertThat(failureContext.getLastFailureCode()).isNull();
    }

    @Test
    @DisplayName("移库目标栈空位有业务锁：跳过，选下一个空位")
    void moveSkipsBusinessLockedTargetSlot() {
        addStackPosition("S14-A", "L01", "L14-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S14-T1", "L01", "L14-S02", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S14-T2", "L01", "L14-S02", 2, PositionState.FREE);
        addStackPosition("S14-T3", "L01", "L14-S02", 3, PositionState.FREE);
        addBusinessLock("S14-T2");

        TaskPlan plan = planner.planMove("T23", "S14-A", "L14-S02");

        assertThat(plan).isNotNull();
        assertThat(plan.getAllSteps()).hasSize(1);
        assertThat(plan.getAllSteps().get(0).getToPosition()).isEqualTo("S14-T3");
    }

    // ==================== 边界找茬：入库 ====================

    @Test
    @DisplayName("入库来源位被其他任务锁定：拒绝")
    void inboundSourceLockedRejected() {
        addDock("TP-20", "L01", 2);
        addStackPosition("S15-T1", "L01", "L15-S02", 1, PositionState.FREE);
        lockByOtherTask("TP-20");

        TaskPlan plan = planner.planInbound("T24", "TP-20", "L15-S02");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("入库来源位被其他任务锁定");
    }

    @Test
    @DisplayName("入库来源位是栈位且有遮挡：自动拆解解阻链（倒出→入库→回迁）")
    void inboundFromStackWithBlockersBuildsChain() {
        addStackPosition("S15-A", "L01", "L15-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S15-B", "L01", "L15-S01", 2, PositionState.HAS_RACK_GOODS);
        addDock("TP-40", "L01", 2);
        addStackPosition("S15-T1", "L01", "L15-S02", 1, PositionState.FREE);

        TaskPlan plan = planner.planInbound("T25", "S15-A", "L15-S02");

        assertThat(plan).isNotNull();
        List<TaskStep> steps = plan.getAllSteps();
        assertThat(steps).hasSize(3);
        assertThat(steps.get(0).getStepRole()).isEqualTo("REHANDLE_OUT");
        assertThat(steps.get(0).getFromPosition()).isEqualTo("S15-B");
        assertThat(steps.get(0).getToPosition()).isEqualTo("TP-40");
        assertThat(steps.get(1).getStepRole()).isEqualTo("INBOUND");
        assertThat(steps.get(1).getFromPosition()).isEqualTo("S15-A");
        // 入库落点语义固定有货
        assertThat(steps.get(1).getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(steps.get(2).getStepRole()).isEqualTo("REHANDLE_BACK");
        // 回迁压实到腾空的来源位，而不是遮挡物原位置
        assertThat(steps.get(2).getToPosition()).isEqualTo("S15-A");
    }

    @Test
    @DisplayName("入库遮挡链接驳位不足：拒绝")
    void inboundChainInsufficientDocksRejected() {
        addStackPosition("S15b-A", "L01", "L15b-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S15b-B", "L01", "L15b-S01", 2, PositionState.HAS_RACK_GOODS);
        addStackPosition("S15b-C", "L01", "L15b-S01", 3, PositionState.HAS_RACK_GOODS);
        addStackPosition("S15b-T1", "L01", "L15b-S02", 1, PositionState.FREE);

        TaskPlan plan = planner.planInbound("T25b", "S15b-A", "L15b-S02");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("接驳位不足");
    }

    @Test
    @DisplayName("入库来源位被空架遮挡：倒出空架、入库、空架回迁状态保留")
    void inboundWithRackOnlyBlockerKeepsState() {
        addStackPosition("S15c-A", "INBOUND_BUFFER", "L01", "L15c-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S15c-B", "INBOUND_BUFFER", "L01", "L15c-S01", 2, PositionState.HAS_RACK);
        addDock("TP-41", "L01", 2);
        addStackPosition("S15c-T1", "L01", "L15c-S02", 1, PositionState.FREE);

        TaskPlan plan = planner.planInbound("T25c", "S15c-A", "L15c-S02");

        assertThat(plan).isNotNull();
        List<TaskStep> steps = plan.getAllSteps();
        assertThat(steps).hasSize(3);
        assertThat(steps.get(0).getAfterToState()).isEqualTo(PositionState.HAS_RACK);
        assertThat(steps.get(2).getAfterToState()).isEqualTo(PositionState.HAS_RACK);
    }

    @Test
    @DisplayName("入库目标栈已满：拒绝")
    void inboundTargetStackFullRejected() {
        addDock("TP-21", "L01", 2);
        addStackPosition("S15c-T1", "L01", "L15c-S02", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S15c-T2", "L01", "L15c-S02", 2, PositionState.HAS_RACK_GOODS);

        TaskPlan plan = planner.planInbound("T25b", "TP-21", "L15c-S02");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("目标栈无可入库位");
    }

    @Test
    @DisplayName("入库目标栈与来源位同栈：拒绝（等于同栈移动）")
    void inboundSameStackRejected() {
        addStackPosition("S16-A", "L01", "L16-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S16-B", "L01", "L16-S01", 2, PositionState.FREE);

        TaskPlan plan = planner.planInbound("T25c", "S16-A", "L16-S01");

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("同栈");
    }

    @Test
    @DisplayName("入库目标栈空位有业务锁：跳过，选下一个空位")
    void inboundSkipsBusinessLockedTargetSlot() {
        addDock("TP-22", "L01", 2);
        addStackPosition("S17-T1", "L01", "L17-S02", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("S17-T2", "L01", "L17-S02", 2, PositionState.FREE);
        addStackPosition("S17-T3", "L01", "L17-S02", 3, PositionState.FREE);
        addBusinessLock("S17-T2");

        TaskPlan plan = planner.planInbound("T27", "TP-22", "L17-S02");

        assertThat(plan).isNotNull();
        assertThat(plan.getAllSteps().get(0).getToPosition()).isEqualTo("S17-T3");
    }

    @Test
    @DisplayName("空架遮挡回迁：空架状态全程保留（回迁落点仍是 HAS_RACK，不被归一成 HAS_RACK_GOODS）")
    void outboundRackOnlyBlockerKeepsState() {
        // 一层收货栈（BUFFER/STORAGE 均允许 HAS_RACK；此处用 BUFFER 保持一层语义清晰）
        addStackPosition("S18-A", "INBOUND_BUFFER", "L01", "L18-S01", 1, PositionState.HAS_RACK_GOODS);
        // 外侧是纯空架（HAS_RACK）：同样是遮挡，同样要倒出，且回迁后不能"变有货"
        addStackPosition("S18-B", "INBOUND_BUFFER", "L01", "L18-S01", 2, PositionState.HAS_RACK);
        addDock("TP-30", "L01", 2);
        addShip("SHIP-30", "L01");

        TaskPlan plan = planner.planOutbound("T28", "S18-A", "SHIP-30");

        assertThat(plan).isNotNull();
        List<TaskStep> steps = plan.getAllSteps();
        assertThat(steps).hasSize(3);
        // 倒出空架到接驳位：落点状态 = HAS_RACK
        assertThat(steps.get(0).getToPosition()).isEqualTo("TP-30");
        assertThat(steps.get(0).getAfterToState()).isEqualTo(PositionState.HAS_RACK);
        // 回迁空架到栈内：落点状态 = HAS_RACK（修复点：原 storageAfterState 会归一成 HAS_RACK_GOODS）
        assertThat(steps.get(2).getAfterToState()).isEqualTo(PositionState.HAS_RACK);
    }

    @Test
    @DisplayName("同层接驳：一层源位只用一层 DOCK 栈，按深度放入并逆序回迁")
    void layer1UsesLayer1DockStackLifo() {
        addStackPosition("L1-S1", "INBOUND_BUFFER", "L01", 1, "F1-L01-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("L1-S2", "INBOUND_BUFFER", "L01", 1, "F1-L01-S01", 2, PositionState.HAS_RACK_GOODS);
        addStackPosition("L1-S3", "INBOUND_BUFFER", "L01", 1, "F1-L01-S01", 3, PositionState.HAS_RACK_GOODS);
        addDockStack("L1-D1", "L01", 1, "F1-L01-S09", 1, PositionState.FREE);
        addDockStack("L1-D2", "L01", 1, "F1-L01-S09", 2, PositionState.FREE);
        addDockStack("L2-D1", "L01", 2, "L02-S01", 1, PositionState.FREE);
        addDockStack("L2-D2", "L01", 2, "L02-S01", 2, PositionState.FREE);
        addShip("SHIP-L1", "L01");

        TaskPlan plan = planner.planOutbound("T-L1", "L1-S1", "SHIP-L1");

        assertThat(plan).isNotNull();
        List<TaskStep> steps = plan.getAllSteps();
        assertThat(steps).hasSize(5);
        assertThat(steps.get(0).getToPosition()).isEqualTo("L1-D1");
        assertThat(steps.get(1).getToPosition()).isEqualTo("L1-D2");
        assertThat(steps).noneMatch(s -> "REHANDLE_OUT".equals(s.getStepRole())
                && s.getToPosition().startsWith("L2-"));
        // 后放入 L1-D2 的支架先回迁；源栈压实到腾空的 L1-S1、L1-S2
        assertThat(steps.get(3).getFromPosition()).isEqualTo("L1-D2");
        assertThat(steps.get(3).getToPosition()).isEqualTo("L1-S1");
        assertThat(steps.get(4).getFromPosition()).isEqualTo("L1-D1");
        assertThat(steps.get(4).getToPosition()).isEqualTo("L1-S2");
    }

    @Test
    @DisplayName("同层接驳：二层源位即使一层同 lane，也只用二层 DOCK（楼层优先）")
    void layer2UsesLayer2DockBeforeSameLaneLayer1() {
        addStackPosition("L2-S1", "STORAGE", "L01", 2, "L02-S05", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("L2-S2", "STORAGE", "L01", 2, "L02-S05", 2, PositionState.HAS_RACK_GOODS);
        addStackPosition("L2-S3", "STORAGE", "L01", 2, "L02-S05", 3, PositionState.HAS_RACK_GOODS);
        addDockStack("L1-D1", "L01", 1, "F1-L01-S09", 1, PositionState.FREE);
        addDockStack("L1-D2", "L01", 1, "F1-L01-S09", 2, PositionState.FREE);
        addDockStack("L2-D1", "L02", 2, "L02-S01", 1, PositionState.FREE);
        addDockStack("L2-D2", "L02", 2, "L02-S01", 2, PositionState.FREE);
        addShip("SHIP-L2", "L01");

        TaskPlan plan = planner.planOutbound("T-L2", "L2-S1", "SHIP-L2");

        assertThat(plan).isNotNull();
        List<TaskStep> steps = plan.getAllSteps();
        assertThat(steps).hasSize(5);
        assertThat(steps.get(0).getToPosition()).isEqualTo("L2-D1");
        assertThat(steps.get(1).getToPosition()).isEqualTo("L2-D2");
        assertThat(steps).noneMatch(s -> "REHANDLE_OUT".equals(s.getStepRole())
                && s.getToPosition().startsWith("L1-"));
    }

    @Test
    @DisplayName("出库落到 OUTBOUND_BUFFER 栈：按栈内「先里后外」FREE 空位选择落点")
    void outboundTargetsOutboundBufferStack() {
        addStackPosition("S1-D01", "STORAGE", "L01", "L01-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("SHIP-A", "OUTBOUND_BUFFER", "L01", 1, "F1-L01-S05", 1, PositionState.FREE);
        addStackPosition("SHIP-B", "OUTBOUND_BUFFER", "L01", 1, "F1-L01-S05", 2, PositionState.FREE);

        TaskPlan plan = planner.planOutbound("T-OB", "S1-D01", "F1-L01-S05");

        assertThat(plan).isNotNull();
        assertThat(plan.getAllSteps()).hasSize(1);
        // 先里后外：优先占最里 FREE（depth1）
        assertThat(plan.getAllSteps().get(0).getToPosition()).isEqualTo("SHIP-A");
        assertThat(plan.getToCode()).isEqualTo("SHIP-A");
    }

    @Test
    @DisplayName("同层 DOCK 栈接驳：空架遮挡放入/回迁保持 HAS_RACK")
    void dockStackKeepsEmptyRackState() {
        addStackPosition("L1-R1", "INBOUND_BUFFER", "L01", 1, "F1-L01-S02", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("L1-R2", "INBOUND_BUFFER", "L01", 1, "F1-L01-S02", 2, PositionState.HAS_RACK);
        addDockStack("L1-D3", "L01", 1, "F1-L01-S10", 1, PositionState.FREE);
        addShip("SHIP-R1", "L01");

        TaskPlan plan = planner.planOutbound("T-R1", "L1-R1", "SHIP-R1");

        assertThat(plan).isNotNull();
        List<TaskStep> steps = plan.getAllSteps();
        assertThat(steps).hasSize(3);
        assertThat(steps.get(0).getToPosition()).isEqualTo("L1-D3");
        assertThat(steps.get(0).getAfterToState()).isEqualTo(PositionState.HAS_RACK);
        assertThat(steps.get(2).getAfterToState()).isEqualTo(PositionState.HAS_RACK);
    }

    @Test
    @DisplayName("回迁压实：源栈原有内层空洞也会被优先填满")
    void rehandleBackCompactsIntoInnerHoles() {
        addStackPosition("H-D1", "INBOUND_BUFFER", "L01", 1, "F1-L01-S03", 1, PositionState.FREE);
        addStackPosition("H-D2", "INBOUND_BUFFER", "L01", 1, "F1-L01-S03", 2, PositionState.FREE);
        addStackPosition("H-D3", "INBOUND_BUFFER", "L01", 1, "F1-L01-S03", 3, PositionState.HAS_RACK_GOODS);
        addStackPosition("H-D4", "INBOUND_BUFFER", "L01", 1, "F1-L01-S03", 4, PositionState.HAS_RACK_GOODS);
        addDock("TP-H", "L01", 1);
        addShip("SHIP-H", "L01");

        TaskPlan plan = planner.planOutbound("T-H", "H-D3", "SHIP-H");

        assertThat(plan).isNotNull();
        List<TaskStep> steps = plan.getAllSteps();
        assertThat(steps).hasSize(3);
        assertThat(steps.get(0).getToPosition()).isEqualTo("TP-H");
        // 不回原位 H-D4，而是压实到原本就空着的最里层 H-D1
        assertThat(steps.get(2).getToPosition()).isEqualTo("H-D1");
    }

    @Test
    @DisplayName("移库：STORAGE 空架 HAS_RACK 可移库，MOVE 与回迁均保持 HAS_RACK")
    void moveEmptyRackKeepsStateInStorage() {
        addStackPosition("M-D1", "STORAGE", "L02", 2, "L02-S08", 1, PositionState.HAS_RACK);
        addStackPosition("M-D2", "STORAGE", "L02", 2, "L02-S08", 2, PositionState.HAS_RACK);
        addStackPosition("MT-D1", "STORAGE", "L02", 2, "L02-S09", 1, PositionState.FREE);
        addDock("TP-M", "L02", 2);

        TaskPlan plan = planner.planMove("T-M", "M-D1", "L02-S09");

        assertThat(plan).isNotNull();
        List<TaskStep> steps = plan.getAllSteps();
        assertThat(steps).hasSize(3);
        assertThat(steps).extracting(TaskStep::getStepRole)
                .containsExactly("REHANDLE_OUT", "MOVE", "REHANDLE_BACK");
        assertThat(steps.get(1).getToPosition()).isEqualTo("MT-D1");
        assertThat(steps.get(1).getAfterToState()).isEqualTo(PositionState.HAS_RACK);
        assertThat(steps.get(2).getToPosition()).isEqualTo("M-D1");
        assertThat(steps.get(2).getAfterToState()).isEqualTo(PositionState.HAS_RACK);
    }

    // ==================== 批量规划（同源栈一次解阻） ====================

    @Test
    @DisplayName("批量出库：同源栈两目标位，遮挡位只倒出/回迁各一次（N+2 步而非 2N+2）")
    void outboundBatchSingleDrain() {
        // 源栈 L20-S01：d1,d2 为目标，d3 有货但不在本次目标内（外侧遮挡）
        addStackPosition("B-D1", "STORAGE", "L20", "L20-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("B-D2", "STORAGE", "L20", "L20-S01", 2, PositionState.HAS_RACK_GOODS);
        addStackPosition("B-D3", "STORAGE", "L20", "L20-S01", 3, PositionState.HAS_RACK_GOODS);
        addDock("B-TP1", "L20", 2);
        // 发货位栈：给两个空位
        addStackPosition("B-OUT1", "OUTBOUND_BUFFER", "L20", "L20-SHIP", 1, PositionState.FREE);
        addStackPosition("B-OUT2", "OUTBOUND_BUFFER", "L20", "L20-SHIP", 2, PositionState.FREE);

        TaskPlan plan = planner.planOutboundBatch("TB1", List.of("B-D2", "B-D1"), List.of("L20-SHIP"));

        assertThat(plan).isNotNull();
        List<TaskStep> steps = plan.getAllSteps();
        // 遮挡位 1 个（B-D3）+ 目标 2 个 = 倒出1 + 搬运2 + 回迁1 = 4 步
        assertThat(steps).hasSize(4);
        assertThat(steps).extracting(TaskStep::getStepRole)
                .containsExactly("REHANDLE_OUT", "TARGET_MOVE", "TARGET_MOVE", "REHANDLE_BACK");
        assertThat(steps.get(0).getFromPosition()).isEqualTo("B-D3");
        // 目标外→内：先 D2 再 D1
        assertThat(steps.get(1).getFromPosition()).isEqualTo("B-D2");
        assertThat(steps.get(2).getFromPosition()).isEqualTo("B-D1");
    }

    @Test
    @DisplayName("批量出库：逐支架建单的对照——两次单源规划合计步数明显多于批量")
    void outboundBatchFewerStepsThanPerRack() {
        addStackPosition("C-D1", "STORAGE", "L21", "L21-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("C-D2", "STORAGE", "L21", "L21-S01", 2, PositionState.HAS_RACK_GOODS);
        addStackPosition("C-D3", "STORAGE", "L21", "L21-S01", 3, PositionState.HAS_RACK_GOODS);
        addDock("C-TP1", "L21", 2);
        addDock("C-TP2", "L21", 2);
        addShip("C-SHIP", "L21");
        // 发货位栈（批量目标按栈编码解析需要有对应栈位的库位）
        addStackPosition("C-OUT1", "OUTBOUND_BUFFER", "L21", "L21-SHIP", 1, PositionState.FREE);
        addStackPosition("C-OUT2", "OUTBOUND_BUFFER", "L21", "L21-SHIP", 2, PositionState.FREE);

        // 单源位分别规划：D2 先（D3 挡）3 步；再 D1（D2 挡）5 步 → 合计 8 步
        TaskPlan single1 = planner.planOutbound("TC-s1", "C-D2", "C-SHIP");
        TaskPlan single2 = planner.planOutbound("TC-s2", "C-D1", "C-SHIP");
        assertThat(single1).isNotNull();
        assertThat(single2).isNotNull();
        int perRackTotal = single1.getAllSteps().size() + single2.getAllSteps().size();

        // 批量：一次解阻（D3 遮挡）→ 2 目标 → 1 回迁 = 4 步
        TaskPlan batch = planner.planOutboundBatch("TC-b", List.of("C-D2", "C-D1"), List.of("L21-SHIP"));
        assertThat(batch).isNotNull();
        assertThat(batch.getAllSteps()).hasSize(4);
        assertThat(perRackTotal).isGreaterThan(batch.getAllSteps().size());
    }

    @Test
    @DisplayName("批量出库：不同源栈拒绝")
    void outboundBatchRejectsMixedStacks() {
        addStackPosition("D1-A", "STORAGE", "L22", "L22-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("D1-B", "STORAGE", "L22", "L22-S02", 1, PositionState.HAS_RACK_GOODS);
        addShip("D1-SHIP", "L22");

        TaskPlan plan = planner.planOutboundBatch("TD1", List.of("D1-A", "D1-B"), List.of("L22-SHIP"));

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("同源栈");
    }

    @Test
    @DisplayName("批量出库：目标栈空位不足拒绝")
    void outboundBatchFailsWhenTargetShort() {
        addStackPosition("E-D1", "STORAGE", "L23", "L23-S01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("E-D2", "STORAGE", "L23", "L23-S01", 2, PositionState.HAS_RACK_GOODS);
        // 目标栈仅 1 个空位，却要出 2 个
        addStackPosition("E-OUT1", "OUTBOUND_BUFFER", "L23", "L23-SHIP", 1, PositionState.FREE);

        TaskPlan plan = planner.planOutboundBatch("TE1", List.of("E-D2", "E-D1"), List.of("L23-SHIP"));

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("可用空位不足");
    }

    @Test
    @DisplayName("批量入库：同来源栈两支架，统一目标栈各自落位，遮挡位只搬一轮")
    void inboundBatchSingleDrain() {
        // 来源栈（一层收货位栈）d1,d2 待上架，d3 遮挡未在本次内
        addStackPosition("I-D1", "INBOUND_BUFFER", "L24", 1, "L24-R01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("I-D2", "INBOUND_BUFFER", "L24", 1, "L24-R01", 2, PositionState.HAS_RACK_GOODS);
        addStackPosition("I-D3", "INBOUND_BUFFER", "L24", 1, "L24-R01", 3, PositionState.HAS_RACK_GOODS);
        addDock("I-TP1", "L24", 1);
        // 目标存储栈：3 个空位
        addStackPosition("I-S1", "STORAGE", "L24", "L24-S01", 1, PositionState.FREE);
        addStackPosition("I-S2", "STORAGE", "L24", "L24-S01", 2, PositionState.FREE);
        addStackPosition("I-S3", "STORAGE", "L24", "L24-S01", 3, PositionState.FREE);

        TaskPlan plan = planner.planInboundBatch("TI1", List.of("I-D1", "I-D2"), List.of("L24-S01"));

        assertThat(plan).isNotNull();
        List<TaskStep> steps = plan.getAllSteps();
        // 遮挡 1（I-D3）+ 2 目标 = 倒出1 + INBOUND×2 + 回迁1 = 4 步
        assertThat(steps).hasSize(4);
        assertThat(steps).extracting(TaskStep::getStepRole)
                .containsExactly("REHANDLE_OUT", "INBOUND", "INBOUND", "REHANDLE_BACK");
        // 两个 INBOUND 落到同一目标栈的不同（由里向外）库位
        assertThat(steps.get(1).getToPosition()).isEqualTo("I-S1");
        assertThat(steps.get(2).getToPosition()).isEqualTo("I-S2");
    }

    @Test
    @DisplayName("批量入库：目标栈数量既非 1 也非来源数时拒绝")
    void inboundBatchRejectsMismatchedTargets() {
        addStackPosition("J-D1", "INBOUND_BUFFER", "L25", 1, "L25-R01", 1, PositionState.HAS_RACK_GOODS);
        addStackPosition("J-D2", "INBOUND_BUFFER", "L25", 1, "L25-R01", 2, PositionState.HAS_RACK_GOODS);
        addStackPosition("J-S1", "STORAGE", "L25", "L25-S01", 1, PositionState.FREE);

        TaskPlan plan = planner.planInboundBatch("TJ1", List.of("J-D1", "J-D2"),
                List.of("L25-S01", "L25-S02", "L25-S03"));

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("目标栈数量不匹配");
    }
}
