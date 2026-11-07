package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.DirectionRegistry;
import org.springframework.stereotype.Component;

/**
 * 移库方向编排构建器 — 委托 {@link StrategyChainPlanner#buildMovePlan}。
 */
@Component
public class MoveDirectionPlanBuilder implements DirectionPlanBuilder {

    private final StrategyChainPlanner planner;

    public MoveDirectionPlanBuilder(StrategyChainPlanner planner) {
        this.planner = planner;
    }

    @Override
    public String direction() {
        return DirectionRegistry.MOVE;
    }

    @Override
    public TaskPlan build(DirectionPlanRequest request) {
        return planner.buildMovePlan(request.getTaskNo(), request.getFromCode(), request.getToCode());
    }
}
