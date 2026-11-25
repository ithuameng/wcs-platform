package com.warehouse.wcs.service.orchestration;

import org.springframework.stereotype.Component;

/**
 * 通用方向计划构建器 — 替代原四方向专属 builder。
 */
@Component
public class GenericDirectionPlanBuilder implements DirectionPlanBuilder {

    private final StrategyChainPlanner planner;

    public GenericDirectionPlanBuilder(StrategyChainPlanner planner) {
        this.planner = planner;
    }

    @Override
    public TaskPlan build(DirectionPlanRequest request) {
        return planner.buildPlanByDirection(request.getDirectionCode(),
                request.getTaskNo(), request.getFromCode(), request.getToCode());
    }
}
