package com.warehouse.wcs.service.exception;

import com.warehouse.wcs.entity.TaskExceptionEntity;
import com.warehouse.wcs.model.ExceptionType;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** {@link ForceCompleteResolveHandler} 单测：非车辆步骤人工放行的 support 矩阵与执行链。 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ForceCompleteResolveHandlerTest {

    @Mock
    private TaskPlanStore taskPlanStore;
    @Mock
    private ObjectProvider<StepExecutor> stepExecutorProvider;
    @Mock
    private StepExecutor stepExecutor;

    private ForceCompleteResolveHandler handler;

    @BeforeEach
    void setUp() {
        when(stepExecutorProvider.getObject()).thenReturn(stepExecutor);
        handler = new ForceCompleteResolveHandler(taskPlanStore, stepExecutorProvider);
    }

    @Test
    @DisplayName("action / actionDesc")
    void meta() {
        assertThat(handler.action()).isEqualTo("force_complete");
        assertThat(handler.actionDesc()).contains("人工放行");
    }

    @Test
    @DisplayName("三个新 StepKind + 两个信号步骤都支持人工放行")
    void supportsNonVehicleKinds() {
        for (ExceptionType type : ExceptionType.values()) {
            for (StepKind kind : new StepKind[]{StepKind.CONVEYOR_MOVE, StepKind.DEVICE_MOVE,
                    StepKind.RUNTIME_GUARD, StepKind.SIGNAL_WAIT, StepKind.SIGNAL_WRITE}) {
                assertThat(handler.support(type, kind.name()))
                        .as("type=%s kind=%s", type, kind).isTrue();
            }
        }
    }

    @Test
    @DisplayName("车辆搬运不支持本动作（走 localize / restore），null kind 不支持")
    void rejectsVehicleAndNullKind() {
        assertThat(handler.support(ExceptionType.STEP_FAIL, StepKind.VEHICLE_MOVE.name())).isFalse();
        assertThat(handler.support(ExceptionType.TIMEOUT, null)).isFalse();
        assertThat(handler.support(ExceptionType.TIMEOUT, "")).isFalse();
    }

    @Test
    @DisplayName("resolve：按 stepId 定位步骤并调用 forceCompleteKindStep")
    void resolveCallsForceComplete() {
        TaskStep step = new TaskStep("STEP_1", "T-1", 1, StepKind.CONVEYOR_MOVE, null, "{}",
                null, null, null, null, null, null, null, null, null, null);
        step.setStatus(com.warehouse.wcs.model.StepStatus.FAILED);
        TaskExceptionEntity ex = new TaskExceptionEntity();
        ex.setStepId("STEP_1");
        ex.setTaskNo("T-1");
        ex.setStepNo(1);
        when(taskPlanStore.findStepByStepId("STEP_1")).thenReturn(step);
        when(stepExecutor.forceCompleteKindStep(step)).thenReturn(true);

        handler.resolve(ex, null);
        verify(stepExecutor).forceCompleteKindStep(step);
    }

    @Test
    @DisplayName("resolve：外壳拒绝放行（状态不符）→ 抛异常让异常单保持 OPEN")
    void resolveRejected() {
        TaskStep step = new TaskStep("STEP_1", "T-1", 1, StepKind.DEVICE_MOVE, null, "{}",
                null, null, null, null, null, null, null, null, null, null);
        step.setStatus(com.warehouse.wcs.model.StepStatus.PENDING);
        TaskExceptionEntity ex = new TaskExceptionEntity();
        ex.setStepId("STEP_1");
        when(taskPlanStore.findStepByStepId("STEP_1")).thenReturn(step);
        when(stepExecutor.forceCompleteKindStep(any())).thenReturn(false);

        assertThatThrownBy(() -> handler.resolve(ex, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("不接受人工放行");
    }
}
