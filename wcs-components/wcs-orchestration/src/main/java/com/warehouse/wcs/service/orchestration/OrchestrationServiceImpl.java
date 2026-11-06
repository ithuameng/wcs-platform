package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.OrchestrationTraceRecord;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStore;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 编排服务门面实现：组合编排器 / 计划存储 / 步骤执行器 / 追踪存储 / AGV 队列。
 *
 * <p>业务方注入 {@link OrchestrationService} 即可使用 WCS 核心调度能力。</p>
 */
@Component
public class OrchestrationServiceImpl implements OrchestrationService {

    private final TaskOrchestrator taskOrchestrator;
    private final TaskPlanStore taskPlanStore;
    private final StepExecutor stepExecutor;
    private final OrchestrationTraceStore traceStore;
    private final AgvTaskQueue agvTaskQueue;

    public OrchestrationServiceImpl(TaskOrchestrator taskOrchestrator,
                                    TaskPlanStore taskPlanStore,
                                    StepExecutor stepExecutor,
                                    OrchestrationTraceStore traceStore,
                                    AgvTaskQueue agvTaskQueue) {
        this.taskOrchestrator = taskOrchestrator;
        this.taskPlanStore = taskPlanStore;
        this.stepExecutor = stepExecutor;
        this.traceStore = traceStore;
        this.agvTaskQueue = agvTaskQueue;
    }

    // ==================== 任务编排 ====================

    @Override
    public TaskPlan buildInboundPlan(String taskNo, String bufferCode, String storageCode) {
        return taskOrchestrator.buildInboundPlan(taskNo, bufferCode, storageCode);
    }

    @Override
    public TaskPlan buildOutboundPlan(String taskNo, String storageCode, String targetBufferCode) {
        return taskOrchestrator.buildOutboundPlan(taskNo, storageCode, targetBufferCode);
    }

    @Override
    public TaskPlan buildReplenishPlan(String taskNo, String fromCode, String toInboundBuffer) {
        return taskOrchestrator.buildReplenishPlan(taskNo, fromCode, toInboundBuffer);
    }

    @Override
    public TaskPlan buildMovePlan(String taskNo, String fromStorageCode, String toStorageCode) {
        return taskOrchestrator.buildMovePlan(taskNo, fromStorageCode, toStorageCode);
    }

    @Override
    public TaskPlan tryVacateOutboundBuffer(String taskNo) {
        return taskOrchestrator.tryVacateOutboundBuffer(taskNo);
    }

    @Override
    public String preAllocateOutboundBuffer(String storageCode, String taskNo) {
        return taskOrchestrator.preAllocateOutboundBuffer(storageCode, taskNo);
    }

    @Override
    public String getLastFailureSummary() {
        return taskOrchestrator.getLastFailureSummary();
    }

    // ==================== 计划存储 ====================

    @Override
    public boolean savePlan(TaskPlan plan) {
        return taskPlanStore.savePlan(plan);
    }

    @Override
    public boolean exists(String taskNo) {
        return taskPlanStore.exists(taskNo);
    }

    @Override
    public TaskPlan getPlan(String taskNo) {
        return taskPlanStore.getPlan(taskNo);
    }

    @Override
    public void cancelPlan(String taskNo) {
        taskPlanStore.cancelPlan(taskNo);
    }

    // ==================== 步骤执行 ====================

    @Override
    public void submitStep(TaskStep step) {
        agvTaskQueue.submit(step.getVehicleClass(), step);
    }

    @Override
    public void executeStep(TaskStep step) {
        stepExecutor.executeStep(step);
    }

    @Override
    public void handleRcsCallback(String batchNumber, Integer status, Integer pickupCompleted) {
        stepExecutor.handleRcsCallback(batchNumber, status, pickupCompleted);
    }

    @Override
    public boolean isPickupCompleted(String stepId) {
        return stepExecutor.isPickupCompleted(stepId);
    }

    @Override
    public String cancelExecutingStep(String taskNo) {
        return stepExecutor.cancelExecutingStep(taskNo);
    }

    @Override
    public void retryFailedStep(TaskStep step) {
        stepExecutor.retryFailedStep(step);
    }

    // ==================== 编排追踪 ====================

    @Override
    public List<OrchestrationTraceRecord> recentTraces(int limit) {
        return traceStore.getRecent(limit);
    }

    @Override
    public List<OrchestrationTraceRecord> tracesByTaskNo(String taskNo) {
        return traceStore.getByTaskNo(taskNo);
    }
}
