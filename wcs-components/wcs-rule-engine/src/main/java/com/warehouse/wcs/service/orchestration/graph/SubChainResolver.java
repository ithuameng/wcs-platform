package com.warehouse.wcs.service.orchestration.graph;

import cn.hutool.json.JSONObject;

/**
 * 子流程解析器 —— 为 {@link PlanGraphCompiler} 的 {@code SUB_CHAIN} 节点解析被引用的策略图定义。
 *
 * <p>由 {@code StrategyChainFactory} 在创建图策略时注入（按策略名优先、图编码兜底，
 * 只解析启用中的图）。返回 null 表示该子流程不存在或未启用，编译期会报错并让位给下一条策略。</p>
 */
@FunctionalInterface
public interface SubChainResolver {

    /**
     * 按策略名或图编码解析启用中的策略图定义。
     *
     * @param strategyNameOrGraphCode 子流程节点引用的策略名或图编码
     * @return 图定义 JSON（PlanGraphDefinition）；未命中返回 null
     */
    JSONObject resolve(String strategyNameOrGraphCode);
}
