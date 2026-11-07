package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.DirectionRegistry;
import org.springframework.stereotype.Component;

/**
 * 补空架方向编排构建器 — 委托 {@link StrategyChainPlanner#buildReplenishPlan}。
 */
@Component
public class ReplenishDirectionPlanBuilder implements DirectionPlanBuilder {

    private final StrategyChainPlanner planner;

    public ReplenishDirectionPlanBuilder(StrategyChainPlanner planner) {
        this.planner = planner;
    }

    @Override
    public String direction() {
        return DirectionRegistry.REPLENISH;
    }

    @Override
    public TaskPlan build(DirectionPlanRequest request) {
        return planner.buildReplenishPlan(request.getTaskNo(), request.getFromCode(), request.getToCode());
    }
}
