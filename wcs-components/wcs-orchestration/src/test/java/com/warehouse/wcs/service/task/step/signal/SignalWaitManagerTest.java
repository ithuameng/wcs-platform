package com.warehouse.wcs.service.task.step.signal;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.exception.ExceptionService;
import com.warehouse.wcs.service.orchestration.SignalWaitSpec;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.service.task.TaskStepRuntimeStore;
import com.warehouse.wcs.service.task.step.StepCompletionGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SignalWaitManager} 多条件等待测试：单条件存量兼容（注册即满足）、
 * 多条件 ALL 乱序到达、ANY 任一满足、LEVEL 动态回落、fanout 占用互斥。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SignalWaitManagerTest {

    @Mock
    private PlcSignalBridge bridge;
    @Mock
    private ObjectProvider<PlcSignalBridge> bridgeProvider;
    @Mock
    private TaskPlanStore taskPlanStore;
    @Mock
    private StepCompletionGateway gateway;
    @Mock
    private ExceptionService exceptionService;
    @Mock
    private TaskStepRuntimeStore runtimeStore;

    private SignalWaitManager manager;

    @BeforeEach
    void setUp() {
        when(bridgeProvider.getIfAvailable()).thenReturn(bridge);
        when(bridge.isAvailable()).thenReturn(true);
        manager = new SignalWaitManager(bridgeProvider, taskPlanStore, exceptionService, runtimeStore);
    }

    private TaskStep step(String stepId) {
        return new TaskStep(stepId, "T-SIG", 1, StepKind.SIGNAL_WAIT, null, "{}",
                "B01", "B01", null, null, null, null, null, null, null, null);
    }

    /** 多条件 spec：两条 LEVEL 条件，logic 可配 */
    private SignalWaitSpec multiCondSpec(String logic) {
        SignalWaitSpec spec = new SignalWaitSpec();
        spec.setConditions(Arrays.asList(
                cond("PLC-01", "S3.DoorOpen", "1"),
                cond("PLC-02", "S3.Locked", "1")));
        spec.setLogic(logic);
        spec.setMode("LEVEL");
        spec.setTimeout("PT10M");
        spec.setFanout(true); // 测试内避免互斥干扰
        return spec;
    }

    private SignalWaitSpec.Condition cond(String device, String tag, String expect) {
        SignalWaitSpec.Condition c = new SignalWaitSpec.Condition();
        c.setDevice(device);
        c.setTag(tag);
        c.setExpect(expect);
        return c;
    }

    @Test
    @DisplayName("单条件存量格式：注册时信号已满足 → 立即完成（NATURAL 兼容）")
    void singleConditionSatisfiedOnRegister() {
        SignalWaitSpec spec = new SignalWaitSpec();
        spec.setDevice("PLC-01");
        spec.setTag("S3.AllowIn");
        spec.setExpect("1");
        spec.setTimeout("PT10M");
        when(bridge.readSignal("PLC-01", "S3.AllowIn")).thenReturn("true"); // 归一化后 = "1"

        TaskStep step = step("STEP_SIG_1");
        manager.register(step, spec, gateway);

        verify(gateway).complete(step);
        assertThat(manager.waitingCount()).isZero();
    }

    @Test
    @DisplayName("多条件 ALL：A 先满足、B 后到（乱序）→ B 事件到达时整组完成")
    void multiConditionAllOutOfOrder() {
        SignalWaitSpec spec = multiCondSpec("ALL");
        when(bridge.readSignal("PLC-01", "S3.DoorOpen")).thenReturn("0");
        when(bridge.readSignal("PLC-02", "S3.Locked")).thenReturn("0");

        TaskStep step = step("STEP_SIG_2");
        manager.register(step, spec, gateway);
        verify(gateway, never()).complete(any()); // 注册时无一满足

        // 事件：A 先跳变（1）→ 未完成；B 后到（1）→ 整组完成
        manager.onSignal("PLC-01", "S3.DoorOpen", "1", "0");
        verify(gateway, never()).complete(any());

        manager.onSignal("PLC-02", "S3.Locked", "1", "0");
        verify(gateway).complete(step);
        assertThat(manager.waitingCount()).isZero();
    }

    @Test
    @DisplayName("多条件 ANY：任一条件满足即完成")
    void multiConditionAny() {
        SignalWaitSpec spec = multiCondSpec("ANY");
        when(bridge.readSignal("PLC-01", "S3.DoorOpen")).thenReturn("0");
        when(bridge.readSignal("PLC-02", "S3.Locked")).thenReturn("0");

        TaskStep step = step("STEP_SIG_3");
        manager.register(step, spec, gateway);

        manager.onSignal("PLC-02", "S3.Locked", "1", "0");
        verify(gateway).complete(step);
    }

    @Test
    @DisplayName("多条件 ALL：LEVEL 动态回落——满足后信号回 0 再事件回 1 需重新满足")
    void multiConditionAllLevelDynamic() {
        SignalWaitSpec spec = multiCondSpec("ALL");
        when(bridge.readSignal("PLC-01", "S3.DoorOpen")).thenReturn("0");
        when(bridge.readSignal("PLC-02", "S3.Locked")).thenReturn("0");

        TaskStep step = step("STEP_SIG_4");
        manager.register(step, spec, gateway);

        manager.onSignal("PLC-01", "S3.DoorOpen", "1", "0"); // A 满足
        manager.onSignal("PLC-01", "S3.DoorOpen", "0", "1"); // A 回落（satisfied 取消）
        manager.onSignal("PLC-02", "S3.Locked", "1", "0");   // B 满足，但 A 已回落 → 不完成
        verify(gateway, never()).complete(any());

        manager.onSignal("PLC-01", "S3.DoorOpen", "1", "0"); // A 再满足 → 整组完成
        verify(gateway).complete(step);
    }

    @Test
    @DisplayName("多条件 ALL：轮询兜底路径与事件路径等效（sweep 重读判定）")
    void multiConditionAllViaPoll() {
        SignalWaitSpec spec = multiCondSpec("ALL");
        when(bridge.readSignal("PLC-01", "S3.DoorOpen")).thenReturn("1"); // A 注册即满足
        when(bridge.readSignal("PLC-02", "S3.Locked")).thenReturn("0");

        TaskStep step = step("STEP_SIG_5");
        manager.register(step, spec, gateway);
        verify(gateway, never()).complete(any()); // 仅 A 满足

        // 轮询重读：B 变 1 → 整组完成（无事件驱动也能收敛）
        when(bridge.readSignal("PLC-02", "S3.Locked")).thenReturn("1");
        manager.sweep();
        verify(gateway).complete(step);
    }

    @Test
    @DisplayName("fanout=false：条件信号已被其他任务占用 → 注册抛 IllegalStateException")
    void fanoutOccupationConflict() {
        SignalWaitSpec first = new SignalWaitSpec();
        first.setDevice("PLC-01");
        first.setTag("S3.AllowIn");
        first.setExpect("1");
        first.setTimeout("PT10M"); // fanout 缺省 false
        when(bridge.readSignal("PLC-01", "S3.AllowIn")).thenReturn("0");
        manager.register(step("STEP_SIG_6"), first, gateway);

        SignalWaitSpec second = new SignalWaitSpec();
        second.setDevice("PLC-01");
        second.setTag("S3.AllowIn");
        second.setExpect("1");
        second.setTimeout("PT10M");

        assertThatThrownBy(() -> manager.register(step("STEP_SIG_7"), second, gateway))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("fanout=false");
        assertThat(manager.waitingCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("fanout=false：同 stepId 重复注册 → 覆盖不冲突（start/恢复双路径自幂等）")
    void sameStepReRegisterOverwrites() {
        SignalWaitSpec spec = new SignalWaitSpec();
        spec.setDevice("PLC-01");
        spec.setTag("S3.AllowIn");
        spec.setExpect("1");
        spec.setTimeout("PT10M"); // fanout 缺省 false
        when(bridge.readSignal("PLC-01", "S3.AllowIn")).thenReturn("0");

        TaskStep step = step("STEP_SIG_9");
        manager.register(step, spec, gateway);
        manager.register(step, spec, gateway); // 同步骤再次注册（模拟 rehydrate/队列恢复重复触发）

        assertThat(manager.waitingCount()).isEqualTo(1);
        verify(gateway, never()).failStep(any(), anyString());
    }

    @Test
    @DisplayName("fanout=false 恢复路径冲突：不抛出、步骤 SUSPENDED + 落 MANUAL 异常单（不 failStep）")
    void rehydrateConflictSuspendsInsteadOfFail() {
        SignalWaitSpec first = new SignalWaitSpec();
        first.setDevice("PLC-01");
        first.setTag("S3.AllowIn");
        first.setExpect("1");
        first.setTimeout("PT10M"); // fanout 缺省 false
        when(bridge.readSignal("PLC-01", "S3.AllowIn")).thenReturn("0");
        manager.register(step("STEP_SIG_12"), first, gateway); // 占用者（先恢复的步骤）

        SignalWaitSpec second = new SignalWaitSpec();
        second.setDevice("PLC-01");
        second.setTag("S3.AllowIn");
        second.setExpect("1");
        second.setTimeout("PT10M");

        TaskStep victim = step("STEP_SIG_13");
        manager.register(victim, second, gateway, true); // 恢复路径冲突

        assertThat(victim.getStatus()).isEqualTo(StepStatus.SUSPENDED);
        assertThat(victim.getFailReason()).contains("重启恢复时信号被其他任务占用").contains("已挂起待人工处理");
        verify(taskPlanStore).onStepSuspended(victim);
        verify(exceptionService).report(any(), anyString(), any(), anyString(),
                any(), any(), any(), anyString());
        verify(gateway, never()).failStep(any(), anyString());
        assertThat(manager.waitingCount()).isEqualTo(1); // 占用者保留，冲突方不注册
    }

    @Test
    @DisplayName("超时挂起（onTimeout=SUSPEND）：置 SUSPENDED + 持久化 + 落 TIMEOUT 异常单，不走 failStep")
    void timeoutSuspendsStepAndReportsException() {
        SignalWaitSpec spec = new SignalWaitSpec();
        spec.setDevice("PLC-01");
        spec.setTag("S3.AllowIn");
        spec.setExpect("1");
        spec.setTimeout("-PT1S"); // 负超时：注册即已过期，触发 handleTimeout
        when(bridge.readSignal("PLC-01", "S3.AllowIn")).thenReturn("0");

        TaskStep step = step("STEP_SIG_8");
        manager.register(step, spec, gateway);
        verify(gateway, never()).complete(any());

        manager.sweep();

        assertThat(step.getStatus()).isEqualTo(StepStatus.SUSPENDED);
        assertThat(step.getFailReason()).contains("信号等待超时").contains("已挂起待人工处理");
        verify(taskPlanStore).onStepSuspended(step);
        verify(exceptionService).report(any(), anyString(), any(), anyString(),
                any(), any(), any(), anyString());
        verify(gateway, never()).failStep(any(), anyString()); // SUSPEND 不走失败链路
        assertThat(manager.waitingCount()).isZero();
    }
}
