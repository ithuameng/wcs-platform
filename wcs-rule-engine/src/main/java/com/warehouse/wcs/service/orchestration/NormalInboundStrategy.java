package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.config.spi.AisleDockProvider;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.orchestration.TaskPlan;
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
        Position dock;
        if (aisleConfig.isInboundActive()) {
            // 只从指定接驳位中查找 FREE 状态
            java.util.Set<String> designatedCodes = aisleConfig.getInboundDockCodes();
            if (trace != null) {
                trace.setSearchScope("指定接驳位: " + designatedCodes + ", 巷道=" + storageAisle + ", 期望状态=FREE");
            }
            dock = ps.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.FREE,
                    taskNo, designatedCodes);
            if (dock == null) {
                // 追踪：记录所有指定接驳位均不可用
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
            // 追踪：记录选中
            if (trace != null) {
                trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                        dock.getPositionCode(), dock.getAisleCode(), dock.getRowNo(),
                        "DOCK", "FREE", "指定列表"));
            }
        } else {
            // 未配置指定接驳位：按排优先级查找锁定目标巷道内的 FREE 接驳位：优先同排，再找其他排
            if (trace != null) {
                trace.setSearchScope("巷道=" + storageAisle + ", 优先同排" + ctx.getStorageRowNo() + ", 降级其他排, 期望状态=FREE");
            }
            dock = ps.findAndLockByAisleAndRow(ZoneType.DOCK, PositionState.FREE, taskNo, storageAisle, ctx.getStorageRowNo());
            if (dock == null) {
                if (trace != null) {
                    trace.setFailureReason("接驳位无FREE");
                    trace.setFailureDetail("巷道=" + storageAisle + ", 已尝试: 同排→其他排");
                }
                ctx.addFailureReason("NormalInboundStrategy", "目标巷道 " + storageAisle + " 无 FREE 接驳位可用");
                return null;
            }
            // 追踪：记录搜索范围和结果
            if (trace != null) {
                trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                        dock.getPositionCode(), dock.getAisleCode(), dock.getRowNo(),
                        "DOCK", "FREE",
                        dock.getRowNo() != null && dock.getRowNo().equals(ctx.getStorageRowNo())
                                ? "第1轮:同排" : "第2轮:其他排"));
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

        // Step1: 潜伏AGV: BUFFER(HAS_RACK_GOODS) → DOCK(FREE)
        String stepId1 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId1, taskNo, 1, StepType.LATENT,
                bufferCode, dock.getPositionCode(),
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId1, StepType.LATENT,
                        bufferCode, dock.getPositionCode()),
                storageAisle));

        // Step2: 搬运AGV: DOCK(HAS_RACK_GOODS) → STORE(FREE)
        String stepId2 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId2, taskNo, 2, StepType.CARRY,
                dock.getPositionCode(), storageCode,
                PositionState.HAS_RACK_GOODS, null,
                PositionState.HAS_RACK, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId2, StepType.CARRY,
                        dock.getPositionCode(), storageCode),
                storageAisle));

        // 追踪：记录步骤摘要
        if (trace != null) {
            java.util.List<StrategyDecisionTrace.StepSummary> steps = new java.util.ArrayList<>();
            steps.add(new StrategyDecisionTrace.StepSummary(1, "LATENT", bufferCode, dock.getPositionCode(),
                    "HAS_RACK_GOODS→FREE", "FREE→HAS_RACK_GOODS"));
            steps.add(new StrategyDecisionTrace.StepSummary(2, "CARRY", dock.getPositionCode(), storageCode,
                    "HAS_RACK_GOODS→HAS_RACK", "FREE→HAS_RACK_GOODS"));
            ctx.traceSuccess(steps);
        }

        return plan;
    }
}
