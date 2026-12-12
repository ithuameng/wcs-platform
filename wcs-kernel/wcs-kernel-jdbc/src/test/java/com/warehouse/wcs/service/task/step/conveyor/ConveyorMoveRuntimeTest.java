package com.warehouse.wcs.service.task.step.conveyor;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.exception.ExceptionService;
import com.warehouse.wcs.service.orchestration.SignalWaitSpec;
import com.warehouse.wcs.service.task.step.StepCompletionGateway;
import com.warehouse.wcs.service.task.step.StepContext;
import com.warehouse.wcs.service.task.step.signal.PlcSignalBridge;
import com.warehouse.wcs.service.task.step.signal.SignalWaitManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ConveyorMoveRuntime} 单测：启动写入 + 到位等待委托、必填校验、
 * PLC 不可用/写入异常失败、重启恢复不重放启动、人工放行与取消。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ConveyorMoveRuntimeTest {

    @Mock
    private PlcSignalBridge bridge;
    @Mock
    private ObjectProvider<PlcSignalBridge> bridgeProvider;
    @Mock
    private SignalWaitManager signalWaitManager;
    @Mock
    private ExceptionService exceptionService;
    @Mock
    private StepCompletionGateway gateway;

    private ConveyorMoveRuntime runtime;

    @BeforeEach
    void setUp() {
        when(bridgeProvider.getIfAvailable()).thenReturn(bridge);
        when(bridge.isAvailable()).thenReturn(true);
        runtime = new ConveyorMoveRuntime(bridgeProvider, signalWaitManager, exceptionService);
    }

    private TaskStep step(String config) {
        return new TaskStep("STEP_CONV_1", "T-CONV", 1, StepKind.CONVEYOR_MOVE, null, config,
                "B01", "B01", null, null, null, null, null, null, null, null);
    }

    private static final String FULL_CONFIG =
            "{\"device\":\"CONV-01\",\"startTag\":\"Conv1.Start\",\"startValue\":\"1\",\"startPulseMs\":800,"
                    + "\"doneTag\":\"Conv1.AtTarget\",\"doneExpect\":\"1\",\"timeout\":\"PT5M\","
                    + "\"onTimeout\":\"FAIL\",\"fanout\":true}";

    @Test
    @DisplayName("supportedKinds 仅 CONVEYOR_MOVE")
    void supportedKinds() {
        assertThat(runtime.supportedKinds()).containsExactly("CONVEYOR_MOVE");
    }

    @Test
    @DisplayName("启动写入成功 → 委托到位等待注册（字段映射正确），不直接 complete")
    void startWritesThenRegistersWait() {
        TaskStep step = step(FULL_CONFIG);
        runtime.start(new StepContext(step, gateway));

        verify(bridge).writeSignal("CONV-01", "Conv1.Start", "1", 800L);

        ArgumentCaptor<SignalWaitSpec> captor = ArgumentCaptor.forClass(SignalWaitSpec.class);
        verify(signalWaitManager).register(eq(step), captor.capture(), eq(gateway), eq(false));
        SignalWaitSpec wait = captor.getValue();
        assertThat(wait.getDevice()).isEqualTo("CONV-01");
        assertThat(wait.getTag()).isEqualTo("Conv1.AtTarget");
        assertThat(wait.getExpect()).isEqualTo("1");
        assertThat(wait.getMode()).isEqualTo("LEVEL");
        assertThat(wait.getTimeout()).isEqualTo("PT5M");

        verify(gateway, never()).complete(any());
        verify(gateway, never()).failStep(any(), anyString());
    }

    @Test
    @DisplayName("startPulseMs/startValue/doneExpect 缺省兜底：脉冲 null、值 \"1\"")
    void defaultsApplied() {
        TaskStep step = step("{\"device\":\"CONV-01\",\"startTag\":\"Conv1.Start\","
                + "\"doneTag\":\"Conv1.AtTarget\",\"timeout\":\"PT5M\"}");
        runtime.start(new StepContext(step, gateway));

        verify(bridge).writeSignal("CONV-01", "Conv1.Start", "1", null);
        ArgumentCaptor<SignalWaitSpec> captor = ArgumentCaptor.forClass(SignalWaitSpec.class);
        verify(signalWaitManager).register(eq(step), captor.capture(), eq(gateway), eq(false));
        assertThat(captor.getValue().getExpect()).isEqualTo("1");
    }

    @Test
    @DisplayName("stepConfig 缺必填项 → failStep，不触碰 PLC")
    void missingRequiredFields() {
        TaskStep step = step("{\"device\":\"CONV-01\",\"startTag\":\"Conv1.Start\"}");
        runtime.start(new StepContext(step, gateway));

        verify(bridge, never()).writeSignal(anyString(), anyString(), anyString(), any());
        verify(signalWaitManager, never()).register(any(), any(), any(), eq(false));
        verify(gateway).failStep(eq(step), anyString());
    }

    @Test
    @DisplayName("缺 timeout → failStep（防永久等待）")
    void missingTimeout() {
        TaskStep step = step("{\"device\":\"CONV-01\",\"startTag\":\"Conv1.Start\",\"doneTag\":\"Conv1.AtTarget\"}");
        runtime.start(new StepContext(step, gateway));

        verify(bridge, never()).writeSignal(anyString(), anyString(), anyString(), any());
        verify(gateway).failStep(eq(step), anyString());
    }

    @Test
    @DisplayName("PLC 桥接不可用 → failStep，不注册等待")
    void bridgeUnavailable() {
        when(bridgeProvider.getIfAvailable()).thenReturn(null);
        TaskStep step = step(FULL_CONFIG);
        runtime.start(new StepContext(step, gateway));

        verify(bridge, never()).writeSignal(anyString(), anyString(), anyString(), any());
        verify(signalWaitManager, never()).register(any(), any(), any(), eq(false));
        verify(gateway).failStep(eq(step), anyString());
    }

    @Test
    @DisplayName("启动写入抛异常 → failStep（进入普通失败链路），不注册等待")
    void writeFailure() {
        doThrow(new RuntimeException("write timeout"))
                .when(bridge).writeSignal(anyString(), anyString(), anyString(), any());
        TaskStep step = step(FULL_CONFIG);
        runtime.start(new StepContext(step, gateway));

        verify(signalWaitManager, never()).register(any(), any(), any(), eq(false));
        verify(gateway).failStep(eq(step), anyString());
        verify(gateway, never()).complete(any());
    }

    @Test
    @DisplayName("rehydrate（重启恢复）不重放启动写入，但重建到位等待（recovering=true）")
    void rehydrateDoesNotReplayStart() {
        TaskStep step = step(FULL_CONFIG);
        runtime.rehydrate(new StepContext(step, gateway));

        verify(bridgeProvider, never()).getIfAvailable();
        verify(bridge, never()).writeSignal(anyString(), anyString(), anyString(), any());
        verify(signalWaitManager).register(eq(step), any(SignalWaitSpec.class), eq(gateway), eq(true));
        verify(gateway, never()).failStep(any(), anyString());
    }

    @Test
    @DisplayName("forceComplete（人工放行）：注销等待 + 关闭异常单 + complete")
    void forceComplete() {
        TaskStep step = step(FULL_CONFIG);
        runtime.forceComplete(new StepContext(step, gateway));

        verify(signalWaitManager).unregister("STEP_CONV_1");
        verify(exceptionService).autoResolveByStep("T-CONV", 1, "STEP_CONV_1", "人工放行自动关闭");
        verify(gateway).complete(step);
    }

    @Test
    @DisplayName("cancel：注销到位等待并返回 true")
    void cancel() {
        TaskStep step = step(FULL_CONFIG);
        assertThat(runtime.cancel(new StepContext(step, gateway))).isTrue();
        verify(signalWaitManager).unregister("STEP_CONV_1");
    }
}
