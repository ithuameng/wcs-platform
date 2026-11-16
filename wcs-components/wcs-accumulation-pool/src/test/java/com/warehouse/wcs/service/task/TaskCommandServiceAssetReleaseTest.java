package com.warehouse.wcs.service.task;

import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.orchestration.TaskOrchestrator;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.spi.AssetLedgerHook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Collections;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任务取消路径的载具释放单测（P4-4）。
 *
 * <p>取消属于"任务结束"，必须释放该任务占用的载具，否则载具会永久停留在 IN_USE。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TaskCommandServiceAssetReleaseTest {

    @Mock
    private PositionService positionService;
    @Mock
    private TaskOrchestrator taskOrchestrator;
    @Mock
    private TaskPlanStore taskPlanStore;
    @Mock
    private AgvTaskQueue agvTaskQueue;
    @Mock
    private StepExecutor stepExecutor;
    @Mock
    private AssetLedgerHook assetLedgerHook;
    @Mock
    private TaskPlan plan;
    @Mock
    private TaskStep step;

    private TaskCommandService service;

    @BeforeEach
    void setUp() {
        service = new TaskCommandService(positionService, taskOrchestrator, taskPlanStore, agvTaskQueue, stepExecutor);
        service.setAssetLedgerHook(assetLedgerHook);
    }

    @Test
    @DisplayName("取消未下发任务：取消成功后释放该任务占用的载具")
    void cancelTask_releasesAssets() {
        when(taskPlanStore.getPlan("T1")).thenReturn(plan);
        when(plan.getAllSteps()).thenReturn(Collections.singletonList(step));
        when(step.getStatus()).thenReturn(StepStatus.PENDING);
        when(stepExecutor.cancelExecutingStep("T1")).thenReturn("ok");
        when(agvTaskQueue.removeByTaskNo("T1")).thenReturn(0);
        when(positionService.rollbackPositionsByTaskNo("T1")).thenReturn(0);

        Map<String, Object> result = service.cancelTask("T1");

        assertThat(result.get("success")).isEqualTo(true);
        verify(taskPlanStore).cancelPlan("T1");
        verify(assetLedgerHook).onTaskFinished("T1");
    }

    @Test
    @DisplayName("RCS 拒绝取消：不标记取消，也不释放载具")
    void cancelTask_rcsRejected_keepsAssets() {
        when(taskPlanStore.getPlan("T1")).thenReturn(plan);
        when(plan.getAllSteps()).thenReturn(Collections.singletonList(step));
        when(step.getStatus()).thenReturn(StepStatus.PENDING);
        when(stepExecutor.cancelExecutingStep("T1")).thenReturn("rejected");

        Map<String, Object> result = service.cancelTask("T1");

        assertThat(result.get("success")).isEqualTo(false);
        verify(taskPlanStore, never()).cancelPlan(anyString());
        verify(assetLedgerHook, never()).onTaskFinished(anyString());
    }

    @Test
    @DisplayName("台账未装配（未引入 wcs-asset）：取消流程正常，不抛 NPE")
    void cancelTask_withoutHook() {
        TaskCommandService noHook = new TaskCommandService(
                positionService, taskOrchestrator, taskPlanStore, agvTaskQueue, stepExecutor);
        when(taskPlanStore.getPlan("T2")).thenReturn(plan);
        when(plan.getAllSteps()).thenReturn(Collections.singletonList(step));
        when(step.getStatus()).thenReturn(StepStatus.PENDING);
        when(stepExecutor.cancelExecutingStep("T2")).thenReturn("ok");

        Map<String, Object> result = noHook.cancelTask("T2");

        assertThat(result.get("success")).isEqualTo(true);
    }
}
