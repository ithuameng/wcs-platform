package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.config.AisleDockConfigService;
import com.warehouse.wcs.service.position.PositionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.Collections;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 步骤计划组装（策略层）单元测试 —— 覆盖系统最核心的业务规则：
 * 不同场景（入库/出库/移库/直运）如何被组装成正确的步骤序列（StepType、from/to、期望状态）。
 *
 * 直接对具体策略类的 build(OrchestrationContext) 做隔离测试，
 * mock 掉 PositionService（找/锁接驳位、区域校验）与 AisleDockConfigService（指定接驳位配置）。
 */
class OrchestrationStrategyTest {

    @Mock
    private PositionService ps;
    @Mock
    private AisleDockConfigService aisleDockConfigService;

    private static final String AISLE = "A";

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    // ---------- 辅助：构造内存 Position 对象（真实对象，便于区域校验） ----------
    private Position pos(String code, ZoneType zone, PositionState state) {
        return new Position(code, zone, state, AISLE, 1, 1, 1);
    }

    private AisleDockConfig inboundConfig(Set<String> codes) {
        return AisleDockConfig.builder()
                .aisleCode(AISLE)
                .inboundEnabled(true)
                .inboundDockCodes(codes)
                .build();
    }

    private AisleDockConfig outboundConfig(Set<String> codes) {
        return AisleDockConfig.builder()
                .aisleCode(AISLE)
                .outboundEnabled(true)
                .outboundDockCodes(codes)
                .build();
    }

    private AisleDockConfig noDockConfig() {
        return AisleDockConfig.builder().aisleCode(AISLE).build();
    }

    // ==================== 移库策略（单步 CARRY） ====================

    @Test
    void move_normal_buildsSingleCarryStep() {
        when(ps.getPosition("S1")).thenReturn(pos("S1", ZoneType.STORAGE, PositionState.HAS_RACK_GOODS));
        when(ps.getPosition("S2")).thenReturn(pos("S2", ZoneType.STORAGE, PositionState.FREE));
        when(ps.getAisleCode("S1")).thenReturn(AISLE);

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-MOVE",
                "S1", PositionState.HAS_RACK_GOODS, "S2", PositionState.FREE,
                ZoneType.STORAGE, AISLE, 1);

        TaskPlan plan = new NormalMoveStrategy().build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(1);
        TaskStep step = plan.getAllSteps().get(0);
        assertThat(step.getStepType()).isEqualTo(StepType.CARRY);
        assertThat(step.getFromPosition()).isEqualTo("S1");
        assertThat(step.getToPosition()).isEqualTo("S2");
        assertThat(step.getAfterFromState()).isEqualTo(PositionState.FREE);
        assertThat(step.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
    }

    @Test
    void move_sourceNotStorage_returnsNullWithReason() {
        OrchestrationContext ctx = new OrchestrationContext(ps, "T-MOVE",
                "B1", PositionState.HAS_RACK_GOODS, "S2", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, AISLE, 1);

        TaskPlan plan = new NormalMoveStrategy().build(ctx);

        assertThat(plan).isNull();
        assertThat(ctx.hasFailureReasons()).isTrue();
    }

    // ==================== 入库策略（2步 LATENT→CARRY） ====================

