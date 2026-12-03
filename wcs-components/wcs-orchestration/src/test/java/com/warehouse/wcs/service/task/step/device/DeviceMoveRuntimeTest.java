package com.warehouse.wcs.service.task.step.device;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.service.task.step.StepCompletionGateway;
import com.warehouse.wcs.service.task.step.StepContext;
import com.warehouse.wcs.spi.AgvDriver;
import com.warehouse.wcs.spi.RcsInstance;
import com.warehouse.wcs.spi.RcsRouter;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link DeviceMoveRuntime} 单测：驱动下发 + 待回调注册、必填校验、
 * 成功码判定、重启恢复不重放下发、取消 best-effort。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DeviceMoveRuntimeTest {

    private static final String CONFIG = "{\"device\":\"STACKER-01\",\"command\":\"MOVE\"}";
    private static final String REQUEST = "{\"batchNumber\":\"STEP_DEV_1\",\"type\":\"MOVE\"}";

    @Mock
    private AgvDriver agvDriver;
    @Mock
    private TaskPlanStore taskPlanStore;
    @Mock
    private ObjectProvider<RcsRouter> routerProvider;
    @Mock
    private RcsRouter router;
    @Mock
    private RcsInstance instance;
    @Mock
    private StepCompletionGateway gateway;

    private DeviceMoveRuntime runtime;

    @BeforeEach
    void setUp() {
        when(routerProvider.getIfAvailable()).thenReturn(router);
        when(router.byKey("STACKER-01")).thenReturn(instance);
        when(router.defaultInstance()).thenReturn(instance);
        when(agvDriver.isEnabled(any())).thenReturn(true);
        // 驱动出站组装原样返回（协议映射由驱动自行负责，runtime 不关心字段）
        when(agvDriver.buildDispatchRequest(any(), anyString(), nullable(String.class)))
                .thenAnswer(inv -> inv.getArgument(1));
        when(agvDriver.checkDispatchResponse(any(), anyString())).thenReturn(null);
        when(agvDriver.dispatchTask(any(), anyString())).thenReturn("{\"code\":0}");
        runtime = new DeviceMoveRuntime(agvDriver, taskPlanStore, routerProvider);
    }

    private TaskStep step() {
        return step(CONFIG, REQUEST);
    }

    private TaskStep step(String config, String requestData) {
        return new TaskStep("STEP_DEV_1", "T-DEV", 1, StepKind.DEVICE_MOVE, null, config,
                "B01", "RACK-01", null, null, null, null, requestData, null, null, null);
    }

    @Test
    @DisplayName("supportedKinds 仅 DEVICE_MOVE")
    void supportedKinds() {
        assertThat(runtime.supportedKinds()).containsExactly("DEVICE_MOVE");
    }

    @Test
    @DisplayName("启动：按 device 路由驱动 → 下发 → 持久化指令 → 注册待回调（batchNumber=stepId）")
    void startDispatchesAndRegistersCallback() {
        TaskStep step = step();
        runtime.start(new StepContext(step, gateway));

        verify(router).byKey("STACKER-01");
        verify(agvDriver).buildDispatchRequest(eq(instance), eq(REQUEST), isNull());
        verify(agvDriver).dispatchTask(eq(instance), eq(REQUEST));
        verify(taskPlanStore).onStepExecuting(step);
        assertThat(step.getAgvCommandId()).isEqualTo("STEP_DEV_1");
        assertThat(step.getAgvStatus()).isEqualTo(0);
        verify(gateway).registerPendingCallback("STEP_DEV_1", step);
        verify(gateway, never()).failStep(any(), anyString());
        verify(gateway, never()).complete(any());
    }

    @Test
    @DisplayName("未知设备实例回落默认实例下发")
    void unknownDeviceFallsBackToDefault() {
        when(router.byKey("STACKER-01")).thenReturn(null);
        TaskStep step = step();
        runtime.start(new StepContext(step, gateway));

        verify(router).defaultInstance();
        verify(agvDriver).dispatchTask(eq(instance), eq(REQUEST));
        verify(gateway).registerPendingCallback("STEP_DEV_1", step);
    }

    @Test
    @DisplayName("stepConfig 缺必填 / requestData 为空 → failStep，不下发")
    void missingRequiredFields() {
        TaskStep noCommand = step("{\"device\":\"STACKER-01\"}", REQUEST);
        runtime.start(new StepContext(noCommand, gateway));
        verify(agvDriver, never()).dispatchTask(any(), anyString());
        verify(gateway).failStep(eq(noCommand), anyString());

        TaskStep noRequest = step(CONFIG, "");
        runtime.start(new StepContext(noRequest, gateway));
        verify(gateway).failStep(eq(noRequest), anyString());
    }

    @Test
    @DisplayName("驱动判定下发失败 → failStep，不注册待回调")
    void dispatchResponseFailure() {
        when(agvDriver.checkDispatchResponse(any(), anyString())).thenReturn("设备忙");
        TaskStep step = step();
        runtime.start(new StepContext(step, gateway));

        verify(gateway).failStep(eq(step), anyString());
        verify(gateway, never()).registerPendingCallback(anyString(), any());
    }

    @Test
    @DisplayName("下发抛异常 → failStep，不注册待回调")
    void dispatchThrows() {
        when(agvDriver.dispatchTask(any(), anyString())).thenThrow(new RuntimeException("连接超时"));
        TaskStep step = step();
        runtime.start(new StepContext(step, gateway));

        verify(gateway).failStep(eq(step), anyString());
        verify(gateway, never()).registerPendingCallback(anyString(), any());
    }

    @Test
    @DisplayName("rehydrate：已有指令只重建等待回调，不重放下发")
    void rehydrateDoesNotReplayDispatch() {
        TaskStep step = step();
        step.setAgvCommandId("STEP_DEV_1");

        runtime.rehydrate(new StepContext(step, gateway));
        verify(agvDriver, never()).dispatchTask(any(), anyString());
        verify(gateway).registerPendingCallback("STEP_DEV_1", step);
    }

    @Test
    @DisplayName("rehydrate：无指令（崩溃在下发前）不注册等待，交全局看门狗兜底")
    void rehydrateWithoutCommand() {
        runtime.rehydrate(new StepContext(step(), gateway));
        verify(agvDriver, never()).dispatchTask(any(), anyString());
        verify(gateway, never()).registerPendingCallback(anyString(), any());
    }

    @Test
    @DisplayName("start 恢复识别：已有 agvCommandId 跳过下发")
    void startResumeSkipsDispatch() {
        TaskStep step = step();
        step.setAgvCommandId("STEP_DEV_1");
        runtime.start(new StepContext(step, gateway));

        verify(agvDriver, never()).dispatchTask(any(), anyString());
        verify(gateway).registerPendingCallback("STEP_DEV_1", step);
    }

    @Test
    @DisplayName("cancel：best-effort 调用设备取消，异常也接受取消")
    void cancelIsBestEffort() {
        TaskStep step = step();
        assertThat(runtime.cancel(new StepContext(step, gateway))).isTrue();
        verify(agvDriver).cancelTask(eq(instance), eq("STEP_DEV_1"));

        when(agvDriver.cancelTask(any(), anyString())).thenThrow(new RuntimeException("设备不可达"));
        assertThat(runtime.cancel(new StepContext(step, gateway))).isTrue();
    }
}
