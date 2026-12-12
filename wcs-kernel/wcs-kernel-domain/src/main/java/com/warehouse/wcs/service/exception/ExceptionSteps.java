package com.warehouse.wcs.service.exception;

import com.warehouse.wcs.kernel.model.ExceptionView;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.task.TaskPlanStorePort;

/**
 * 处置实现共用的步骤定位工具。
 */
final class ExceptionSteps {

    private ExceptionSteps() {
        // 工具类
    }

    /**
     * 按异常单上的 stepId 定位内存中的步骤。
     *
     * @throws IllegalStateException 步骤已不在内存（服务重启 / 任务已清理）
     */
    static TaskStep require(TaskPlanStorePort taskPlanStore, ExceptionView exception) {
        String stepId = exception != null ? exception.getStepId() : null;
        TaskStep step = stepId != null ? taskPlanStore.findStepByStepId(stepId) : null;
        if (step == null) {
            throw new IllegalStateException("步骤已不在内存中（服务重启或任务已清理），无法处置: " + stepId);
        }
        return step;
    }
}
