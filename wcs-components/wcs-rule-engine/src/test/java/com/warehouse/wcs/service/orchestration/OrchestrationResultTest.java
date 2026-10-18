package com.warehouse.wcs.service.orchestration;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link OrchestrationResult} 工厂与状态方法单测。
 */
class OrchestrationResultTest {

    @Test
    void success_carriesPlanAndMarksSucceeded() {
        TaskPlan plan = new TaskPlan("T1");
        plan.setTaskType("入库");
        plan.setFromCode("F1");
        plan.setToCode("T1");
        OrchestrationResult r = OrchestrationResult.success(plan);
        assertThat(r.isSuccess()).isTrue();
        assertThat(r.getPlan()).isSameAs(plan);
        assertThat(r.getFailureReasons()).isEmpty();
    }

    @Test
    void failure_recordsReasonsAndMarksFailed() {
        OrchestrationResult r = OrchestrationResult.failure(Arrays.asList(
                "DirectCarry: 来源为空", "OutboundWithReplenish: 无空闲出库口"));
        assertThat(r.isSuccess()).isFalse();
        assertThat(r.getPlan()).isNull();
        assertThat(r.getFailureReasons()).hasSize(2);
        assertThat(r.getFailureSummary()).contains("DirectCarry").contains("OutboundWithReplenish");
    }
}
