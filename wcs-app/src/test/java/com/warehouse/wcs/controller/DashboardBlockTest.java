package com.warehouse.wcs.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.wcs.model.*;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.service.task.step.StepKindRegistry;
import com.warehouse.wcs.service.wms.WmsTaskService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DashboardBlockTest {
    @Mock TaskPlanStore store;
    @Mock AgvTaskQueue queue;
    @Mock PositionService positions;
    @Mock StepExecutor executor;
    @Mock StepKindRegistry kinds;
    @Mock WmsTaskService wms;
    @InjectMocks DashboardController dashboard;

    private JsonNode firstStep() {
        return new ObjectMapper().valueToTree(dashboard.tasks()).at("/tasks/0/steps/0");
    }

    @Test
    void confirmsOnlyTheOriginallyObservedOwnerAndKeepsRestoredReasons() {
        var task = new TaskPlan("T1");
        var step = new TaskStep("T1", 1, StepType.CARRY, "A", "B", null, null, null, null, null, null);
        task.addStep(step);
        when(store.getAllPlans()).thenReturn(List.of(task));
        step.setStatus(StepStatus.BLOCKED);
        step.setFailReason("门禁拒绝: 旧记录");
        JsonNode restored = firstStep();
        assertThat(restored.has("dispatchBlock")).isFalse();
        assertThat(restored.get("failReason").asText()).isEqualTo(step.getFailReason());
        verifyNoInteractions(positions);

        var source = new Position("A", "DOCK", PositionState.FREE, "A", 1, 1, 1);
        when(positions.getPosition("A")).thenReturn(source);
        assertThat(source.casLock(PositionState.FREE, "T2")).isTrue();
        step.observeBlock(new DispatchBlock(DispatchBlock.Cause.TASK_LOCK, "A", "T2", "源位被占用"), 100L);
        assertThat(firstStep().has("dispatchBlock")).isFalse();
        step.setFailReason("门禁拒绝: 源位被占用");
        JsonNode block = firstStep().get("dispatchBlock");
        assertThat(block.get("cause").asText()).isEqualTo("TASK_LOCK");
        assertThat(block.get("ownerTaskNo").asText()).isEqualTo("T2");
        assertThat(block.get("ownerConfirmed").asBoolean()).isTrue();
        assertThat(block.get("since").asLong()).isEqualTo(100L);
        assertThat(source.unlockAndSetState(PositionState.FREE, "T2")).isTrue();
        assertThat(source.casLock(PositionState.FREE, "T3")).isTrue();
        JsonNode changed = firstStep().get("dispatchBlock");
        assertThat(changed.get("ownerTaskNo").asText()).isEqualTo("T2");
        assertThat(changed.get("ownerConfirmed").asBoolean()).isFalse();
        step.setStatus(StepStatus.CANCELLED);
        assertThat(firstStep().has("dispatchBlock")).isFalse();
        verify(positions, times(2)).getPosition("A");
        verifyNoMoreInteractions(positions);
    }
}
