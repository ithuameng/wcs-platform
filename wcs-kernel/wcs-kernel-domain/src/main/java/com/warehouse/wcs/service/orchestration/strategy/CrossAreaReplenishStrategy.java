package com.warehouse.wcs.service.orchestration.strategy;

import com.warehouse.wcs.service.orchestration.StepBuilder;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.StrategyDecisionTrace;
import com.warehouse.wcs.service.orchestration.*;
import com.warehouse.wcs.spi.PositionPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 跨区补空架（1步）
 *
 * 从接驳区找空架搬到入库缓存区，单步潜伏AGV完成。
 *
 * Step1 潜伏AGV: DOCK(HAS_RACK → FREE) → INBOUND_BUFFER(FREE → HAS_RACK)
 */
@StrategyMetadata(
        displayName = "跨区补空架",
        description = "潜伏AGV从接驳区搬运空架到入库缓存区",
        group = "builtin"
)
@Component
public class CrossAreaReplenishStrategy implements OrchestrationStrategy {
    @Autowired
    private StepBuilder stepBuilder = StepBuilder.defaults();


    private static final Logger log = LoggerFactory.getLogger(CrossAreaReplenishStrategy.class);

    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability("CrossAreaReplenishStrategy", true, false, false, 1, "REPLENISH");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionPort ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String fromDock = ctx.getSourceCode();
        String toInboundBuffer = ctx.getTargetCode();
        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();

        log.info("{} → {}", fromDock, toInboundBuffer);

        // 期望状态由流向规则(REPLENISH.sourceExpect/targetExpect)控制，置空表示不校验
        PositionState sourceExpect = ctx.getSourceExpectState();
        PositionState targetExpect = ctx.getTargetExpectState();

        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType(StrategyTaskTypeLabel.of(ctx.getTaskTypeLabel(), "", "跨区补空架"));
        plan.setFromCode(fromDock);
        plan.setToCode(toInboundBuffer);

        // 单步：潜伏AGV: DOCK → INBOUND_BUFFER（补空架不涉及存储巷道）
        String stepId = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId, taskNo, 1, StepType.LATENT,
                fromDock, toInboundBuffer,
                sourceExpect, targetExpect,
                PositionState.FREE, PositionState.HAS_RACK,
                stepBuilder.buildRequestData(stepId, StepType.LATENT,
                        fromDock, toInboundBuffer,
                        null),
                null));

        // 追踪
        if (trace != null) {
            trace.setSearchScope("跨区补空架直达（源=" + fromDock + "(DOCK), 目标=" + toInboundBuffer + "(INBOUND_BUFFER)）");
            java.util.List<StrategyDecisionTrace.StepSummary> steps = new java.util.ArrayList<>();
            steps.add(new StrategyDecisionTrace.StepSummary(1, "LATENT", fromDock, toInboundBuffer,
                    StepBuilder.stateLabel(sourceExpect) + "→FREE", StepBuilder.stateLabel(targetExpect) + "→HAS_RACK"));
            ctx.traceSuccess(steps);
        }

        return plan;
    }
}
