package com.warehouse.simulator.service.orchestration;

import com.warehouse.simulator.model.PositionState;
import com.warehouse.simulator.model.StepType;
import com.warehouse.simulator.model.TaskPlan;
import com.warehouse.simulator.model.ZoneType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 移库策略 — 搬运AGV单步直达
 *
 * 存储区 A（HAS_RACK_GOODS） → 存储区 B（FREE）
 * 单步 CARRY，无需潜伏AGV和接驳位。
 */
@Component
public class NormalMoveStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(NormalMoveStrategy.class);

    @Override
    public StrategyChainFactory.StrategyCapability getCapability() {
        return new StrategyChainFactory.StrategyCapability("NormalMoveStrategy", false, true, false, 1, "MOVE");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        // 源位必须是 STORAGE + HAS_RACK_GOODS
        // 目标位必须是 STORAGE + FREE
        if (ctx.getSourceZoneType() != null && ctx.getSourceZoneType() != ZoneType.STORAGE) {
            log.debug("[NormalMoveStrategy] 源位非存储区，跳过");
            ctx.addFailureReason("NormalMoveStrategy", "源位非存储区(当前=" + ctx.getSourceZoneType() + ")，仅支持STORAGE→STORAGE移库");
            return null;
        }

        String stepId = StepBuilder.generateStepId();
        String aisle = ctx.getPositionService().getAisleCode(ctx.getSourceCode());

        TaskPlan plan = new TaskPlan(ctx.getTaskNo());
        plan.setTaskType("移库");
        plan.setFromCode(ctx.getSourceCode());
        plan.setToCode(ctx.getTargetCode());

        plan.addStep(StepBuilder.buildStep(ctx.getPositionService(),
                stepId, ctx.getTaskNo(), 1, StepType.CARRY,
                ctx.getSourceCode(), ctx.getTargetCode(),
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId, StepType.CARRY,
                        ctx.getSourceCode(), ctx.getTargetCode()),
                aisle));

        log.info("[NormalMoveStrategy] 移库编排成功: {} → {} (1步，搬运AGV直达)",
                ctx.getSourceCode(), ctx.getTargetCode());
        return plan;
    }
}
