package com.warehouse.wcs.service.task;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.step.DispatchHandler;
import com.warehouse.wcs.service.task.step.LockHandler;
import com.warehouse.wcs.service.task.step.ValidateHandler;
import com.warehouse.wcs.spi.AgvDriver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 步骤执行器测试（系统心脏）：Phase1 前置校验、Phase2 CAS 锁回滚、重试、取消。
 *
 * 通过 mock 全部依赖，仅验证执行引擎自身的分支决策与状态流转，不涉及真实 RCS/DB。
 */
class StepExecutorTest {

    private PositionService positionService;
    private AgvTaskQueue agvTaskQueue;
    private TaskPlanStore taskPlanStore;
    private AgvDriver agvDriver;

    private StepExecutor executor;

    private static final String TASK = "T1";
    private static final String AGV = "LATENT-01";

    @BeforeEach
    void setUp() {
        positionService = mock(PositionService.class);
        agvTaskQueue = mock(AgvTaskQueue.class);
        taskPlanStore = mock(TaskPlanStore.class);
        agvDriver = mock(AgvDriver.class);
        when(agvDriver.isEnabled()).thenReturn(false); // 关闭真实 RCS 下发

        // 传真实 Handler 实例（非 mock），保证测试覆盖 Handler 内部逻辑
        ValidateHandler validateHandler = new ValidateHandler(positionService, taskPlanStore);
        LockHandler lockHandler = new LockHandler(positionService, taskPlanStore);
        DispatchHandler dispatchHandler = new DispatchHandler(agvDriver, taskPlanStore);

        executor = new StepExecutor(positionService, agvTaskQueue, taskPlanStore, agvDriver,
                validateHandler, lockHandler, dispatchHandler);
    }

    private TaskStep step() {
        TaskStep s = new TaskStep(TASK, 1, StepType.LATENT,
                "FROM", "TO",
                PositionState.HAS_RACK_GOODS, PositionState.FREE,   // expectFrom / expectTo
                PositionState.FREE, PositionState.HAS_RACK_GOODS,   // afterFrom / afterTo
                "{}", "A");
        s.setAssignedAgvId(AGV);
        return s;
    }

    private Position pos(String code, ZoneType zone, PositionState state) {
        return new Position(code, zone, state, "A", 1, 1, 1);
    }

    @Test
    @DisplayName("Phase1：位置不存在 → 步骤失败并释放 AGV")
    void executeStep_positionNotExist_fails() {
        TaskStep s = step();
        when(positionService.getPosition(anyString())).thenReturn(null);

        executor.executeStep(s);

        assertThat(s.getStatus()).isEqualTo(StepStatus.FAILED);
        verify(taskPlanStore).onStepFailed(s);
        verify(agvTaskQueue).onAgvIdle(AGV);
    }

    @Test
    @DisplayName("Phase1：源位状态不匹配 → 步骤失败")
    void executeStep_sourceStateMismatch_fails() {
        TaskStep s = step();
        // 源位期望 HAS_RACK_GOODS，实际 FREE
        when(positionService.getPosition("FROM")).thenReturn(pos("FROM", ZoneType.INBOUND_BUFFER, PositionState.FREE));
        when(positionService.getPosition("TO")).thenReturn(pos("TO", ZoneType.DOCK, PositionState.FREE));

        executor.executeStep(s);

        assertThat(s.getStatus()).isEqualTo(StepStatus.FAILED);
        verify(taskPlanStore).onStepFailed(s);
    }

    @Test
    @DisplayName("Phase1：源位被其他任务锁定 → 步骤失败")
    void executeStep_lockedByOtherTask_fails() {
        TaskStep s = step();
        Position from = pos("FROM", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS);
        from.restoreLock("OTHER_TASK", PositionState.HAS_RACK_GOODS, System.currentTimeMillis()); // 被别的任务锁
        when(positionService.getPosition("FROM")).thenReturn(from);
        when(positionService.getPosition("TO")).thenReturn(pos("TO", ZoneType.DOCK, PositionState.FREE));

        executor.executeStep(s);

        assertThat(s.getStatus()).isEqualTo(StepStatus.FAILED);
        verify(taskPlanStore).onStepFailed(s);
    }

