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
 * 出库正常路径（2步）
 *
 * 前提：源仓储位所在巷道有 HAS_RACK 接驳位（巷道一致）
 *
 * Step1 搬运AGV: STORE(HAS_RACK_GOODS → FREE) → DOCK(HAS_RACK → HAS_RACK_GOODS)
 * Step2 潜伏AGV: DOCK(HAS_RACK_GOODS → FREE) → OUTBOUND_BUFFER(FREE → HAS_RACK_GOODS)
 */
@StrategyMetadata(
        displayName = "标准出库",
        description = "搬运AGV运至接驳位，潜伏AGV转运至出库缓存区",
        group = "builtin"
)
@Component
public class NormalOutboundStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(NormalOutboundStrategy.class);

    private final AisleDockProvider aisleDockConfigService;

    public NormalOutboundStrategy(AisleDockProvider aisleDockConfigService) {
        this.aisleDockConfigService = aisleDockConfigService;
    }

    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability("NormalOutboundStrategy", true, true, true, 2, "OUTBOUND");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionService ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String storageCode = ctx.getSourceCode();
        String targetBufferCode = ctx.getTargetCode();
        String storageAisle = ctx.getStorageAisleCode();
        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();

        // 检查是否配置了出库指定接驳位
        AisleDockConfig aisleConfig = aisleDockConfigService.getByAisle(storageAisle);
        Position dock;
        if (aisleConfig.isOutboundActive()) {
            // 只从指定接驳位中查找 HAS_RACK 状态（空架）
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
                    trace.setFailureReason("指定接驳位无HAS_RACK空架");
                    trace.setFailureDetail(designatedCodes.toString());
                }
                ctx.addFailureReason("NormalOutboundStrategy",
                        "巷道 " + storageAisle + " 指定出库接驳位 " + designatedCodes + " 无 HAS_RACK 空架接驳位可用");
                return null;
            }
            if (trace != null) {
                trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                        dock.getPositionCode(), dock.getAisleCode(), dock.getRowNo(),
                        "DOCK", "HAS_RACK", "指定列表"));
            }
        } else {
            // 未配置指定接驳位：按排优先级查找锁定目标巷道内的 HAS_RACK 接驳位（空架）：优先同排，再找其他排
            if (trace != null) {
                trace.setSearchScope("巷道=" + storageAisle + ", 优先同排" + ctx.getStorageRowNo() + ", 降级其他排, 期望状态=HAS_RACK");
            }
            dock = ps.findAndLockByAisleAndRow(ZoneType.DOCK, PositionState.HAS_RACK, taskNo, storageAisle, ctx.getStorageRowNo());
            if (dock == null) {
                if (trace != null) {
                    trace.setFailureReason("接驳位无HAS_RACK空架");
                    trace.setFailureDetail("巷道=" + storageAisle + ", 已尝试: 同排→其他排");
                }
                ctx.addFailureReason("NormalOutboundStrategy", "目标巷道 " + storageAisle + " 无 HAS_RACK 空架接驳位可用");
                return null;
            }
            if (trace != null) {
                trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                        dock.getPositionCode(), dock.getAisleCode(), dock.getRowNo(),
                        "DOCK", "HAS_RACK",
                        dock.getRowNo() != null && dock.getRowNo().equals(ctx.getStorageRowNo())
                                ? "第1轮:同排" : "第2轮:其他排"));
            }
        }

        log.info("锁定HAS_RACK接驳位 {} (巷道={}), 源存储位 {} (巷道={})",
                dock.getPositionCode(), dock.getAisleCode(), storageCode, storageAisle);

        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType("出库");
        plan.setFromCode(storageCode);
        plan.setToCode(targetBufferCode);

        // Step1: 搬运AGV: STORE(HAS_RACK_GOODS) → DOCK(HAS_RACK)
        String stepId1 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId1, taskNo, 1, StepType.CARRY,
                storageCode, dock.getPositionCode(),
                null, PositionState.HAS_RACK,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId1, StepType.CARRY,
                        storageCode, dock.getPositionCode()),
                storageAisle));

        // Step2: 潜伏AGV: DOCK(HAS_RACK_GOODS) → BUFFER(FREE)
        String stepId2 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId2, taskNo, 2, StepType.LATENT,
                dock.getPositionCode(), targetBufferCode,
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId2, StepType.LATENT,
                        dock.getPositionCode(), targetBufferCode),
                storageAisle));

        if (trace != null) {
            java.util.List<StrategyDecisionTrace.StepSummary> steps = new java.util.ArrayList<>();
            steps.add(new StrategyDecisionTrace.StepSummary(1, "CARRY", storageCode, dock.getPositionCode(),
                    "HAS_RACK_GOODS→FREE", "HAS_RACK→HAS_RACK_GOODS"));
            steps.add(new StrategyDecisionTrace.StepSummary(2, "LATENT", dock.getPositionCode(), targetBufferCode,
                    "HAS_RACK_GOODS→FREE", "FREE→HAS_RACK_GOODS"));
            ctx.traceSuccess(steps);
        }

        return plan;
    }
}
