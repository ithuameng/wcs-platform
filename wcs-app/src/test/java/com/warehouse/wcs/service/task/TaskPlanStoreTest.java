package com.warehouse.wcs.service.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.warehouse.wcs.entity.TaskPlanEntity;
import com.warehouse.wcs.entity.TaskStepEntity;
import com.warehouse.wcs.mapper.TaskPlanMapper;
import com.warehouse.wcs.mapper.TaskStepMapper;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.spi.TaskStatusNotifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import org.mockito.InOrder;

class TaskPlanStoreTest {

    private TaskPlanMapper planMapper;
    private TaskStepMapper stepMapper;
    private AgvTaskQueue agvQueue;
    private TaskStatusNotifier notifier;
    private TaskPlanStore store;

    @BeforeEach
    void setUp() {
        planMapper = mock(TaskPlanMapper.class);
        stepMapper = mock(TaskStepMapper.class);
        agvQueue = mock(AgvTaskQueue.class);
        notifier = mock(TaskStatusNotifier.class);
        store = new TaskPlanStore(planMapper, stepMapper, agvQueue);
        store.setTaskStatusNotifier(notifier);
    }

    // ==================== 启动恢复 Phase 1: recoverFromDb ====================

    @Test
    void recover_empty_noActivePlans() {
        when(planMapper.selectList(any())).thenReturn(new ArrayList<>());

        store.recoverFromDb();

        assertTrue(store.getAllPlans().isEmpty());
    }

    @Test
    void recover_executingWithCmdId_retainedAsExecuting() {
        TaskPlanEntity p = plan("R1", "INBOUND", "CREATED");
        when(planMapper.selectList(any())).thenReturn(Arrays.asList(p));
        TaskStepEntity s1 = step("R1", 1, "LATENT", "DONE", null);
        TaskStepEntity s2 = step("R1", 2, "CARRY", "EXECUTING", "CMD123");
        when(stepMapper.selectList(any())).thenReturn(Arrays.asList(s1, s2));

        store.recoverFromDb();

        TaskPlan plan = store.getPlan("R1");
        assertNotNull(plan);
        TaskStep cur = plan.getCurrentStep();
        assertEquals(2, cur.getStepNo());
        assertEquals(StepStatus.EXECUTING, cur.getStatus());
        assertEquals("CMD123", cur.getAgvCommandId());
        // 已下发指令的步骤不再写回 DB（保留 EXECUTING）
        verify(stepMapper, never()).updateById(any(TaskStepEntity.class));
    }

    @Test
    void recover_executingWithoutCmdId_resetToPendingAndPersist() {
        TaskPlanEntity p = plan("R1", "INBOUND", "CREATED");
        when(planMapper.selectList(any())).thenReturn(Arrays.asList(p));
        TaskStepEntity s1 = step("R1", 1, "LATENT", "DONE", null);
        TaskStepEntity s2 = step("R1", 2, "CARRY", "EXECUTING", null); // 无 AGV 指令
        when(stepMapper.selectList(any())).thenReturn(Arrays.asList(s1, s2));

        store.recoverFromDb();

        TaskPlan plan = store.getPlan("R1");
        assertNotNull(plan);
        TaskStep cur = plan.getCurrentStep();
        assertEquals(2, cur.getStepNo());
        assertEquals(StepStatus.PENDING, cur.getStatus());
        // 安全重试：重置 PENDING 的指令需写回 DB
        verify(stepMapper).updateById(any(TaskStepEntity.class));
    }

    @Test
    void recover_allStepsDone_markedDoneNotResumed() {
        TaskPlanEntity p = plan("R1", "INBOUND", "CREATED");
        when(planMapper.selectList(any())).thenReturn(Arrays.asList(p));
        TaskStepEntity s1 = step("R1", 1, "LATENT", "DONE", null);
        TaskStepEntity s2 = step("R1", 2, "CARRY", "DONE", null);
        when(stepMapper.selectList(any())).thenReturn(Arrays.asList(s1, s2));

        store.recoverFromDb();

        // 计划仍在内存以供展示，但所有步骤已完成，无待提交步骤
        TaskPlan plan = store.getPlan("R1");
        assertNotNull(plan);
        assertNull(plan.getCurrentStep());
    }