    @Test
    void inbound_withDesignatedDock_buildsTwoSteps() {
        when(ps.getPosition("B1")).thenReturn(pos("B1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS));
        when(ps.getPosition("ST1")).thenReturn(pos("ST1", ZoneType.STORAGE, PositionState.FREE));
        when(ps.getPosition("D1")).thenReturn(pos("D1", ZoneType.DOCK, PositionState.FREE));
        when(aisleDockConfigService.getByAisle(AISLE)).thenReturn(inboundConfig(Collections.singleton("D1")));
        when(ps.findAndLockInDesignatedCodes(eq(ZoneType.DOCK), eq(PositionState.FREE), anyString(), eq(Collections.singleton("D1"))))
                .thenReturn(pos("D1", ZoneType.DOCK, PositionState.FREE));

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-IN",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, AISLE, 1);

        TaskPlan plan = new NormalInboundStrategy(aisleDockConfigService).build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(2);
        // Step1 潜伏AGV: BUFFER → DOCK
        TaskStep s1 = plan.getAllSteps().get(0);
        assertThat(s1.getStepType()).isEqualTo(StepType.LATENT);
        assertThat(s1.getFromPosition()).isEqualTo("B1");
        assertThat(s1.getToPosition()).isEqualTo("D1");
        assertThat(s1.getAfterFromState()).isEqualTo(PositionState.FREE);
        assertThat(s1.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        // Step2 搬运AGV: DOCK → STORE
        TaskStep s2 = plan.getAllSteps().get(1);
        assertThat(s2.getStepType()).isEqualTo(StepType.CARRY);
        assertThat(s2.getFromPosition()).isEqualTo("D1");
        assertThat(s2.getToPosition()).isEqualTo("ST1");
        assertThat(s2.getAfterFromState()).isEqualTo(PositionState.HAS_RACK);
        assertThat(s2.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
    }

    @Test
    void inbound_withoutDesignatedDock_usesAisleRowSearch() {
        when(ps.getPosition("B1")).thenReturn(pos("B1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS));
        when(ps.getPosition("ST1")).thenReturn(pos("ST1", ZoneType.STORAGE, PositionState.FREE));
        when(ps.getPosition("D1")).thenReturn(pos("D1", ZoneType.DOCK, PositionState.FREE));
        when(aisleDockConfigService.getByAisle(AISLE)).thenReturn(noDockConfig()); // 未配置指定接驳位
        when(ps.findAndLockByAisleAndRow(eq(ZoneType.DOCK), eq(PositionState.FREE), anyString(), eq(AISLE), eq(1)))
                .thenReturn(pos("D1", ZoneType.DOCK, PositionState.FREE));

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-IN",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, AISLE, 1);

        TaskPlan plan = new NormalInboundStrategy(aisleDockConfigService).build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(2);
        verify(ps).findAndLockByAisleAndRow(eq(ZoneType.DOCK), eq(PositionState.FREE), anyString(), eq(AISLE), eq(1));
    }

    @Test
    void inbound_noFreeDock_returnsNullWithReason() {
        when(ps.getPosition("B1")).thenReturn(pos("B1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS));
        when(ps.getPosition("ST1")).thenReturn(pos("ST1", ZoneType.STORAGE, PositionState.FREE));
        when(aisleDockConfigService.getByAisle(AISLE)).thenReturn(inboundConfig(Collections.singleton("D1")));
        when(ps.findAndLockInDesignatedCodes(any(), any(), anyString(), any())).thenReturn(null);

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-IN",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, AISLE, 1);

        TaskPlan plan = new NormalInboundStrategy(aisleDockConfigService).build(ctx);

        assertThat(plan).isNull();
        assertThat(ctx.hasFailureReasons()).isTrue();
    }

    // ==================== 出库策略（2步 CARRY→LATENT） ====================

    @Test
    void outbound_buildsTwoSteps() {
        when(ps.getPosition("ST1")).thenReturn(pos("ST1", ZoneType.STORAGE, PositionState.HAS_RACK_GOODS));
        when(ps.getPosition("OB1")).thenReturn(pos("OB1", ZoneType.OUTBOUND_BUFFER, PositionState.FREE));
        when(ps.getPosition("D1")).thenReturn(pos("D1", ZoneType.DOCK, PositionState.HAS_RACK));
        when(aisleDockConfigService.getByAisle(AISLE)).thenReturn(outboundConfig(Collections.singleton("D1")));
        when(ps.findAndLockInDesignatedCodes(eq(ZoneType.DOCK), eq(PositionState.HAS_RACK), anyString(), eq(Collections.singleton("D1"))))
                .thenReturn(pos("D1", ZoneType.DOCK, PositionState.HAS_RACK));

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-OUT",
                "ST1", null, "OB1", PositionState.FREE,
                ZoneType.STORAGE, AISLE, 1);

        TaskPlan plan = new NormalOutboundStrategy(aisleDockConfigService).build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(2);
        TaskStep s1 = plan.getAllSteps().get(0);
        assertThat(s1.getStepType()).isEqualTo(StepType.CARRY);
        assertThat(s1.getFromPosition()).isEqualTo("ST1");
        assertThat(s1.getToPosition()).isEqualTo("D1");
        assertThat(s1.getAfterFromState()).isEqualTo(PositionState.FREE);
        assertThat(s1.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        TaskStep s2 = plan.getAllSteps().get(1);
        assertThat(s2.getStepType()).isEqualTo(StepType.LATENT);
        assertThat(s2.getFromPosition()).isEqualTo("D1");
        assertThat(s2.getToPosition()).isEqualTo("OB1");
        // 接驳位被取走货后变空架(FREE)，出库缓存区收到货后变 HAS_RACK_GOODS
        assertThat(s2.getAfterFromState()).isEqualTo(PositionState.FREE);
        assertThat(s2.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
    }

    @Test
    void outbound_noEmptyRackDock_returnsNullWithReason() {
        when(ps.getPosition("ST1")).thenReturn(pos("ST1", ZoneType.STORAGE, PositionState.HAS_RACK_GOODS));
        when(ps.getPosition("OB1")).thenReturn(pos("OB1", ZoneType.OUTBOUND_BUFFER, PositionState.FREE));
        when(aisleDockConfigService.getByAisle(AISLE)).thenReturn(outboundConfig(Collections.singleton("D1")));
        when(ps.findAndLockInDesignatedCodes(any(), any(), anyString(), any())).thenReturn(null);

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-OUT",
                "ST1", null, "OB1", PositionState.FREE,
                ZoneType.STORAGE, AISLE, 1);

        TaskPlan plan = new NormalOutboundStrategy(aisleDockConfigService).build(ctx);

        assertThat(plan).isNull();
        assertThat(ctx.hasFailureReasons()).isTrue();
    }

    // ==================== 直运策略（单步 CARRY 直达） ====================

    @Test
    void directCarry_inboundDirection_buildsSingleStep() {
        when(ps.getPosition("B1")).thenReturn(pos("B1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS));
        when(ps.getPosition("ST1")).thenReturn(pos("ST1", ZoneType.STORAGE, PositionState.FREE));

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-DI",
                "B1", PositionState.HAS_RACK_GOODS, "ST1", PositionState.FREE,
                ZoneType.INBOUND_BUFFER, ZoneType.INBOUND_BUFFER.getCode(),
                "INBOUND", "入库", AISLE, 1);

        TaskPlan plan = new DirectCarryStrategy().build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(1);
        TaskStep step = plan.getAllSteps().get(0);
        assertThat(step.getStepType()).isEqualTo(StepType.CARRY);
        assertThat(step.getAfterFromState()).isEqualTo(PositionState.HAS_RACK);
        assertThat(step.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
    }

    @Test
    void directCarry_outboundDirection_buildsSingleStep() {
        when(ps.getPosition("ST1")).thenReturn(pos("ST1", ZoneType.STORAGE, PositionState.HAS_RACK_GOODS));
        when(ps.getPosition("OB1")).thenReturn(pos("OB1", ZoneType.OUTBOUND_BUFFER, PositionState.FREE));

        OrchestrationContext ctx = new OrchestrationContext(ps, "T-DO",
                "ST1", PositionState.HAS_RACK_GOODS, "OB1", PositionState.HAS_RACK,
                ZoneType.STORAGE, ZoneType.STORAGE.getCode(),
                "OUTBOUND", "出库", AISLE, 1);

        TaskPlan plan = new DirectCarryStrategy().build(ctx);

        assertThat(plan).isNotNull();
        assertThat(plan.getTotalSteps()).isEqualTo(1);
        TaskStep step = plan.getAllSteps().get(0);
        assertThat(step.getStepType()).isEqualTo(StepType.CARRY);
        assertThat(step.getAfterFromState()).isEqualTo(PositionState.FREE);
        assertThat(step.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
    }
}