    @Test
    @DisplayName("Phase1：可重入 —— 源位已被本任务预锁(LOCKED)，放行至下发")
    void executeStep_reentrantLockedBySelf_passes() {
        TaskStep s = step();
        Position from = pos("FROM", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS);
        from.restoreLock(TASK, PositionState.HAS_RACK_GOODS, System.currentTimeMillis()); // 本任务预锁
        when(positionService.getPosition("FROM")).thenReturn(from);
        when(positionService.getPosition("TO")).thenReturn(pos("TO", ZoneType.DOCK, PositionState.FREE));
        when(positionService.lockPosition(anyString(), any(), anyString())).thenReturn(true);

        executor.executeStep(s);

        assertThat(s.getStatus()).isEqualTo(StepStatus.EXECUTING);
        verify(taskPlanStore).onStepExecuting(s);
        verify(taskPlanStore, never()).onStepFailed(s);
    }

    @Test
    @DisplayName("Phase2：目标位 CAS 锁定失败 → 回滚已锁定的源位并失败")
    void executeStep_casToLockFails_rollbackFrom() {
        TaskStep s = step();
        when(positionService.getPosition("FROM")).thenReturn(pos("FROM", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS));
        when(positionService.getPosition("TO")).thenReturn(pos("TO", ZoneType.DOCK, PositionState.FREE));
        when(positionService.lockPosition(eq("FROM"), any(), anyString())).thenReturn(true);
        when(positionService.lockPosition(eq("TO"), any(), anyString())).thenReturn(false);

        executor.executeStep(s);

        // 必须回滚已锁定的源位
        verify(positionService).unlockPosition(eq("FROM"), eq(PositionState.HAS_RACK_GOODS), anyString());
        assertThat(s.getStatus()).isEqualTo(StepStatus.FAILED);
        verify(taskPlanStore).onStepFailed(s);
    }

    @Test
    @DisplayName("Phase1-3：前置校验通过 + CAS 成功 → 进入执行中并注册等待回调")
    void executeStep_success_entersExecuting() {
        TaskStep s = step();
        when(positionService.getPosition("FROM")).thenReturn(pos("FROM", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS));
        when(positionService.getPosition("TO")).thenReturn(pos("TO", ZoneType.DOCK, PositionState.FREE));
        when(positionService.lockPosition(anyString(), any(), anyString())).thenReturn(true);

        executor.executeStep(s);

        assertThat(s.getStatus()).isEqualTo(StepStatus.EXECUTING);
        assertThat(s.getAgvCommandId()).isNotNull();
        verify(taskPlanStore).onStepExecuting(s);
    }

    @Test
    @DisplayName("重试：FAILED 步骤重置为 PENDING 并重新提交队列")
    void retryFailedStep_resubmits() {
        TaskStep s = step();
        s.setStatus(StepStatus.FAILED);
        s.setFailReason("网络异常");

        executor.retryFailedStep(s);

        assertThat(s.getStatus()).isEqualTo(StepStatus.PENDING);
        assertThat(s.getFailReason()).isNull();
        verify(taskPlanStore).onStepResetToPending(s);
        verify(agvTaskQueue).submit(StepType.LATENT, s);
    }

    @Test
    @DisplayName("重试：非 FAILED 状态被忽略，不提交队列")
    void retryFailedStep_notFailed_ignored() {
        TaskStep s = step();
        s.setStatus(StepStatus.EXECUTING);

        executor.retryFailedStep(s);

        verify(agvTaskQueue, never()).submit(any(), any());
    }

    @Test
    @DisplayName("取消：无执行中步骤时返回 no_step")
    void cancelExecutingStep_noStep() {
        assertThat(executor.cancelExecutingStep("NON_EXISTENT")).isEqualTo("no_step");
    }
}
