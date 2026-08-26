package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.config.spi.AisleDockProvider;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.strategy.sdk.StrategyCapability;
import com.warehouse.wcs.strategy.sdk.StrategyMetadata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 固定支架出库（2步）
 *
 * 场景：接驳区放置固定支架（常驻不动），搬运AGV先把货搬到固定支架上，潜伏AGV直接把货搬走（支架留位）。
 *
 * 前提：源仓储位所在巷道有 HAS_RACK 接驳位（固定支架常驻）
 *
 * Step1 搬运AGV: STORE(HAS_RACK_GOODS → FREE) → DOCK(HAS_RACK → HAS_RACK_GOODS)
 * Step2 潜伏AGV: DOCK(HAS_RACK_GOODS → HAS_RACK) → OUTBOUND_BUFFER(FREE → HAS_RACK_GOODS)
 *
 * 与 NormalOutboundStrategy 的差异：Step2 潜伏AGV取货后接驳位回到 HAS_RACK（支架留位），而非 FREE。
 * 接驳位查找逻辑（排级/巷道级/同排）与 NormalOutboundStrategy 保持一致。
 */
@StrategyMetadata(
        displayName = "固定支架出库",
        description = "搬运AGV放货至固定支架，潜伏AGV直接搬走（支架常驻不动）",
        group = "builtin"
)
@Component
public class FixedDockOutboundStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(FixedDockOutboundStrategy.class);

    private final AisleDockProvider aisleDockConfigService;

    public FixedDockOutboundStrategy(AisleDockProvider aisleDockConfigService) {
        this.aisleDockConfigService = aisleDockConfigService;
    }

    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability("FixedDockOutboundStrategy", true, true, true, 2, "OUTBOUND");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionService ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String storageCode = ctx.getSourceCode();
        String targetBufferCode = ctx.getTargetCode();
        String storageAisle = ctx.getStorageAisleCode();
        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();

        // 检查是否配置了出库指定接驳位（固定支架模型：查找 HAS_RACK 空支架）
        AisleDockConfig aisleConfig = aisleDockConfigService.getByAisle(storageAisle);
        Integer storageRowNo = ctx.getStorageRowNo();
        Position dock;

        if (aisleConfig.hasRowLevelConfig()) {
            // ========== 排级模式：只看源存储位所在排的接驳位（不可跨排） ==========
            java.util.Set<String> designatedCodes = aisleConfig.getOutboundDockCodesForRow(storageRowNo);
            if (designatedCodes != null && !designatedCodes.isEmpty()) {
                // 该排配置了指定接驳位，仅在指定编码中查找 HAS_RACK
                if (trace != null) {
                    trace.setSearchScope("排级指定接驳位(排=" + storageRowNo + "): " + designatedCodes
                            + ", 巷道=" + storageAisle + ", 期望状态=HAS_RACK");
                }
                dock = ps.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.HAS_RACK,
                        taskNo, designatedCodes);
                if (dock == null) {
                    if (trace != null) {
                        for (String code : designatedCodes) {
                            Position p = ps.getPosition(code);
                            if (p != null) {
                                trace.addCandidate(StrategyDecisionTrace.CandidatePosition.rejected(
                                        code, p.getAisleCode(), p.getRowNo(),
                                        "DOCK", p.getState().name(),
                                        "状态≠HAS_RACK(当前=" + p.getState().getDesc() + ")", "排级指定列表"));
                            }
                        }
                        trace.setFailureReason("排级指定接驳位无HAS_RACK固定支架");
                        trace.setFailureDetail("排=" + storageRowNo + " " + designatedCodes);
                    }
                    ctx.addFailureReason("FixedDockOutboundStrategy",
                            "巷道 " + storageAisle + " 排 " + storageRowNo
                                    + " 指定出库接驳位 " + designatedCodes + " 无 HAS_RACK 固定支架可用");
                    return null;
                }
                if (trace != null) {
                    trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                            dock.getPositionCode(), dock.getAisleCode(), dock.getRowNo(),
                            "DOCK", "HAS_RACK", "排级指定列表(排=" + storageRowNo + ")"));
                }
            } else {
                // 该排未配置指定接驳位，仅从同排查找（不可跨排）
                if (trace != null) {
                    trace.setSearchScope("排级模式: 巷道=" + storageAisle + ", 仅同排=" + storageRowNo
                            + ", 不可跨排, 期望状态=HAS_RACK");
                }
                dock = ps.findAndLockExactRow(ZoneType.DOCK, PositionState.HAS_RACK,
                        taskNo, storageAisle, storageRowNo);
                if (dock == null) {
                    if (trace != null) {
                        trace.setFailureReason("同排无HAS_RACK固定支架");
                        trace.setFailureDetail("巷道=" + storageAisle + ", 仅搜索排=" + storageRowNo + ", 不跨排降级");
                    }
                    ctx.addFailureReason("FixedDockOutboundStrategy",
                            "巷道 " + storageAisle + " 排 " + storageRowNo + " 无 HAS_RACK 固定支架可用（排级模式：不可跨排）");
                    return null;
                }
                if (trace != null) {
                    trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                            dock.getPositionCode(), dock.getAisleCode(), dock.getRowNo(),
                            "DOCK", "HAS_RACK", "同排=" + storageRowNo));
                }
            }
        } else if (aisleConfig.isOutboundActive()) {
            // ========== 巷道级模式：原有逻辑（巷道级指定接驳位） ==========
            java.util.Set<String> designatedCodes = aisleConfig.getOutboundDockCodes();
            if (trace != null) {
                trace.setSearchScope("指定接驳位: " + designatedCodes + ", 巷道=" + storageAisle + ", 期望状态=HAS_RACK");
            }
            dock = ps.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.HAS_RACK,
                    taskNo, designatedCodes);
            if (dock == null) {
                if (trace != null) {
                    for (String code : designatedCodes) {
                        Position p = ps.getPosition(code);
                        if (p != null) {
                            trace.addCandidate(StrategyDecisionTrace.CandidatePosition.rejected(
                                    code, p.getAisleCode(), p.getRowNo(),
                                    "DOCK", p.getState().name(),
                                    "状态≠HAS_RACK(当前=" + p.getState().getDesc() + ")", "指定列表"));
                        }
                    }
                    trace.setFailureReason("指定接驳位无HAS_RACK固定支架");
                    trace.setFailureDetail(designatedCodes.toString());
                }
                ctx.addFailureReason("FixedDockOutboundStrategy",
                        "巷道 " + storageAisle + " 指定出库接驳位 " + designatedCodes + " 无 HAS_RACK 固定支架可用");
                return null;
            }
            if (trace != null) {
                trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                        dock.getPositionCode(), dock.getAisleCode(), dock.getRowNo(),
                        "DOCK", "HAS_RACK", "指定列表"));
            }
        } else {
            // ========== 无任何配置：仅同排查找，不可跨排 → 找不到则编排失败（由蓄单池重试兜底） ==========
            if (trace != null) {
                trace.setSearchScope("巷道=" + storageAisle + ", 仅同排=" + storageRowNo
                        + ", 不可跨排, 期望状态=HAS_RACK");
            }
            dock = ps.findAndLockExactRow(ZoneType.DOCK, PositionState.HAS_RACK, taskNo, storageAisle, storageRowNo);
            if (dock == null) {
                if (trace != null) {
                    trace.setFailureReason("同排无HAS_RACK固定支架");
                    trace.setFailureDetail("巷道=" + storageAisle + ", 仅搜索排=" + storageRowNo + ", 不跨排降级");
                }
                ctx.addFailureReason("FixedDockOutboundStrategy",
                        "巷道 " + storageAisle + " 排 " + storageRowNo + " 无 HAS_RACK 固定支架可用（不可跨排）");
                return null;
            }
            if (trace != null) {
                trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                        dock.getPositionCode(), dock.getAisleCode(), dock.getRowNo(),
                        "DOCK", "HAS_RACK", "同排=" + storageRowNo));
            }
        }

        log.info("锁定HAS_RACK固定支架 {} (巷道={}), 源存储位 {} (巷道={})",
                dock.getPositionCode(), dock.getAisleCode(), storageCode, storageAisle);

        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType("出库");
        plan.setFromCode(storageCode);
        plan.setToCode(targetBufferCode);

        // 期望状态由流向规则(OUTBOUND.sourceExpect/targetExpect)控制，置空表示不校验
        // DOCK 中间接驳位期望状态为策略内部逻辑
        PositionState sourceExpect = ctx.getSourceExpectState();
        PositionState targetExpect = ctx.getTargetExpectState();

        // Step1: 搬运AGV: STORE → DOCK（货放到固定支架上）
        String stepId1 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId1, taskNo, 1, StepType.CARRY,
                storageCode, dock.getPositionCode(),
                sourceExpect, PositionState.HAS_RACK,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId1, StepType.CARRY,
                        storageCode, dock.getPositionCode()),
                storageAisle));

        // Step2: 潜伏AGV: DOCK → BUFFER（只搬货，固定支架留位 → HAS_RACK）
        String stepId2 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId2, taskNo, 2, StepType.LATENT,
                dock.getPositionCode(), targetBufferCode,
                PositionState.HAS_RACK_GOODS, targetExpect,
                PositionState.HAS_RACK, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId2, StepType.LATENT,
                        dock.getPositionCode(), targetBufferCode),
                storageAisle));

        if (trace != null) {
            java.util.List<StrategyDecisionTrace.StepSummary> steps = new java.util.ArrayList<>();
            steps.add(new StrategyDecisionTrace.StepSummary(1, "CARRY", storageCode, dock.getPositionCode(),
                    StepBuilder.stateLabel(sourceExpect) + "→FREE", "HAS_RACK→HAS_RACK_GOODS"));
            steps.add(new StrategyDecisionTrace.StepSummary(2, "LATENT", dock.getPositionCode(), targetBufferCode,
                    "HAS_RACK_GOODS→HAS_RACK", StepBuilder.stateLabel(targetExpect) + "→HAS_RACK_GOODS"));
            ctx.traceSuccess(steps);
        }

        return plan;
    }
}
