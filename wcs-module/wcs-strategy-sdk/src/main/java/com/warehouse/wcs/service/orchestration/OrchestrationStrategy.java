package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.strategy.sdk.StrategyCapability;

/**
 * 编排策略接口
 *
 * 每种任务场景（入库正常/含腾位、出库正常/含补空架、跨区补空架）
 * 实现为一个独立的策略类，符合开闭原则。
 *
 * 编排器（TaskOrchestrator）作为调度器，负责：
 *   1. 获取限流许可
 *   2. 前置校验 + 预锁源/目标位
 *   3. 选择合适的策略执行
 *   4. 失败时回滚预锁 + 释放许可
 *
 * <p>第三方策略开发：实现此接口并添加 {@link com.warehouse.wcs.strategy.sdk.StrategyMetadata} 注解，
 * 将 Jar 放入 plugins/ 目录即可被 {@link com.warehouse.wcs.strategy.sdk.StrategyPackRegistrar} 自动发现。
 */
public interface OrchestrationStrategy {

    /**
     * 构建任务计划。
     *
     * 调用时机：编排器已完成前置校验和源/目标位预锁，
     * 调用此方法进行资源查找和步骤链构建。
     *
     * @param ctx 编排上下文（含 positionService、taskNo、已预锁的源/目标位编码）
     * @return 构建好的 TaskPlan，或 null 表示编排失败
     */
    TaskPlan build(OrchestrationContext ctx);

    /**
     * 返回策略的能力声明（AGV 需求、步骤数、任务类型等）。
     * 默认返回 null，表示未声明能力（兼容旧代码）。
     * 实现类应重写此方法来声明自身能力，以便 StrategyChainFactory 动态发现，
     * 无需维护硬编码的 BUILTIN_CAPABILITIES 静态表。
     */
    default StrategyCapability getCapability() {
        return null;
    }
}
