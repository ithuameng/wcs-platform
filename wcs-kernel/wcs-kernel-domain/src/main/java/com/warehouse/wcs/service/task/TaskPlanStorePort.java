package com.warehouse.wcs.service.task;

import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.model.TaskStep;

import java.util.Collection;
import java.util.List;

/**
 * 任务计划存储端口。领域层通过该接口读写任务与步骤状态。
 */
public interface TaskPlanStorePort {

    boolean savePlan(TaskPlan plan);

    List<TaskPlan> snapshotPlans();

    boolean exists(String taskNo);

    TaskPlan getPlan(String taskNo);

    Collection<TaskPlan> getAllPlans();

    TaskStep findStep(String stepId);

    TaskStep findStepByStepId(String stepId);

    void cancelPlan(String taskNo);

    void onStepExecuting(TaskStep step);

    void onStepDone(TaskStep step);

    void onStepFailed(TaskStep step);

    void onStepFailed(TaskStep step, boolean compensate);

    void onStepCompensated(TaskStep step);

    void onStepCancelled(TaskStep step);

    void onStepBlocked(TaskStep step);

    void onStepUnblocked(TaskStep step);

    void onStepSkipped(TaskStep step);

    void onStepSuspended(TaskStep step);

    void replaceStepId(TaskStep step, String newStepId);

    void onStepResetToPending(TaskStep step);

    void updatePlanCurrentStepIndex(String taskNo, int index);

    void onStepAgvStatusUpdate(TaskStep step);

    void persistStepPalletCode(TaskStep step);

    void persistPickupCompleted(TaskStep step);

    int countActivePlans();

    int countReplenishInFlight();
}
