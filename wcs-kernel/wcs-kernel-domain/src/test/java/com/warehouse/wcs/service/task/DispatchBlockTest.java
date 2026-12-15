package com.warehouse.wcs.service.task;

import com.warehouse.wcs.kernel.port.ExceptionCommandPort;
import com.warehouse.wcs.kernel.port.LocationLockProvider;
import com.warehouse.wcs.model.*;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.task.gate.DispatchGate;
import com.warehouse.wcs.spi.DeviceOnlineProvider;
import com.warehouse.wcs.spi.DispatchGuardProvider;
import com.warehouse.wcs.spi.PositionPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import static com.warehouse.wcs.model.DispatchBlock.Cause.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DispatchBlockTest {
    @Mock PositionPort positions;
    @Mock LocationLockProvider locks;
    @Mock ExceptionCommandPort exceptions;
    @Mock ObjectProvider<DeviceOnlineProvider> devices;
    @Mock ObjectProvider<DispatchGuardProvider> guards;
    @Mock TaskPlanStorePort store;
    @Mock AgvTaskQueue queue;

    private final TaskStep step = new TaskStep("T1", 1, StepType.CARRY, "A", "B",
            null, PositionState.FREE, null, null, null, null);

    private DispatchGate gate() {
        return new DispatchGate(positions, exceptions, locks, devices, guards);
    }

    @Test
    void preservesFirstObservationAcrossRescansAndClearsOnResume() {
        var executor = new StepExecutor(positions, queue, store, null, null, null, null,
                exceptions, gate(), null, null, null, null, null);
        when(queue.isRcsAssign()).thenReturn(true);
        var target = new Position("B", "TEST", PositionState.FREE, "A", 1, 1, 1);
        when(positions.getPosition("A")).thenReturn(null);
        when(positions.getPosition("B")).thenReturn(target);
        assertThat(target.casLock(PositionState.FREE, "T2")).isTrue();

        executor.executeStep(step);
        assertThat(step.getStatus()).isEqualTo(StepStatus.BLOCKED);
        var first = step.dispatchBlock();
        assertThat(first.reason()).isEqualTo(new DispatchBlock(TASK_LOCK, "B", "T2",
                "目标位被其他任务占用: B (lockedBy=T2)"));
        assertThat(step.getFailReason()).isEqualTo("门禁拒绝: " + first.reason().message());
        assertThat(executor.resumeBlockedStep(step)).isFalse();
        verify(store, times(1)).onStepBlocked(step);

        assertThat(target.unlockAndSetState(PositionState.FREE, "T2")).isTrue();
        when(locks.hasLock("A")).thenReturn(false);
        when(locks.hasLock("B")).thenReturn(true, false);
        assertThat(executor.resumeBlockedStep(step)).isFalse();
        var second = step.dispatchBlock();
        assertThat(second.reason().cause()).isEqualTo(BUSINESS_LOCK);
        assertThat(second.reason().ownerTaskNo()).isNull();
        assertThat(second.since()).isEqualTo(first.since());
        assertThat(second.checkedAt()).isGreaterThanOrEqualTo(first.checkedAt());
        verify(store, times(2)).onStepBlocked(step);
        assertThat(executor.resumeBlockedStep(step)).isTrue();
        assertThat(step.getStatus()).isEqualTo(StepStatus.PENDING);
        assertThat(step.dispatchBlock()).isNull();
        assertThat(step.getFailReason()).isNull();
        verify(store).onStepUnblocked(step);
        verify(queue).submit("CARRY", step);
    }

    @Test
    void firstFailureWinsAndFreeTextNeverBecomesATaskLock() {
        var gate = gate();
        step.setAssignedAgvId("AGV-7");
        when(devices.getIfAvailable()).thenReturn(id -> false);
        assertThat(gate.evaluate(step)).isEqualTo(new DispatchBlock(DEVICE_OFFLINE, "AGV-7", null, "设备离线: AGV-7"));
        verifyNoInteractions(positions, locks, exceptions, guards);
        step.setAssignedAgvId(null);
        var target = new Position("B", "TEST", PositionState.HAS_RACK, "A", 1, 1, 1);
        when(positions.getPosition("A")).thenReturn(null);
        when(positions.getPosition("B")).thenReturn(target);
        assertThat(gate.evaluate(step).cause()).isEqualTo(STATE_MISMATCH);
        assertThat(target.casLock(PositionState.HAS_RACK, "T1")).isTrue();
        when(exceptions.hasOpenByPosition("A")).thenReturn(true, false);
        assertThat(gate.evaluate(step).cause()).isEqualTo(OPEN_EXCEPTION);
        when(guards.getIfAvailable()).thenReturn(ctx -> "目标位被其他任务占用: B (lockedBy=T2)");
        assertThat(gate.evaluate(step)).isEqualTo(new DispatchBlock(GUARD, null, null, gate.check(step)));
    }
}
