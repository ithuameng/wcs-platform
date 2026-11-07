package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.DirectionRegistry;
import org.springframework.stereotype.Component;

/**
 * 入库方向编排构建器 — 委托 {@link StrategyChainPlanner#buildInboundPlan}。
 */
@Component
public class InboundDirectionPlanBuilder implements DirectionPlanBuilder {

    private final StrategyChainPlanner planner;

    public InboundDirectionPlanBuilder(StrategyChainPlanner planner) {
        this.planner = planner;
    }

    @Override
    public String direction() {
        return DirectionRegistry.INBOUND;
    }

    @Override
    public TaskPlan build(DirectionPlanRequest request) {
        return planner.buildInboundPlan(request.getTaskNo(), request.getFromCode(), request.getToCode());
    }
}