    @Test
    void recover_failedTask_loadedForDisplayOnly() {
        TaskPlanEntity p = plan("R1", "INBOUND", "FAILED");
        when(planMapper.selectList(any())).thenReturn(Arrays.asList(p));
        TaskStepEntity s1 = step("R1", 1, "LATENT", "DONE", null);
        TaskStepEntity s2 = step("R1", 2, "CARRY", "FAILED", null);
        when(stepMapper.selectList(any())).thenReturn(Arrays.asList(s1, s2));

        store.recoverFromDb();

        TaskPlan plan = store.getPlan("R1");
        assertNotNull(plan);
        TaskStep cur = plan.getCurrentStep();
        assertEquals(2, cur.getStepNo());
        assertEquals(StepStatus.FAILED, cur.getStatus());
        // FAILED 任务仅展示，不更新计划状态
        verify(planMapper, never()).updateById(any(TaskPlanEntity.class));
    }

    @Test
    void recover_singlePlanThrows_continuesOthers() {
        TaskPlanEntity ok = plan("OK1", "INBOUND", "CREATED");
        TaskPlanEntity bad = plan("BAD1", "INBOUND", "CREATED");
        when(planMapper.selectList(any())).thenReturn(Arrays.asList(ok, bad));

        TaskStepEntity okStep = step("OK1", 1, "LATENT", "DONE", null);
        // 第 1 次查询返回正常步骤，第 2 次（BAD1）抛异常，验证单任务失败不中断整体
        List<Object> responses = new ArrayList<>();
        responses.add(Arrays.asList(okStep));
        responses.add(new RuntimeException("db boom"));
        Iterator<Object> iter = responses.iterator();
        when(stepMapper.selectList(any())).thenAnswer(inv -> {
            Object o = iter.next();
            if (o instanceof List) return o;
            throw (RuntimeException) o;
        });

        store.recoverFromDb();

        assertNotNull(store.getPlan("OK1"));
        assertNull(store.getPlan("BAD1"));
    }

    // ==================== 启动恢复 Phase 2: resumeExecution ====================

    @Test
    void resume_executingStep_submittedToQueue() {
        TaskPlan plan = savePlan("R1", "INBOUND", 1);
        plan.getCurrentStep().setStatus(StepStatus.EXECUTING);
        plan.getCurrentStep().setAgvCommandId("CMD1");

        store.resumeExecution();

        verify(agvQueue, times(1)).submit(eq(StepType.LATENT), any(TaskStep.class));
    }

    @Test
    void resume_pendingStep_submittedToQueue() {
        savePlan("R1", "INBOUND", 1); // 步骤默认 PENDING

        store.resumeExecution();

        verify(agvQueue, times(1)).submit(eq(StepType.LATENT), any(TaskStep.class));
    }

    @Test
    void resume_nullCurrentStep_skipped() {
        TaskPlan plan = savePlan("R1", "INBOUND", 2);
        plan.getAllSteps().forEach(s -> s.setStatus(StepStatus.DONE));
        plan.advancePastStep(2); // 当前步骤为 null

        store.resumeExecution();

        verify(agvQueue, never()).submit(any(), any());
    }

    @Test
    void resume_executingSubmittedBeforePending() {
        TaskPlan a = savePlan("A", "INBOUND", 1);
        a.getCurrentStep().setStatus(StepStatus.EXECUTING);
        a.getCurrentStep().setAgvCommandId("c");
        TaskPlan b = savePlan("B", "INBOUND", 1); // PENDING

        store.resumeExecution();

        InOrder inOrder = inOrder(agvQueue);
        inOrder.verify(agvQueue).submit(eq(StepType.LATENT), argThat((TaskStep s) -> "A".equals(s.getTaskNo())));
        inOrder.verify(agvQueue).submit(eq(StepType.LATENT), argThat((TaskStep s) -> "B".equals(s.getTaskNo())));
    }

    @Test
    void resume_submitThrows_caughtAndContinues() {
        TaskPlan a = savePlan("A", "INBOUND", 1); // PENDING
        TaskPlan b = savePlan("B", "INBOUND", 1); // PENDING
        doThrow(new RuntimeException("queue down"))
                .when(agvQueue).submit(eq(StepType.LATENT), argThat((TaskStep s) -> "A".equals(s.getTaskNo())));

        // 不应抛出异常，B 仍应被提交
        store.resumeExecution();

        verify(agvQueue).submit(eq(StepType.LATENT), argThat((TaskStep s) -> "B".equals(s.getTaskNo())));
    }

