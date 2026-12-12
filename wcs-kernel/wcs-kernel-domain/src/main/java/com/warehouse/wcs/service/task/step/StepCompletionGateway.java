package com.warehouse.wcs.service.task.step;

import com.warehouse.wcs.model.TaskStep;

/**
 * 步骤完成出口——StepRuntime 对执行器外壳的唯一依赖面。
 *
 * <p>由 {@link com.warehouse.wcs.service.task.StepExecutor} 实现。
 * 车辆释放、失败补偿锁、步骤推进（advancePastStep/下一步投递/WMS 回调）等横切逻辑
 * 全部收敛在外壳内，runtime 只通过本接口声明意图，不直接触碰外壳内部状态
 * （pendingSteps / recoverySteps / fromReleasedSteps 等）。</p>
 */
public interface StepCompletionGateway {

    /** 注册等待外部异步回调（key=stepId/batchNumber，RCS 回调按此匹配） */
    void registerPendingCallback(String batchNumber, TaskStep step);

    /**
     * 启动失败（同步责任链中断等）：仅释放车辆资源，不改变步骤状态——
     * 与老路径责任链 return false 分支行为一致（状态由各 Handler 自行落库）。
     */
    void releaseVehicle(TaskStep step);

    /** 步骤失败：统一失败链路（置 FAILED + 持久化 + 释放车辆 + 失败补偿锁） */
    void failStep(TaskStep step, String reason);

    /**
     * 步骤完成（非车辆类 kind 的出口）：置 DONE + 推进下一步/结束任务。
     * 车辆搬运类步骤不走此出口（其完成由 RCS 回调驱动，经外壳 handleRcsCallback 的
     * 完整幂等链路处理）。
     */
    void complete(TaskStep step);
}
