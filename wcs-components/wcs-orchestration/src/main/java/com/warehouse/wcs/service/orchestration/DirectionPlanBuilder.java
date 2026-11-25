package com.warehouse.wcs.service.orchestration;

/**
 * 方向化编排构建器 — 所有任务方向共用一个实现。
 *
 * <p>方向差异由 t_direction 元数据 + SceneConfig 流向规则/策略链描述，
 * 本接口只保留统一构建入口。</p>
 */
public interface DirectionPlanBuilder {

    /**
     * 构建任务计划。
     *
     * @return 编排成功返回任务计划；失败返回 null（失败原因经 OrchestrationFailureContext 可查）
     */
    TaskPlan build(DirectionPlanRequest request);
}
