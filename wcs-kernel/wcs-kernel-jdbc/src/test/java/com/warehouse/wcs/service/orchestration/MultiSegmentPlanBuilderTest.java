package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.position.PositionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P3-1 多段编排器单测：逐段车型、承载态推导、段间连续性、预锁回滚、非车辆步骤。
 */
class MultiSegmentPlanBuilderTest {

    private PositionService positionService;
    private OrchestrationFailureContext failureContext;
    private MultiSegmentPlanBuilder builder;

    @BeforeEach
    void setUp() {
        positionService = mock(PositionService.class);
        failureContext = new OrchestrationFailureContext();
        builder = new MultiSegmentPlanBuilder(positionService, failureContext);
        when(positionService.lockPosition(anyString(), any(), anyString())).thenReturn(true);
    }

    private Position pos(String code, ZoneType zoneType, PositionState state) {
        return new Position(code, zoneType, state, "A", 1, 1, 1);
    }

    private void stub(Position... positions) {
        for (Position p : positions) {
            when(positionService.getPosition(p.getPositionCode())).thenReturn(p);
        }
    }

    @Test
    @DisplayName("单段：默认车型 CARRY，状态按起点推导")
    void singleSegmentDefaults() {
        stub(pos("A", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS),
                pos("B", ZoneType.DOCK, PositionState.FREE));

        TaskPlan plan = builder.build("T1", Arrays.asList(SegmentSpec.move(null, "A", "B")), null, null);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(1);
        TaskStep step = plan.getAllSteps().get(0);
        assertThat(step.getVehicleClass()).isEqualTo("CARRY");
        assertThat(step.getExpectFromState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(step.getExpectToState()).isEqualTo(PositionState.FREE);
        assertThat(step.getAfterFromState()).isEqualTo(PositionState.FREE);
        assertThat(step.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(step.getKind()).isEqualTo(StepKind.VEHICLE_MOVE);
    }

    @Test
    @DisplayName("混车型：潜伏段送货车架到接驳位，搬运段接续入库")
    void mixedVehicleSegments() {
        stub(pos("BUF", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS),
                pos("DOCK", ZoneType.DOCK, PositionState.FREE),
                pos("STO", ZoneType.STORAGE, PositionState.FREE));

        List<SegmentSpec> segments = new ArrayList<>();
        segments.add(SegmentSpec.move("latent", "BUF", "DOCK"));
        segments.add(SegmentSpec.move("carry", null, "STO"));   // from 留空 → 自动衔接

        TaskPlan plan = builder.build("T2", "混车型入库", segments, "CARRY", null);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(2);
        assertThat(plan.getTaskType()).isEqualTo("混车型入库");
        assertThat(plan.getFromCode()).isEqualTo("BUF");
        assertThat(plan.getToCode()).isEqualTo("STO");

        TaskStep s1 = plan.getAllSteps().get(0);
        TaskStep s2 = plan.getAllSteps().get(1);
        assertThat(s1.getVehicleClass()).isEqualTo("LATENT");
        assertThat(s2.getVehicleClass()).isEqualTo("CARRY");
        // 链条承载态：带货
        assertThat(s1.getExpectFromState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(s1.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(s2.getExpectFromState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(s2.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(s2.getStepNo()).isEqualTo(2);
    }

    @Test
    @DisplayName("回归：普通链路空架不得落 STORAGE（只有 LIFO 链显式放行）")
    void emptyRackCannotEnterStorageByDefault() {
        stub(pos("BUF", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK),
                pos("STO", ZoneType.STORAGE, PositionState.FREE));

        TaskPlan plan = builder.build("T2B",
                Arrays.asList(SegmentSpec.move("LATENT", "BUF", "STO")), null, null);

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary())
                .contains("目标位区域校验失败")
                .contains("有空架无货");
    }

    @Test
    @DisplayName("非车辆步骤：SIGNAL_WAIT 不占车、不产位移、stepConfig 透传")
    void signalWaitSegment() {
        stub(pos("A", ZoneType.DOCK, PositionState.HAS_RACK_GOODS),
                pos("B", ZoneType.STORAGE, PositionState.FREE));

        List<SegmentSpec> segments = new ArrayList<>();
        segments.add(SegmentSpec.move("CARRY", "A", "B"));
        segments.add(SegmentSpec.signalWait("{\"device\":\"PLC-1\",\"tag\":\"t1\",\"expect\":\"1\"}"));

        TaskPlan plan = builder.build("T3", segments, null, null);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(2);
        TaskStep wait = plan.getAllSteps().get(1);
        assertThat(wait.getKind()).isEqualTo(StepKind.SIGNAL_WAIT);
        assertThat(wait.getVehicleClass()).isNull();
        assertThat(wait.getRequestData()).isNull();
        assertThat(wait.getFromPosition()).isEqualTo("B");
        assertThat(wait.getToPosition()).isEqualTo("B");
        assertThat(wait.getStepConfig()).contains("PLC-1");
        // 非车辆步骤不改变承载语义
        assertThat(wait.getAfterToState()).isNull();
    }

    @Test
    @DisplayName("段间不连续：第二段起点与上一段终点不一致 → 失败且不预锁")
    void discontinuousSegments() {
        stub(pos("A", ZoneType.DOCK, PositionState.HAS_RACK_GOODS),
                pos("B", ZoneType.STORAGE, PositionState.FREE),
                pos("C", ZoneType.STORAGE, PositionState.FREE),
                pos("D", ZoneType.STORAGE, PositionState.FREE));

        List<SegmentSpec> segments = new ArrayList<>();
        segments.add(SegmentSpec.move(null, "A", "B"));
        segments.add(SegmentSpec.move(null, "C", "D"));

        TaskPlan plan = builder.build("T4", segments, null, null);

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("段间不连续");
        verify(positionService, never()).lockPosition(anyString(), any(), anyString());
    }

    @Test
    @DisplayName("位置点重复：A→B→A 被拒绝")
    void duplicatePointRejected() {
        stub(pos("A", ZoneType.DOCK, PositionState.HAS_RACK_GOODS),
                pos("B", ZoneType.STORAGE, PositionState.FREE));

        List<SegmentSpec> segments = new ArrayList<>();
        segments.add(SegmentSpec.move(null, "A", "B"));
        segments.add(SegmentSpec.move(null, "B", "A"));

        TaskPlan plan = builder.build("T5", segments, null, null);

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("位置点重复");
    }

    @Test
    @DisplayName("起点状态不可搬运：FREE → 拒绝")
    void emptyStartRejected() {
        stub(pos("A", ZoneType.DOCK, PositionState.FREE),
                pos("B", ZoneType.STORAGE, PositionState.FREE));

        TaskPlan plan = builder.build("T6",
                Arrays.asList(SegmentSpec.move(null, "A", "B")), null, null);

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("起点状态不可搬运");
    }

    @Test
    @DisplayName("首段为非车辆步骤 → 拒绝")
    void signalWaitAsFirstSegmentRejected() {
        List<SegmentSpec> segments = new ArrayList<>();
        segments.add(SegmentSpec.signalWait("{}"));
        segments.add(SegmentSpec.move(null, "A", "B"));

        TaskPlan plan = builder.build("T7", segments, null, null);

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("第 1 段必须为车辆搬运步骤");
    }

    @Test
    @DisplayName("预锁失败：回滚全部预锁并返回 null")
    void lockFailureRollsBack() {
        stub(pos("A", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS),
                pos("B", ZoneType.DOCK, PositionState.FREE));
        when(positionService.lockPosition(eq("A"), any(), anyString())).thenReturn(false);

        TaskPlan plan = builder.build("T8",
                Arrays.asList(SegmentSpec.move(null, "A", "B")), null, null);

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("点位预锁失败");
        verify(positionService).rollbackPositionsByTaskNo("T8");
    }

    @Test
    @DisplayName("目标位业务锁占用 → 拒绝编排")
    void businessLockedTargetRejected() {
        Position from = pos("A", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS);
        Position to = mock(Position.class);
        when(to.getPositionCode()).thenReturn("B");
        when(to.getState()).thenReturn(PositionState.FREE);
        when(to.getZoneType()).thenReturn(ZoneType.STORAGE);
        when(to.getZoneCode()).thenReturn("STORAGE");
        when(to.hasBusinessLock()).thenReturn(true);
        when(to.businessLockSummary()).thenReturn("质检扣留");
        // 目标位只关心业务锁；放行区域状态校验，才能走到业务锁门禁
        when(to.isStateAllowed(any())).thenReturn(true);
        stub(from);
        when(positionService.getPosition("B")).thenReturn(to);

        TaskPlan plan = builder.build("T9",
                Arrays.asList(SegmentSpec.move(null, "A", "B")), null, null);

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("业务锁");
        assertThat(failureContext.getLastFailureSummary()).contains("质检扣留");
    }

    @Test
    @DisplayName("段级指定车：robotId 透传到步骤 assignedAgvId")
    void robotIdPropagated() {
        stub(pos("A", ZoneType.DOCK, PositionState.HAS_RACK_GOODS),
                pos("B", ZoneType.STORAGE, PositionState.FREE));
        com.warehouse.wcs.config.AgvFleetConfig fleetConfig =
                mock(com.warehouse.wcs.config.AgvFleetConfig.class);
        when(fleetConfig.classOfAgv("AGV-01")).thenReturn("CARRY");
        builder.setAgvClassResolver(fleetConfig);

        SegmentSpec seg = SegmentSpec.move(null, "A", "B").robot("AGV-01");

        TaskPlan plan = builder.build("T10", Arrays.asList(seg), null, null);

        assertThat(plan).isNotNull();
        TaskStep step = plan.getAllSteps().get(0);
        assertThat(step.getVehicleClass()).isEqualTo("CARRY");
        assertThat(step.getAssignedAgvId()).isEqualTo("AGV-01");
        assertThat(step.getRequestData()).contains("AGV-01");
    }

    @Test
    @DisplayName("指定车未配置在车队中 → 拒绝编排")
    void unknownRobotRejected() {
        stub(pos("A", ZoneType.DOCK, PositionState.HAS_RACK_GOODS),
                pos("B", ZoneType.STORAGE, PositionState.FREE));
        com.warehouse.wcs.config.AgvFleetConfig fleetConfig =
                mock(com.warehouse.wcs.config.AgvFleetConfig.class);
        when(fleetConfig.classOfAgv("AGV-XX")).thenReturn(null);
        builder.setAgvClassResolver(fleetConfig);

        TaskPlan plan = builder.build("T12",
                Arrays.asList(SegmentSpec.move(null, "A", "B").robot("AGV-XX")), null, null);

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("不存在于车队配置");
    }

    @Test
    @DisplayName("空段列表 → 拒绝")
    void emptySegmentsRejected() {
        TaskPlan plan = builder.build("T11", new ArrayList<>(), null, null);

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("至少需要 1 个段模板");
    }
}
