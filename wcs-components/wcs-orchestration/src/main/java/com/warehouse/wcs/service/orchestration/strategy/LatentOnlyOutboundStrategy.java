package com.warehouse.wcs.service.orchestration.strategy;

import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.StrategyDecisionTrace;
import com.warehouse.wcs.service.orchestration.*;
import com.warehouse.wcs.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 纯潜伏AGV出库策略（1步）
 *
 * 适用场景：仅使用潜伏AGV，无搬运AGV。
 * 潜伏AGV直接从存储区顶升货物送到出库缓存区。
 *
 * Step1 潜伏AGV: STORAGE(HAS_RACK_GOODS → FREE) → OUTBOUND_BUFFER(FREE → HAS_RACK_GOODS)
 */
@StrategyMetadata(
        displayName = "纯潜伏出库",
        description = "仅潜伏AGV直接出库，无需搬运AGV和接驳位",
        group = "builtin"
)
@Component
public class LatentOnlyOutboundStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(LatentOnlyOutboundStrategy.class);

    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability("LatentOnlyOutboundStrategy", true, false, false, 1, "OUTBOUND");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionService ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String storageCode = ctx.getSourceCode();
        String targetBufferCode = ctx.getTargetCode();
        String storageAisle = ctx.getStorageAisleCode();
        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();

        log.info("[纯潜伏-出库] {} → {} (潜伏AGV直达缓存区)", storageCode, targetBufferCode);

        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType(StrategyTaskTypeLabel.of(ctx.getTaskTypeLabel(), "(纯潜伏)", "出库"));
        plan.setFromCode(storageCode);
        plan.setToCode(targetBufferCode);

        // 期望状态由流向规则控制（置空表示不校验）
        PositionState sourceExpect = ctx.getSourceExpectState();
        PositionState targetExpect = ctx.getTargetExpectState();

        // 单步：潜伏AGV从存储区到出库缓存区
        String stepId = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId, taskNo, 1, StepType.LATENT,
                storageCode, targetBufferCode,
                sourceExpect, targetExpect,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId, StepType.LATENT, storageCode, targetBufferCode),
                storageAisle));

        // 追踪
        if (trace != null) {
            trace.setSearchScope("纯潜伏直达（源=" + storageCode + ", 目标=" + targetBufferCode + ", 巷道=" + storageAisle + "）");
            java.util.List<StrategyDecisionTrace.StepSummary> steps = new java.util.ArrayList<>();
            steps.add(new StrategyDecisionTrace.StepSummary(1, "LATENT", storageCode, targetBufferCode,
                    StepBuilder.stateLabel(sourceExpect) + "→FREE", StepBuilder.stateLabel(targetExpect) + "→HAS_RACK_GOODS"));
            ctx.traceSuccess(steps);
        }

        return plan;
    }
}
