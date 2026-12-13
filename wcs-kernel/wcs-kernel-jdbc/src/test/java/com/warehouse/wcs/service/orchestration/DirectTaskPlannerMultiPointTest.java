package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.service.position.PositionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P3-2：多点任务逐段车型重载 —— 只做参数装配与校验，链条语义复用多段引擎。
 */
class DirectTaskPlannerMultiPointTest {

    private OrchestrationFailureContext failureContext;
    private MultiSegmentPlanBuilder engine;
    private DirectTaskPlanner planner;

    @BeforeEach
    void setUp() {
        failureContext = new OrchestrationFailureContext();
        engine = mock(MultiSegmentPlanBuilder.class);
        planner = new DirectTaskPlanner(mock(PositionService.class), failureContext, engine);
    }

    @Test
    @DisplayName("逐段车型：按段装配 SegmentSpec 后交给多段引擎")
    void perSegmentVehicleClasses() {
        TaskPlan fakePlan = new TaskPlan("T1");
        when(engine.build(anyString(), anyString(), anyList(), any(), any())).thenReturn(fakePlan);

        TaskPlan plan = planner.buildMultiPointPlan("T1",
                Arrays.asList("A", "B", "C"), Arrays.asList("LATENT", "CARRY"), null);

        assertThat(plan).isSameAs(fakePlan);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<SegmentSpec>> captor = ArgumentCaptor.forClass(List.class);
        verify(engine).build(eq("T1"), eq("多点搬运"), captor.capture(), eq("CARRY"), isNull());
        List<SegmentSpec> segments = captor.getValue();
        assertThat(segments).hasSize(2);
        assertThat(segments.get(0).getFromPosition()).isEqualTo("A");
        assertThat(segments.get(0).getToPosition()).isEqualTo("B");
        assertThat(segments.get(0).getVehicleClass()).isEqualTo("LATENT");
        assertThat(segments.get(1).getFromPosition()).isEqualTo("B");
        assertThat(segments.get(1).getToPosition()).isEqualTo("C");
        assertThat(segments.get(1).getVehicleClass()).isEqualTo("CARRY");
    }

    @Test
    @DisplayName("单一车型列表：所有段统一使用该品类（等价旧签名）")
    void singleClassAppliesToAllSegments() {
        when(engine.build(anyString(), anyString(), anyList(), any(), any())).thenReturn(new TaskPlan("T2"));

        planner.buildMultiPointPlan("T2", Arrays.asList("A", "B", "C"),
                Arrays.asList("latent"), "AGV-01");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<SegmentSpec>> captor = ArgumentCaptor.forClass(List.class);
        verify(engine).build(eq("T2"), eq("多点搬运"), captor.capture(), eq("CARRY"), eq("AGV-01"));
        assertThat(captor.getValue()).allSatisfy(s -> assertThat(s.getVehicleClass()).isEqualTo("latent"));
    }

    @Test
    @DisplayName("逐段车型数量非法 → 直接拒绝，不调用引擎")
    void illegalClassCountRejected() {
        TaskPlan plan = planner.buildMultiPointPlan("T3", Arrays.asList("A", "B", "C"),
                Arrays.asList("LATENT", "CARRY", "LATENT"), null);

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("逐段车型数量非法");
        verify(engine, never()).build(anyString(), anyString(), anyList(), any(), any());
    }

    @Test
    @DisplayName("点位不足 2 个 → 直接拒绝")
    void tooFewWaypointsRejected() {
        List<String> noClasses = null;   // 显式类型，避免与 String 重载二义
        TaskPlan plan = planner.buildMultiPointPlan("T4", Arrays.asList("A"), noClasses, null);

        assertThat(plan).isNull();
        assertThat(failureContext.getLastFailureSummary()).contains("至少需要 2 个位置点");
        verify(engine, never()).build(anyString(), anyString(), anyList(), any(), any());
    }
}
