package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.DirectionRegistry;

/**
 * 方向化编排构建器（SPI） — 方向注册表的编排侧扩展点。
 *
 * <p>每个任务方向提供一个实现（Spring Bean 自动注册进
 * {@link DirectionPlanBuilderRegistry}），内部委托具体编排器完成
 * "场景校验 → 流向规则 → 策略链 → 预锁 → 策略尝试 → 回滚" 的完整编排。</p>
 *
 * <p>新增方向 = {@link DirectionRegistry#register} 注册方向元数据
 * + 实现本接口，其余分发点（WMS 判定、建单入口、蓄单池编排、流向规则查表）
 * 零改动。</p>
 */
public interface DirectionPlanBuilder {

    /** 该构建器负责的方向编码（须已在 {@link DirectionRegistry} 注册） */
    String direction();

    /**
     * 构建该方向的任务计划。
     *
     * @return 编排成功返回任务计划；失败返回 null（失败原因经 OrchestrationFailureContext 可查）
     * @throws IllegalArgumentException 方向未注册或构建器无法处理该请求时
     */
    TaskPlan build(DirectionPlanRequest request);
}
