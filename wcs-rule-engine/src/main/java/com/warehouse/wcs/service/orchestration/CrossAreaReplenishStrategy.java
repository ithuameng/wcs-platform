package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 跨区补空架（1步）
 *
 * 从接驳区找空架搬到入库缓存区，单步潜伏AGV完成。
 *
 * Step1 潜伏AGV: DOCK(HAS_RACK → FREE) → INBOUND_BUFFER(FREE → HAS_RACK)
 */
@Component
public class CrossAreaReplenishStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(CrossAreaReplenishStrategy.class);

    @Override
    public StrategyChainFactory.StrategyCapability getCapability() {
        return new StrategyChainFactory.StrategyCapability("CrossAreaReplenishStrategy", true, false, false, 1, "REPLENISH");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionService ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String fromDock = ctx.getSourceCode();
        String toInboundBuffer = ctx.getTargetCode();

        log.info("{} → {}", fromDock, toInboundBuffer);

        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType("跨区补空架");
        plan.setFromCode(fromDock);
        plan.setToCode(toInboundBuffer);

        // 单步：潜伏AGV: DOCK(HAS_RACK) → INBOUND_BUFFER(FREE)（补空架不涉及存储巷道）
        String stepId = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId, taskNo, 1, StepType.LATENT,
                fromDock, toInboundBuffer,
                PositionState.HAS_RACK, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK,
                StepBuilder.buildRequestData(stepId, StepType.LATENT,
                        fromDock, toInboundBuffer),
                null));

        return plan;
    }
}
