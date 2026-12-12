package com.warehouse.wcs.kernel.port;

import com.warehouse.wcs.kernel.model.TaskStepRuntimeView;

import java.util.List;

/**
 * 步骤运行态端口：SIGNAL_WAIT deadline 与补偿标记的持久化边界。
 */
public interface TaskStepRuntimePort {

    TaskStepRuntimeView get(String stepId);

    TaskStepRuntimeView getOrCreate(String stepId);

    void update(String stepId, Long waitDeadline, String compStepId, String compStatus);

    void clearWaitDeadline(String stepId);

    List<TaskStepRuntimeView> findCompensating();
}
