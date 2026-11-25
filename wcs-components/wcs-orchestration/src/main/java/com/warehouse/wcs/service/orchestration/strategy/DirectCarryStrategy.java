package com.warehouse.wcs.service.orchestration.strategy;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.orchestration.*;
import com.warehouse.wcs.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 直运策略（单步搬运，不经过接驳位）
 *
 * 适用于配置了直运的巷道：搬运AGV直接从源位到目标位，
 * 无需潜伏AGV参与，也无需经过 DOCK 接驳位。
 *
 * 入库: 搬运AGV: BUFFER(HAS_RACK_GOODS → HAS_RACK) → STORE(FREE → HAS_RACK_GOODS)
 * 出库: 搬运AGV: STORE(HAS_RACK_GOODS → FREE) → OUTBOUND_BUFFER(HAS_RACK → HAS_RACK_GOODS)
 */
@StrategyMetadata(
        displayName = "直运",
        description = "搬运AGV单步直达，无需接驳位和潜伏AGV",
        group = "builtin"
)
@Component
public class DirectCarryStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(DirectCarryStrategy.class);

    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability("DirectCarryStrategy", false, true, false, 1, "UNIVERSAL");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionService ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String sourceCode = ctx.getSourceCode();
        PositionState sourceExpect = ctx.getSourceExpectState();
        String targetCode = ctx.getTargetCode();
        PositionState targetExpect = ctx.getTargetExpectState();
        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();

        log.info("[直运] {} → {} (搬运AGV直达，不经过接驳位)", sourceCode, targetCode);

        TaskPlan plan = new TaskPlan(taskNo);

        // 根据任务方向判断（配置驱动，不再硬编码 ZoneType）
        //   入库方向: 缓存区(HAS_RACK_GOODS → HAS_RACK) → STORE(FREE → HAS_RACK_GOODS)
        //   出库方向: STORE(HAS_RACK_GOODS → FREE) → 出库缓存区(HAS_RACK → HAS_RACK_GOODS)
        Position sourcePos = ps.getPosition(sourceCode);
        ZoneType sourceZone = sourcePos != null ? sourcePos.getZoneType() : null;

        // 按实际区域流向判断，自定义方向（如 RETURN）也能正确分类
        boolean isInbound = ctx.isInboundFlow();
        if (ctx.getTaskDirection() == null) {
            isInbound = (sourceZone == ZoneType.INBOUND_BUFFER || sourceZone == ZoneType.OUTBOUND_BUFFER);
        }
        String taskType = StrategyTaskTypeLabel.of(
                ctx.getTaskTypeLabel(), "(直运)", isInbound ? "入库" : "出库");

        plan.setFromCode(sourceCode);
        plan.setToCode(targetCode);

        PositionState sourceAfter;
        PositionState targetAfter;
        plan.setTaskType(taskType);
        if (isInbound) {
            // 入库类：缓存区 → 存储区，源位剩空架
            sourceAfter = PositionState.HAS_RACK;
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
                StepBuilder.buildRequestData(stepId, StepType.CARRY,
                        sourceCode, targetCode),
                aisle));

        // 追踪：直运策略无搜索过程，直接使用已锁定的源/目标位
        if (trace != null) {
            trace.setSearchScope("直运（无接驳位搜索，源=" + sourceCode + ", 目标=" + targetCode + "）");
            java.util.List<StrategyDecisionTrace.StepSummary> steps = new java.util.ArrayList<>();
            steps.add(new StrategyDecisionTrace.StepSummary(1, "CARRY", sourceCode, targetCode,
                    sourceExpect + "→" + sourceAfter, targetExpect + "→" + targetAfter));
            ctx.traceSuccess(steps);
        }

        return plan;
    }
}
