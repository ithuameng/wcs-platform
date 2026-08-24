package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.spi.RackModeProvider;
import com.warehouse.wcs.strategy.sdk.StrategyCapability;
import com.warehouse.wcs.strategy.sdk.StrategyMetadata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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

    /** 空架模式提供者（可选，无空架场景下由 SceneRouter 注入） */
    @Autowired(required = false)
    private RackModeProvider rackModeProvider;

    /** 当前是否处于无空架模式 */
    private boolean isNoRackMode() {
        return rackModeProvider != null && rackModeProvider.isNoRackMode();
    }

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

        // 使用 OrchestrationContext 的 taskDirection 判断方向
        boolean isInbound = ctx.isInboundDirection();
        // 兜底：如果没有 taskDirection，回退到 ZoneType 判断（兼容旧版）
        if (ctx.getTaskDirection() == null) {
            isInbound = (sourceZone == ZoneType.INBOUND_BUFFER || sourceZone == ZoneType.OUTBOUND_BUFFER);
        }

        plan.setFromCode(sourceCode);
        plan.setToCode(targetCode);

        PositionState sourceAfter;
        PositionState targetAfter;
        if (isInbound) {
            // 入库：
            //   有空架：缓存区(HAS_RACK_GOODS → HAS_RACK) → STORE(FREE → HAS_RACK_GOODS)
            //   无空架：缓存区(HAS_RACK_GOODS → FREE) → STORE(FREE → HAS_RACK_GOODS)
            String label = ctx.getTaskTypeLabel();
            plan.setTaskType(label != null ? label + "(直运)" : "入库(直运)");
            sourceAfter = isNoRackMode() ? PositionState.FREE : PositionState.HAS_RACK;
            targetAfter = PositionState.HAS_RACK_GOODS;
        } else {
            // 出库：
            //   有空架：STORE(HAS_RACK_GOODS → FREE) → 出库缓存区(HAS_RACK → HAS_RACK_GOODS)
            //   无空架：STORE(HAS_RACK_GOODS → FREE) → 出库缓存区(FREE → HAS_RACK_GOODS)
            //   targetAfter 始终为 HAS_RACK_GOODS（货物放到目标位），
            //   targetExpect（前置条件）由 TaskFlowRules 配置决定
            plan.setTaskType("出库(直运)");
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
