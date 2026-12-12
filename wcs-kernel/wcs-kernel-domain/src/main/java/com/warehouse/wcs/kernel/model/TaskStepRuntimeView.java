package com.warehouse.wcs.kernel.model;

/**
 * 步骤运行态只读视图：替代领域层对 t_task_step_runtime 实体的直接依赖。
 */
public interface TaskStepRuntimeView {

    String getStepId();

    Long getWaitDeadline();

    String getCompStepId();

    String getCompStatus();
}
