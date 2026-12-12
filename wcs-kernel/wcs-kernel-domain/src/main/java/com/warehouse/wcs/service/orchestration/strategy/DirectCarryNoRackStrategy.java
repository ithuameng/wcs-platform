package com.warehouse.wcs.service.orchestration.strategy;

import com.warehouse.wcs.service.orchestration.StepBuilder;
import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.orchestration.*;
import com.warehouse.wcs.spi.PositionPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 直接搬运策略（无空架）
 *
 * 适用于无空架仓库：搬运AGV直接从源位搬货到目标位，
 * 源位搬走后变为 FREE（不留空架），目标位变为 HAS_RACK_GOODS。
 *
 * 入库: BUFFER(HAS_RACK_GOODS → FREE) → STORE(FREE → HAS_RACK_GOODS)
 * 出库: STORE(HAS_RACK_GOODS → FREE) → OUTBOUND_BUFFER(FREE → HAS_RACK_GOODS)
 */
@StrategyMetadata(
        displayName = "直运(无空架)",
        description = "搬运AGV直接运输，源位不留空架",
        group = "builtin"
)
@Component
public class DirectCarryNoRackStrategy implements OrchestrationStrategy {
    @Autowired
    private StepBuilder stepBuilder = StepBuilder.defaults();


    private static final Logger log = LoggerFactory.getLogger(DirectCarryNoRackStrategy.class);

    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability("DirectCarryNoRackStrategy", false, true, false, 1, "UNIVERSAL");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionPort ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String sourceCode = ctx.getSourceCode();
        PositionState sourceExpect = ctx.getSourceExpectState();
        String targetCode = ctx.getTargetCode();
        PositionState targetExpect = ctx.getTargetExpectState();
        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();

        log.info("[直接搬运-无空架] {} → {} (搬运AGV直达，不留空架)", sourceCode, targetCode);

        TaskPlan plan = new TaskPlan(taskNo);

        // 根据任务方向判断（配置驱动）
        Position sourcePos = ps.getPosition(sourceCode);
        ZoneType sourceZone = sourcePos != null ? sourcePos.getZoneType() : null;

        // 按实际区域流向判断，自定义方向（如 RETURN）也能正确分类
        boolean isInbound = ctx.isInboundFlow();
        if (ctx.getTaskDirection() == null) {
            isInbound = (sourceZone == ZoneType.INBOUND_BUFFER || sourceZone == ZoneType.OUTBOUND_BUFFER);
        }
        String taskType = StrategyTaskTypeLabel.of(
                ctx.getTaskTypeLabel(), "(直接搬运)", isInbound ? "入库" : "出库");

        plan.setFromCode(sourceCode);
        plan.setToCode(targetCode);

        PositionState sourceAfter;
        PositionState targetAfter;
        plan.setTaskType(taskType);
        if (isInbound) {
            // 入库类（含余料/退货回库）：缓存区 → 存储区，源位变 FREE（不留空架）
            sourceAfter = PositionState.FREE;
            targetAfter = PositionState.HAS_RACK_GOODS;
        } else {
            // 出库类：存储区 → 缓存区
            sourceAfter = PositionState.FREE;
            targetAfter = PositionState.HAS_RACK_GOODS;
        }

        // 单步: 搬运AGV从源到目标
        String stepId = StepBuilder.generateStepId();
        String aisle = ctx.getStorageAisleCode();
        plan.addStep(StepBuilder.buildStep(ps, stepId, taskNo, 1, StepType.CARRY,
                sourceCode, targetCode,
                sourceExpect, targetExpect,
                sourceAfter, targetAfter,
                stepBuilder.buildRequestData(stepId, StepType.CARRY,
                        sourceCode, targetCode),
                aisle));

        // 追踪
        if (trace != null) {
            trace.setSearchScope("直运无架（源=" + sourceCode + ", 目标=" + targetCode + ", 不留空架）");
            java.util.List<StrategyDecisionTrace.StepSummary> steps = new java.util.ArrayList<>();
            steps.add(new StrategyDecisionTrace.StepSummary(1, "CARRY", sourceCode, targetCode,
                    sourceExpect + "→" + sourceAfter, targetExpect + "→" + targetAfter));
            ctx.traceSuccess(steps);
        }

        return plan;
    }
}