    // ==================== savePlan ====================

    @Test
    void savePlan_null_returnsFalse() {
        assertFalse(store.savePlan(null));
        assertTrue(store.getAllPlans().isEmpty());
    }

    @Test
    void savePlan_persistFails_rollbackMemory() {
        doThrow(new RuntimeException("insert error")).when(planMapper).insert(any(TaskPlanEntity.class));
        TaskPlan p = buildPlan("S1", "INBOUND", 1);

        assertFalse(store.savePlan(p));
        assertNull(store.getPlan("S1"));
        verify(planMapper).insert(any(TaskPlanEntity.class));
    }

    // ==================== exists ====================

    @Test
    void exists_inMemory_returnsTrue() {
        when(planMapper.selectCount(any())).thenReturn(0L);
        savePlan("E1", "INBOUND", 1);

        assertTrue(store.exists("E1"));
        assertFalse(store.exists("NOPE"));
    }

    @Test
    void exists_notInMemory_dbHas_returnsTrue() {
        when(planMapper.selectCount(any())).thenReturn(1L);

        assertTrue(store.exists("DB1"));
    }

    @Test
    void exists_dbFails_returnsFalse() {
        when(planMapper.selectCount(any())).thenThrow(new RuntimeException("db error"));

        assertFalse(store.exists("DBX"));
    }

    // ==================== cancelPlan ====================

    @Test
    void cancelPlan_notExist_noop() {
        store.cancelPlan("X");

        verify(planMapper, never()).update(any(), any());
        verify(stepMapper, never()).update(any(), any());
    }

    @Test
    void cancelPlan_success_removesFromMemory() {
        savePlan("C1", "INBOUND", 1);

        store.cancelPlan("C1");

        verify(planMapper).update(any(), any());
        verify(stepMapper).update(any(), any());
        assertNull(store.getPlan("C1"));
    }

    @Test
    void cancelPlan_dbFails_rollbackMemory() {
        savePlan("C1", "INBOUND", 1);
        doThrow(new RuntimeException("db error")).when(planMapper).update(any(), any());

        store.cancelPlan("C1");

        // DB 失败需回滚内存，任务仍可被查到
        assertNotNull(store.getPlan("C1"));
    }

    // ==================== countReplenishInFlight ====================

    @Test
    void countReplenish_memoryCountsActive() {
        when(planMapper.selectCount(any())).thenReturn(0L);
        savePlan("REP1", "跨区补空架", 1); // 当前步骤 PENDING（非 DONE）

        assertEquals(1, store.countReplenishInFlight());
    }

    @Test
    void countReplenish_dbMaxWins() {
        when(planMapper.selectCount(any())).thenReturn(3L);

        assertEquals(3, store.countReplenishInFlight());
    }

    @Test
    void countReplenish_memoryAndDbTakeMax() {
        when(planMapper.selectCount(any())).thenReturn(5L);
        savePlan("REP1", "跨区补空架", 1); // 内存 +1，db 5 → max = 5

        assertEquals(5, store.countReplenishInFlight());
    }

    // ==================== helpers ====================

    private TaskPlanEntity plan(String taskNo, String type, String status) {
        TaskPlanEntity e = new TaskPlanEntity();
        e.setTaskNo(taskNo);
        e.setTaskType(type);
        e.setStatus(status);
        e.setTotalSteps(2);
        return e;
    }

    private TaskStepEntity step(String taskNo, int stepNo, String stepType, String status, String cmdId) {
        TaskStepEntity e = new TaskStepEntity();
        e.setStepId("STEP_" + taskNo + "_" + stepNo);
        e.setTaskNo(taskNo);
        e.setStepNo(stepNo);
        e.setStepType(stepType);
        e.setStatus(status);
        e.setAgvCommandId(cmdId);
        return e;
    }

    private TaskPlan buildPlan(String taskNo, String type, int n) {
        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType(type);
        for (int i = 1; i <= n; i++) {
            plan.addStep(new TaskStep(taskNo, i, StepType.LATENT,
                    "F" + i, "T" + i, null, null, null, null, "req", null));
        }
        return plan;
    }

    private TaskPlan savePlan(String taskNo, String type, int n) {
        TaskPlan plan = buildPlan(taskNo, type, n);
        assertTrue(store.savePlan(plan));
        return plan;
    }
}
