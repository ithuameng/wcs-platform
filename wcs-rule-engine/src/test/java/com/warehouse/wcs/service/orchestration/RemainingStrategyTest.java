package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.AisleDockConfig;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.config.spi.AisleDockProvider;
import com.warehouse.wcs.service.position.PositionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.Collections;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * 覆盖编排策略中 {@link OrchestrationStrategyTest} 尚未直接覆盖的策略：
 * <ul>
 *   <li>InboundWithClearStrategy —— 入库含腾位（3步）</li>
 *   <li>OutboundWithReplenishStrategy —— 出库含补空架（3步）</li>
 *   <li>CrossAreaReplenishStrategy —— 跨区补空架（1步）</li>
 *   <li>LatentOnlyInboundStrategy / LatentOnlyOutboundStrategy —— 纯潜伏单向（各1步）</li>
 *   <li>DirectCarryNoRackStrategy —— 无空架直搬（1步，入库/出库方向）</li>
 * </ul>
 */
class RemainingStrategyTest {

    @Mock
    private PositionService ps;
    @Mock
    private AisleDockProvider aisleDockConfigService;

    private static final String AISLE = "A";

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        // StepBuilder.validateZone 会读取位置区域做合法性校验。统一返回 INBOUND_BUFFER，使各策略用到的
        // FREE/HAS_RACK/HAS_RACK_GOODS 均合法（入缓存区允许这三种状态）。
        when(ps.getPosition(anyString())).thenReturn(new Position("X", ZoneType.INBOUND_BUFFER, PositionState.FREE, AISLE, 1, 1, 1));
    }

    private Position pos(String code, ZoneType zone, PositionState state) {
        return new Position(code, zone, state, AISLE, 1, 1, 1);
    }

    private AisleDockConfig inboundConfig(Set<String> codes) {
        return AisleDockConfig.builder().aisleCode(AISLE).inboundEnabled(true).inboundDockCodes(codes).build();
    }

    private AisleDockConfig outboundConfig(Set<String> codes) {
        return AisleDockConfig.builder().aisleCode(AISLE).outboundEnabled(true).outboundDockCodes(codes).build();
    }

    private AisleDockConfig noDockConfig() {
        return AisleDockConfig.builder().aisleCode(AISLE).build();
    }

    // ==================== 入库含腾位（3步） ====================

    @Test
    void inboundWithClear_withoutDesignatedDock_buildsThreeSteps() {
        when(aisleDockConfigService.getByAisle(AISLE)).thenReturn(noDockConfig());
        when(ps.findAndLockByAisleAndRow(eq(ZoneType.DOCK), eq(PositionState.HAS_RACK), anyString(), eq(AISLE), eq(1)))
                .thenReturn(pos("D1", ZoneType.DOCK, PositionState.HAS_RACK));
        when(ps.findAndLockByCodeAscending(eq(ZoneType.INBOUND_BUFFER), eq(PositionState.FREE), anyString(), any()))
                .thenReturn(pos("IB1", ZoneType.INBOUND_BUFFER, PositionState.FREE));

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-IN-C",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, AISLE, 1);

        TaskPlan plan = new InboundWithClearStrategy(aisleDockConfigService).build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(3);
        // Step1 潜伏: DOCK → BUFFER
        assertThat(plan.getAllSteps().get(0).getStepType()).isEqualTo(StepType.LATENT);
        assertThat(plan.getAllSteps().get(0).getFromPosition()).isEqualTo("D1");
        assertThat(plan.getAllSteps().get(0).getToPosition()).isEqualTo("IB1");
        // Step3 搬运: DOCK → STORE
        TaskStep s3 = plan.getAllSteps().get(2);
        assertThat(s3.getStepType()).isEqualTo(StepType.CARRY);
        assertThat(s3.getFromPosition()).isEqualTo("D1");
        assertThat(s3.getToPosition()).isEqualTo("ST1");
    }

    @Test
    void inboundWithClear_withDesignatedDock_usesDesignatedSearch() {
        when(aisleDockConfigService.getByAisle(AISLE)).thenReturn(inboundConfig(Collections.singleton("D1")));
        when(ps.findAndLockInDesignatedCodes(eq(ZoneType.DOCK), eq(PositionState.HAS_RACK), anyString(), eq(Collections.singleton("D1"))))
                .thenReturn(pos("D1", ZoneType.DOCK, PositionState.HAS_RACK));
        when(ps.findAndLockByCodeAscending(eq(ZoneType.INBOUND_BUFFER), eq(PositionState.FREE), anyString(), any()))
                .thenReturn(pos("IB1", ZoneType.INBOUND_BUFFER, PositionState.FREE));

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-IN-C",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, AISLE, 1);

        TaskPlan plan = new InboundWithClearStrategy(aisleDockConfigService).build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(3);
    }

    @Test
    void inboundWithClear_noDock_returnsNull() {
        // 指定接驳位路径找不到 HAS_RACK 空架：直接返回 null（仅打 error 日志，不登记失败原因）
        when(aisleDockConfigService.getByAisle(AISLE)).thenReturn(inboundConfig(Collections.singleton("D1")));
        when(ps.findAndLockInDesignatedCodes(any(), any(), anyString(), any())).thenReturn(null);
        when(ps.findAndLockByAisleAndRow(any(), any(), anyString(), any(), any())).thenReturn(null);

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-IN-C",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, AISLE, 1);

        TaskPlan plan = new InboundWithClearStrategy(aisleDockConfigService).build(ctx);

        assertThat(plan).isNull();
        assertThat(ctx.hasFailureReasons()).isFalse();
    }

    @Test
    void inboundWithClear_noFreeBuffer_returnsNullWithReason() {
        // 已找到接驳位，但所有入缓存区均无 FREE 位：解锁接驳位并登记失败原因
        when(aisleDockConfigService.getByAisle(AISLE)).thenReturn(noDockConfig());
        when(ps.findAndLockByAisleAndRow(eq(ZoneType.DOCK), eq(PositionState.HAS_RACK), anyString(), eq(AISLE), eq(1)))
                .thenReturn(pos("D1", ZoneType.DOCK, PositionState.HAS_RACK));
        when(ps.findAndLockByCodeAscending(eq(ZoneType.INBOUND_BUFFER), eq(PositionState.FREE), anyString(), any()))
                .thenReturn(null);
        when(ps.findAndLockInNearestAisle(any(), any(), anyString(), anyString(), any())).thenReturn(null);

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-IN-C2",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, AISLE, 1);

        TaskPlan plan = new InboundWithClearStrategy(aisleDockConfigService).build(ctx);

        assertThat(plan).isNull();
        assertThat(ctx.hasFailureReasons()).isTrue();
        assertThat(ctx.getFailureReasons().get(0)).contains("入库缓存区");
    }

    // ==================== 出库含补空架（3步） ====================

    @Test
    void outboundWithReplenish_buildsThreeSteps() {
        when(aisleDockConfigService.getByAisle(AISLE)).thenReturn(noDockConfig());
        when(ps.findAndLockByAisleAndRow(eq(ZoneType.DOCK), eq(PositionState.FREE), anyString(), eq(AISLE), eq(1)))
                .thenReturn(pos("D1", ZoneType.DOCK, PositionState.FREE));
        when(ps.findAndLockByCodeAscending(eq(ZoneType.OUTBOUND_BUFFER), eq(PositionState.HAS_RACK), anyString(), any()))
                .thenReturn(pos("OB1", ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK));

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-OUT-C",
                "ST1", PositionState.HAS_RACK_GOODS, "OB2", PositionState.FREE,
                ZoneType.STORAGE, AISLE, 1);

        TaskPlan plan = new OutboundWithReplenishStrategy(aisleDockConfigService).build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(3);
        // Step1 潜伏: 空架来源 → DOCK
        assertThat(plan.getAllSteps().get(0).getStepType()).isEqualTo(StepType.LATENT);
        assertThat(plan.getAllSteps().get(0).getFromPosition()).isEqualTo("OB1");
        assertThat(plan.getAllSteps().get(0).getToPosition()).isEqualTo("D1");
        // Step2 搬运: STORE → DOCK
        assertThat(plan.getAllSteps().get(1).getStepType()).isEqualTo(StepType.CARRY);
        assertThat(plan.getAllSteps().get(1).getFromPosition()).isEqualTo("ST1");
        // Step3 潜伏: DOCK → 出库缓存区
        assertThat(plan.getAllSteps().get(2).getStepType()).isEqualTo(StepType.LATENT);
        assertThat(plan.getAllSteps().get(2).getToPosition()).isEqualTo("OB2");
    }

    @Test
    void outboundWithReplenish_noFreeDock_returnsNullWithReason() {
        when(aisleDockConfigService.getByAisle(AISLE)).thenReturn(noDockConfig());
        when(ps.findAndLockByAisleAndRow(any(), any(), anyString(), any(), any())).thenReturn(null);

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-OUT-C",
                "ST1", PositionState.HAS_RACK_GOODS, "OB2", PositionState.FREE,
                ZoneType.STORAGE, AISLE, 1);

        TaskPlan plan = new OutboundWithReplenishStrategy(aisleDockConfigService).build(ctx);

        assertThat(plan).isNull();
        assertThat(ctx.hasFailureReasons()).isTrue();
    }

    // ==================== 跨区补空架（1步） ====================

    @Test
    void crossAreaReplenish_buildsSingleLatentStep() {
        OrchestrationContext ctx = new OrchestrationContext(ps, "T-CR",
                "D1", PositionState.HAS_RACK, "IB1", PositionState.FREE,
                ZoneType.DOCK, AISLE, 1);

        TaskPlan plan = new CrossAreaReplenishStrategy().build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(1);
        TaskStep s = plan.getAllSteps().get(0);
        assertThat(s.getStepType()).isEqualTo(StepType.LATENT);
        assertThat(s.getFromPosition()).isEqualTo("D1");
        assertThat(s.getToPosition()).isEqualTo("IB1");
        assertThat(s.getAfterFromState()).isEqualTo(PositionState.FREE);
        assertThat(s.getAfterToState()).isEqualTo(PositionState.HAS_RACK);
        assertThat(plan.getTaskType()).isEqualTo("跨区补空架");
    }

    // ==================== 纯潜伏入库 / 出库（各1步） ====================

    @Test
    void latentOnlyInbound_buildsSingleStep() {
        OrchestrationContext ctx = new OrchestrationContext(ps, "T-LI",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, AISLE, 1);

        TaskPlan plan = new LatentOnlyInboundStrategy().build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(1);
        TaskStep s = plan.getAllSteps().get(0);
        assertThat(s.getStepType()).isEqualTo(StepType.LATENT);
        assertThat(s.getAfterFromState()).isEqualTo(PositionState.FREE);
        assertThat(s.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(plan.getTaskType()).isEqualTo("入库(纯潜伏)");
    }

    @Test
    void latentOnlyOutbound_buildsSingleStep() {
        OrchestrationContext ctx = new OrchestrationContext(ps, "T-LO",
                "ST1", PositionState.HAS_RACK_GOODS, "OB1", PositionState.FREE,
                ZoneType.STORAGE, AISLE, 1);

        TaskPlan plan = new LatentOnlyOutboundStrategy().build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(1);
        assertThat(plan.getAllSteps().get(0).getStepType()).isEqualTo(StepType.LATENT);
        assertThat(plan.getTaskType()).isEqualTo("出库(纯潜伏)");
    }

    // ==================== 无空架直搬（1步，入库/出库方向） ====================

    @Test
    void directCarryNoRack_inboundDirection_buildsSingleCarryStep() {
        OrchestrationContext ctx = new OrchestrationContext(ps, "T-DI",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, ZoneType.INBOUND_BUFFER.getCode(),
                "INBOUND", "入库", AISLE, 1);

        TaskPlan plan = new DirectCarryNoRackStrategy().build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(1);
        TaskStep s = plan.getAllSteps().get(0);
        assertThat(s.getStepType()).isEqualTo(StepType.CARRY);
        assertThat(s.getAfterFromState()).isEqualTo(PositionState.FREE);
        assertThat(s.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(plan.getTaskType()).isEqualTo("入库(直接搬运)");
    }

    @Test
    void directCarryNoRack_outboundDirection_buildsSingleCarryStep() {
        OrchestrationContext ctx = new OrchestrationContext(ps, "T-DO",
                "ST1", PositionState.HAS_RACK_GOODS, "OB1", PositionState.HAS_RACK,
                ZoneType.STORAGE, ZoneType.STORAGE.getCode(),
                "OUTBOUND", "出库", AISLE, 1);

        TaskPlan plan = new DirectCarryNoRackStrategy().build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(1);
        assertThat(plan.getAllSteps().get(0).getStepType()).isEqualTo(StepType.CARRY);
        assertThat(plan.getTaskType()).isEqualTo("出库(直接搬运)");
    }
}
