package com.warehouse.wcs.service.exception;

/**
 * 异常单步骤类型解析器（core 侧抽象）。
 *
 * <p>{@link ExceptionService} 处于 core，无法直接依赖 orchestration 的
 * {@code TaskPlanStore}；由上层模块注册本 Bean，把 stepId 解析为
 * {@code StepKind.name()}，供处置动作按步骤类型（kind）过滤可用性。</p>
 *
 * <p>解析不到（步骤不在内存/历史任务）返回 null——调用方按"不支持"处理。</p>
 */
@FunctionalInterface
public interface ExceptionStepKindResolver {

    /**
     * @param stepId 步骤 ID
     * @return StepKind 名称；解析不到返回 null
     */
    String kindOf(String stepId);
}
