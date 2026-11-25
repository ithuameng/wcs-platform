package com.warehouse.wcs.service.orchestration.strategy;

import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.StrategyDecisionTrace;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.orchestration.*;
import com.warehouse.wcs.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 纯潜伏AGV入库策略（1步）
 *
 * 适用场景：仅使用潜伏AGV，无搬运AGV。
 * 潜伏AGV直接从入库缓存区顶升货物送到存储区。
 *
 * Step1 潜伏AGV: INBOUND_BUFFER(HAS_RACK_GOODS → FREE) → STORAGE(FREE → HAS_RACK_GOODS)
 *
 * 注意：潜伏AGV原本只能"顶空架"（源位HAS_RACK），但纯潜伏场景下扩展了能力，
 *       允许潜伏AGV直接顶升货架+货物到存储位。
 */
@StrategyMetadata(
        displayName = "纯潜伏入库",
        description = "仅潜伏AGV直接入库，无需搬运AGV和接驳位",
        group = "builtin"
)
@Component
public class LatentOnlyInboundStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(LatentOnlyInboundStrategy.class);

    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability("LatentOnlyInboundStrategy", true, false, false, 1, "INBOUND");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionService ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String bufferCode = ctx.getSourceCode();
        String storageCode = ctx.getTargetCode();
        String storageAisle = ctx.getStorageAisleCode();
        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();

        log.info("[纯潜伏-入库] {} → {} (潜伏AGV直达存储区)", bufferCode, storageCode);

        TaskPlan plan = new TaskPlan(taskNo);
        ZoneType sourceZone = ctx.getSourceZoneType();
        String defaultLabel = sourceZone == ZoneType.OUTBOUND_BUFFER ? "余料回库" : "入库";
        plan.setTaskType(StrategyTaskTypeLabel.of(ctx.getTaskTypeLabel(), "(纯潜伏)", defaultLabel));
        plan.setFromCode(bufferCode);
        plan.setToCode(storageCode);

        // 期望状态由流向规则控制（置空表示不校验）
        PositionState sourceExpect = ctx.getSourceExpectState();
        PositionState targetExpect = ctx.getTargetExpectState();

        // 单步：潜伏AGV从缓存区到存储区
        String stepId = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId, taskNo, 1, StepType.LATENT,
                bufferCode, storageCode,
                sourceExpect, targetExpect,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId, StepType.LATENT, bufferCode, storageCode),
                storageAisle));

        // 追踪
        if (trace != null) {
            trace.setSearchScope("纯潜伏直达（源=" + bufferCode + ", 目标=" + storageCode + ", 巷道=" + storageAisle + "）");
            java.util.List<StrategyDecisionTrace.StepSummary> steps = new java.util.ArrayList<>();
            steps.add(new StrategyDecisionTrace.StepSummary(1, "LATENT", bufferCode, storageCode,
                    StepBuilder.stateLabel(sourceExpect) + "→FREE", StepBuilder.stateLabel(targetExpect) + "→HAS_RACK_GOODS"));
            ctx.traceSuccess(steps);
        }

        return plan;
    }
}
