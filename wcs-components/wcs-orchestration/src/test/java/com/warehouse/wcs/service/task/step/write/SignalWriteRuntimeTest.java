package com.warehouse.wcs.service.task.step.write;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.task.step.StepCompletionGateway;
import com.warehouse.wcs.service.task.step.StepContext;
import com.warehouse.wcs.service.task.step.signal.PlcSignalBridge;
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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SignalWriteRuntime} 单测：写成功完成、必填缺失失败、写入异常失败、
 * 回读校验、有副作用 kind 的重启恢复不重放。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SignalWriteRuntimeTest {

    @Mock
    private PlcSignalBridge bridge;
    @Mock
    private ObjectProvider<PlcSignalBridge> bridgeProvider;
    @Mock
    private StepCompletionGateway gateway;

    private SignalWriteRuntime runtime;

    @BeforeEach
    void setUp() {
        when(bridgeProvider.getIfAvailable()).thenReturn(bridge);
        when(bridge.isAvailable()).thenReturn(true);
        runtime = new SignalWriteRuntime(bridgeProvider);
    }

    private TaskStep step(String config) {
        return new TaskStep("STEP_PLC_1", "T-PLC", 1, StepKind.SIGNAL_WRITE, null, config,
                "B01", "B01", null, null, null, null, null, null, null, null);
    }

    @Test
    @DisplayName("supportedKinds 仅 SIGNAL_WRITE")
    void supportedKinds() {
        assertThat(runtime.supportedKinds()).containsExactly("SIGNAL_WRITE");
    }

    @Test
    @DisplayName("写入成功 → complete，写入参数透传（含脉冲）")
    void writeSuccess() {
        TaskStep step = step("{\"device\":\"PLC-01\",\"tag\":\"Station3.Go\",\"value\":\"1\",\"pulseMs\":500}");
        runtime.start(new StepContext(step, gateway));

        verify(bridge).writeSignal("PLC-01", "Station3.Go", "1", 500L);
        verify(gateway).complete(step);
        verify(gateway, never()).failStep(any(), anyString());
    }

    @Test
    @DisplayName("stepConfig 缺必填项 → failStep，不触碰 PLC")
    void missingRequiredFields() {
        TaskStep step = step("{\"device\":\"PLC-01\"}");
        runtime.start(new StepContext(step, gateway));

        verify(bridge, never()).writeSignal(anyString(), anyString(), anyString(), any());
        verify(gateway).failStep(eq(step), anyString());
    }

    @Test
    @DisplayName("PLC 桥接不可用 → failStep")
    void bridgeUnavailable() {
        when(bridgeProvider.getIfAvailable()).thenReturn(null);
        TaskStep step = step("{\"device\":\"PLC-01\",\"tag\":\"S3.Go\",\"value\":\"1\"}");
        runtime.start(new StepContext(step, gateway));

        verify(bridge, never()).writeSignal(anyString(), anyString(), anyString(), any());
        verify(gateway).failStep(eq(step), anyString());
    }

    @Test
    @DisplayName("写入抛异常 → failStep（进入普通失败链路）")
    void writeFailure() {
        doThrow(new RuntimeException("write timeout"))
                .when(bridge).writeSignal(anyString(), anyString(), anyString(), any());
        TaskStep step = step("{\"device\":\"PLC-01\",\"tag\":\"S3.Go\",\"value\":\"1\"}");
        runtime.start(new StepContext(step, gateway));

        verify(gateway).failStep(eq(step), anyString());
        verify(gateway, never()).complete(any());
    }

    @Test
    @DisplayName("verify=true 回读一致（布尔归一） → complete")
    void verifyMatch() {
        TaskStep step = step("{\"device\":\"PLC-01\",\"tag\":\"S3.Go\",\"value\":\"1\",\"verify\":true}");
        when(bridge.readSignal("PLC-01", "S3.Go")).thenReturn("true");

        runtime.start(new StepContext(step, gateway));

        verify(bridge).readSignal("PLC-01", "S3.Go");
        verify(gateway).complete(step);
        verify(gateway, never()).failStep(any(), anyString());
    }

    @Test
    @DisplayName("verify=true 回读不一致 → failStep")
    void verifyMismatch() {
        TaskStep step = step("{\"device\":\"PLC-01\",\"tag\":\"S3.Go\",\"value\":\"1\",\"verify\":true}");
        when(bridge.readSignal("PLC-01", "S3.Go")).thenReturn("0");

        runtime.start(new StepContext(step, gateway));

        verify(gateway).failStep(eq(step), anyString());
        verify(gateway, never()).complete(any());
    }

    @Test
    @DisplayName("rehydrate（重启恢复）不重放写入，直接完成")
    void rehydrateDoesNotReplay() {
        TaskStep step = step("{\"device\":\"PLC-01\",\"tag\":\"S3.Go\",\"value\":\"1\"}");
        runtime.rehydrate(new StepContext(step, gateway));

        verify(bridgeProvider, never()).getIfAvailable();
        verify(bridge, never()).writeSignal(anyString(), anyString(), anyString(), any());
        verify(gateway).complete(step);
        verify(gateway, never()).failStep(any(), anyString());
    }

    // ==================== 批量写入（配方场景） ====================

    private static final String BATCH_CONFIG =
            "{\"writes\":["
                    + "{\"device\":\"PLC-01\",\"tag\":\"R.Mode\",\"value\":\"3\"},"
                    + "{\"device\":\"PLC-01\",\"tag\":\"R.Slot\",\"value\":\"7\"},"
                    + "{\"device\":\"PLC-01\",\"tag\":\"R.Speed\",\"value\":\"1200\",\"pulseMs\":0}"
                    + "]}";

    @Test
    @DisplayName("批量写入全部成功 → complete，逐条按序透传")
    void batchWriteSuccess() {
        TaskStep step = step(BATCH_CONFIG);
        runtime.start(new StepContext(step, gateway));

        verify(bridge).writeSignal("PLC-01", "R.Mode", "3", null);
        verify(bridge).writeSignal("PLC-01", "R.Slot", "7", null);
        verify(bridge).writeSignal("PLC-01", "R.Speed", "1200", 0L);
        verify(gateway).complete(step);
        verify(gateway, never()).failStep(any(), anyString());
    }

    @Test
    @DisplayName("批量写入第 2 条失败 → failStep（整组重试语义）")
    void batchWritePartialFailure() {
        doThrow(new RuntimeException("write timeout"))
                .when(bridge).writeSignal("PLC-01", "R.Slot", "7", null);
        TaskStep step = step(BATCH_CONFIG);
        runtime.start(new StepContext(step, gateway));

        verify(gateway).failStep(eq(step), anyString());
        verify(gateway, never()).complete(any());
    }

    @Test
    @DisplayName("批量写入缺条目必填项 → failStep")
    void batchWriteMissingField() {
        TaskStep step = step("{\"writes\":[{\"device\":\"PLC-01\",\"tag\":\"R.Mode\",\"value\":\"3\"},"
                + "{\"device\":\"PLC-01\",\"tag\":\"R.Slot\"}]}");
        runtime.start(new StepContext(step, gateway));

        verify(bridge, never()).writeSignal(anyString(), anyString(), anyString(), any());
        verify(gateway).failStep(eq(step), anyString());
    }

    @Test
    @DisplayName("批量写入 verify=true 逐条回读一致 → complete")
    void batchWriteVerify() {
        TaskStep step = step("{\"writes\":["
                + "{\"device\":\"PLC-01\",\"tag\":\"R.Mode\",\"value\":\"3\"},"
                + "{\"device\":\"PLC-01\",\"tag\":\"R.Slot\",\"value\":\"7\"}],\"verify\":true}");
        when(bridge.readSignal("PLC-01", "R.Mode")).thenReturn("3.0");
        when(bridge.readSignal("PLC-01", "R.Slot")).thenReturn("7");

        runtime.start(new StepContext(step, gateway));

        verify(bridge).readSignal("PLC-01", "R.Mode");
        verify(bridge).readSignal("PLC-01", "R.Slot");
        verify(gateway).complete(step);
        verify(gateway, never()).failStep(any(), anyString());
    }
}
