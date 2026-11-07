package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.DirectionRegistry;
import org.springframework.stereotype.Component;

/**
 * 出库方向编排构建器 — 委托 {@link StrategyChainPlanner#buildOutboundPlan}。
 *
 * <p>toCode 为空时由 OutboundTargetAllocator 自动分配目标缓存位。</p>
 */
@Component
public class OutboundDirectionPlanBuilder implements DirectionPlanBuilder {

    private final StrategyChainPlanner planner;

    public OutboundDirectionPlanBuilder(StrategyChainPlanner planner) {
        this.planner = planner;
    }

    @Override
    public String direction() {
        return DirectionRegistry.OUTBOUND;
    }

    @Override
    public TaskPlan build(DirectionPlanRequest request) {
        return planner.buildOutboundPlan(request.getTaskNo(), request.getFromCode(), request.getToCode());
    }
}
