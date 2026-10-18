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
 * 入库正常路径（2步）
 *
 * 前提：目标仓储位所在巷道有 FREE 接驳位（巷道一致）
 *
 * Step1 潜伏AGV: INBOUND_BUFFER(HAS_RACK_GOODS → FREE) → DOCK(FREE → HAS_RACK_GOODS)
 * Step2 搬运AGV: DOCK(HAS_RACK_GOODS → HAS_RACK) → STORE(FREE → HAS_RACK_GOODS)
 */
@StrategyMetadata(
        displayName = "标准入库",
        description = "潜伏AGV搬运至接驳位，搬运AGV转运至存储位",
        group = "builtin"
)
@Component
public class NormalInboundStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(NormalInboundStrategy.class);

    private final AisleDockProvider aisleDockConfigService;

    public NormalInboundStrategy(AisleDockProvider aisleDockConfigService) {
        this.aisleDockConfigService = aisleDockConfigService;
    }

    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability("NormalInboundStrategy", true, true, true, 2, "INBOUND");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionService ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String bufferCode = ctx.getSourceCode();
        String storageCode = ctx.getTargetCode();
        String storageAisle = ctx.getStorageAisleCode();
        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();

        // 检查是否配置了入库指定接驳位
        AisleDockConfig aisleConfig = aisleDockConfigService.getByAisle(storageAisle);
        Integer storageRowNo = ctx.getStorageRowNo();
        Position dock;

        if (aisleConfig.hasRowLevelConfig()) {
            // ========== 排级模式：只看目标存储位所在排的接驳位（不可跨排） ==========
            java.util.Set<String> designatedCodes = aisleConfig.getInboundDockCodesForRow(storageRowNo);
            if (designatedCodes != null && !designatedCodes.isEmpty()) {
                // 该排配置了指定接驳位，仅在指定编码中查找
                if (trace != null) {
                    trace.setSearchScope("排级指定接驳位(排=" + storageRowNo + "): " + designatedCodes
                            + ", 巷道=" + storageAisle + ", 期望状态=FREE");
                }
                dock = ps.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.FREE,
                        taskNo, designatedCodes);
                if (dock == null) {
                    if (trace != null) {
                        for (String code : designatedCodes) {
                            Position p = ps.getPosition(code);
                            if (p != null) {
                                trace.addCandidate(StrategyDecisionTrace.CandidatePosition.rejected(
                                        code, p.getAisleCode(), p.getRowNo(),
                                        "DOCK", p.getState().name(),
                                        "状态≠FREE(当前=" + p.getState().getDesc() + ")", "排级指定列表"));
                            }
                        }
                        trace.setFailureReason("排级指定接驳位无FREE");
                        trace.setFailureDetail("排=" + storageRowNo + " " + designatedCodes);
                    }
                    ctx.addFailureReason("NormalInboundStrategy",
                            "巷道 " + storageAisle + " 排 " + storageRowNo
                                    + " 指定入库接驳位 " + designatedCodes + " 无 FREE 接驳位可用");
                    return null;
                }
                if (trace != null) {
                    trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                            dock.getPositionCode(), dock.getAisleCode(), dock.getRowNo(),
                            "DOCK", "FREE", "排级指定列表(排=" + storageRowNo + ")"));
                }
            } else {
                // 该排未配置指定接驳位，仅从同排查找（不可跨排）
                if (trace != null) {
                    trace.setSearchScope("排级模式: 巷道=" + storageAisle + ", 仅同排=" + storageRowNo
                            + ", 不可跨排, 期望状态=FREE");
                }
                dock = ps.findAndLockExactRow(ZoneType.DOCK, PositionState.FREE,
                        taskNo, storageAisle, storageRowNo);
                if (dock == null) {
                    if (trace != null) {
                        trace.setFailureReason("同排无FREE接驳位");
                        trace.setFailureDetail("巷道=" + storageAisle + ", 仅搜索排=" + storageRowNo + ", 不跨排降级");
                    }
                    ctx.addFailureReason("NormalInboundStrategy",
                            "巷道 " + storageAisle + " 排 " + storageRowNo + " 无 FREE 接驳位可用（排级模式：不可跨排）");
                    return null;
                }
                if (trace != null) {
                    trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                            dock.getPositionCode(), dock.getAisleCode(), dock.getRowNo(),
                            "DOCK", "FREE", "同排=" + storageRowNo));
                }
            }
        } else if (aisleConfig.isInboundActive()) {
            // ========== 巷道级模式：原有逻辑（巷道级指定接驳位） ==========
            java.util.Set<String> designatedCodes = aisleConfig.getInboundDockCodes();
            if (trace != null) {
                trace.setSearchScope("指定接驳位: " + designatedCodes + ", 巷道=" + storageAisle + ", 期望状态=FREE");
            }
            dock = ps.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.FREE,
                    taskNo, designatedCodes);
            if (dock == null) {
                if (trace != null) {
                    for (String code : designatedCodes) {
                        Position p = ps.getPosition(code);
                        if (p != null) {
                            trace.addCandidate(StrategyDecisionTrace.CandidatePosition.rejected(
                                    code, p.getAisleCode(), p.getRowNo(),
                                    "DOCK", p.getState().name(),
                                    "状态≠FREE(当前=" + p.getState().getDesc() + ")", "指定列表"));
                        }
                    }
                    trace.setFailureReason("指定接驳位无FREE");
                    trace.setFailureDetail(designatedCodes.toString());
                }
                ctx.addFailureReason("NormalInboundStrategy",
                        "巷道 " + storageAisle + " 指定入库接驳位 " + designatedCodes + " 无 FREE 接驳位可用");
                return null;
            }
            if (trace != null) {
                trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                        dock.getPositionCode(), dock.getAisleCode(), dock.getRowNo(),
                        "DOCK", "FREE", "指定列表"));
            }
        } else {
            // ========== 无任何配置：仅同排查找，不可跨排 → 找不到则降级腾位 ==========
            if (trace != null) {
                trace.setSearchScope("巷道=" + storageAisle + ", 仅同排=" + storageRowNo
                        + ", 不可跨排, 期望状态=FREE");
            }
            dock = ps.findAndLockExactRow(ZoneType.DOCK, PositionState.FREE, taskNo, storageAisle, storageRowNo);
            if (dock == null) {
                if (trace != null) {
                    trace.setFailureReason("同排无FREE接驳位");
                    trace.setFailureDetail("巷道=" + storageAisle + ", 仅搜索排=" + storageRowNo + ", 不跨排降级");
                }
                ctx.addFailureReason("NormalInboundStrategy",
                        "巷道 " + storageAisle + " 排 " + storageRowNo + " 无 FREE 接驳位可用（不可跨排）");
                return null;
            }
            if (trace != null) {
                trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                        dock.getPositionCode(), dock.getAisleCode(), dock.getRowNo(),
                        "DOCK", "FREE", "同排=" + storageRowNo));
            }
        }

        log.info("锁定FREE接驳位 {} (巷道={}), 目标存储位 {} (巷道={})",
                dock.getPositionCode(), dock.getAisleCode(), storageCode, storageAisle);

        TaskPlan plan = new TaskPlan(taskNo);
        // 任务标签从 OrchestrationContext 获取（配置驱动）
        String label = ctx.getTaskTypeLabel();
        plan.setTaskType(label != null ? label : "入库");
        plan.setFromCode(bufferCode);
        plan.setToCode(storageCode);

        // 期望状态由流向规则(INBOUND.sourceExpect/targetExpect)控制，置空表示不校验
        // DOCK 中间接驳位期望状态为策略内部逻辑
        PositionState sourceExpect = ctx.getSourceExpectState();
        PositionState targetExpect = ctx.getTargetExpectState();

        // Step1: 潜伏AGV: BUFFER → DOCK
        String stepId1 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId1, taskNo, 1, StepType.LATENT,
                bufferCode, dock.getPositionCode(),
                sourceExpect, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId1, StepType.LATENT,
                        bufferCode, dock.getPositionCode()),
                storageAisle));

        // Step2: 搬运AGV: DOCK → STORE
        String stepId2 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId2, taskNo, 2, StepType.CARRY,
                dock.getPositionCode(), storageCode,
                PositionState.HAS_RACK_GOODS, targetExpect,
                PositionState.HAS_RACK, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId2, StepType.CARRY,
                        dock.getPositionCode(), storageCode),
                storageAisle));

        // 追踪：记录步骤摘要
        if (trace != null) {
            java.util.List<StrategyDecisionTrace.StepSummary> steps = new java.util.ArrayList<>();
            steps.add(new StrategyDecisionTrace.StepSummary(1, "LATENT", bufferCode, dock.getPositionCode(),
                    StepBuilder.stateLabel(sourceExpect) + "→FREE", "FREE→HAS_RACK_GOODS"));
            steps.add(new StrategyDecisionTrace.StepSummary(2, "CARRY", dock.getPositionCode(), storageCode,
                    "HAS_RACK_GOODS→HAS_RACK", StepBuilder.stateLabel(targetExpect) + "→HAS_RACK_GOODS"));
            ctx.traceSuccess(steps);
        }

        return plan;
    }
}
