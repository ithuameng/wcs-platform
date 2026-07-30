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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 出库含补空架路径（场景三，3步）
 *
 * 前提：源仓储位所在巷道无 HAS_RACK 接驳位，需先补空架
 *
 * 补空架逻辑：
 *   1. 在目标巷道找 FREE 接驳位（补空架目标，巷道必须一致）
 *   2. 优先从出库缓存区按编码升序找 HAS_RACK 空架
 *   3. 若出库缓存区无空架 → 降级到附近巷道找 DOCK(HAS_RACK)
 *
 * Step1(补空架) 潜伏AGV: 空架来源(HAS_RACK) → DOCK(FREE → HAS_RACK)
 * Step2(出库)   搬运AGV: STORE(HAS_RACK_GOODS → FREE) → DOCK(HAS_RACK → HAS_RACK_GOODS)
 * Step3(回收)   潜伏AGV: DOCK(HAS_RACK_GOODS → FREE) → OUTBOUND_BUFFER(FREE → HAS_RACK_GOODS)
 */
@StrategyMetadata(
        displayName = "出库(含补空架)",
        description = "接驳位无空架时自动补齐后再出库",
        group = "builtin"
)
@Component
public class OutboundWithReplenishStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(OutboundWithReplenishStrategy.class);

    private final AisleDockProvider aisleDockConfigService;

    public OutboundWithReplenishStrategy(AisleDockProvider aisleDockConfigService) {
        this.aisleDockConfigService = aisleDockConfigService;
    }

    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability("OutboundWithReplenishStrategy", true, true, true, 3, "OUTBOUND");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionService ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String storageCode = ctx.getSourceCode();
        String targetBufferCode = ctx.getTargetCode();
        String storageAisle = ctx.getStorageAisleCode();
        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();

        // 1. 查找 FREE 接驳位（补空架目标）
        //    若配置了出库指定接驳位，则只在指定列表中查找；否则按排优先级查找
        AisleDockConfig aisleConfig = aisleDockConfigService.getByAisle(storageAisle);
        Position freeDock;
        if (aisleConfig.isOutboundActive()) {
            java.util.Set<String> designatedCodes = aisleConfig.getOutboundDockCodes();
            if (trace != null) {
                trace.setSearchScope("补空架模式: 指定接驳位=" + designatedCodes + ", 巷道=" + storageAisle + ", 期望状态=FREE");
            }
            freeDock = ps.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.FREE,
                    taskNo, designatedCodes);
            if (freeDock == null && trace != null) {
                for (String code : designatedCodes) {
                    Position p = ps.getPosition(code);
                    if (p != null) {
                        trace.addCandidate(StrategyDecisionTrace.CandidatePosition.rejected(
                                code, p.getAisleCode(), p.getRowNo(),
                                "DOCK", p.getState().name(),
                                "状态≠FREE(当前=" + p.getState().getDesc() + ")", "指定列表"));
                    }
                }
            }
        } else {
            if (trace != null) {
                trace.setSearchScope("补空架模式: 巷道=" + storageAisle + ", 优先同排" + ctx.getStorageRowNo() + ", 降级其他排, 期望状态=FREE");
            }
            freeDock = ps.findAndLockByAisleAndRow(ZoneType.DOCK, PositionState.FREE, taskNo, storageAisle, ctx.getStorageRowNo());
        }
        if (freeDock == null) {
            String reason = aisleConfig.isOutboundActive()
                    ? "巷道 " + storageAisle + " 指定出库接驳位 " + aisleConfig.getOutboundDockCodes() + " 无 FREE 位可做补空架目标"
                    : "巷道 " + storageAisle + " 接驳位无 FREE 位可做补空架目标";
            if (trace != null) {
                trace.setFailureReason("接驳位无FREE");
                trace.setFailureDetail(reason);
            }
            log.error("异常：{}", reason);
            ctx.addFailureReason("OutboundWithReplenishStrategy", reason);
            return null;
        }

        // 追踪：记录补空架目标位
        if (trace != null) {
            trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                    freeDock.getPositionCode(), freeDock.getAisleCode(), freeDock.getRowNo(),
                    "DOCK", "FREE",
                    "补空架目标：接收空架后变为HAS_RACK"));
        }

        // 2. 优先从出库缓存区按编码升序找 HAS_RACK 空架
        Set<String> excludes = Collections.singleton(targetBufferCode);
        if (trace != null) {
            trace.setSearchScope(trace.getSearchScope() + " → 空架搜索: OUTBOUND_BUFFER(HAS_RACK), 升序, 排除=" + targetBufferCode);
        }
        Position rackBuffer = ps.findAndLockByCodeAscending(
                ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK, taskNo, excludes);

        if (rackBuffer == null) {
            // 降级：出库缓存区无空架，从附近巷道找 DOCK(HAS_RACK)
            log.info("出库缓存区无 HAS_RACK 空架，降级到附近巷道查找");
            if (trace != null) {
                trace.setSearchScope(trace.getSearchScope() + " → 降级: findAndLockInNearestAisle(DOCK, HAS_RACK, " + storageAisle + ")");
            }
            rackBuffer = ps.findAndLockInNearestAisle(
                    ZoneType.DOCK, PositionState.HAS_RACK, storageAisle, taskNo, null);
        }

        if (rackBuffer == null) {
            ps.unlockPosition(freeDock.getPositionCode(), PositionState.FREE, taskNo);
            if (trace != null) {
                trace.addCandidate(StrategyDecisionTrace.CandidatePosition.rejected(
                        "OUTBOUND_BUFFER|DOCK-*", null, null,
                        "OUTBOUND_BUFFER|DOCK", "HAS_RACK",
                        "所有巷道均无HAS_RACK空架可用", "降级兜底"));
                trace.setFailureReason("所有巷道均无HAS_RACK空架可用");
                trace.setFailureDetail("搜索范围: OUTBOUND_BUFFER升序→DOCK最近巷道");
            }
            log.error("异常：所有巷道均无 HAS_RACK 空架可用");
            ctx.addFailureReason("OutboundWithReplenishStrategy", "所有巷道均无 HAS_RACK 空架可用");
            return null;
        }

        // 追踪：记录空架来源
        if (trace != null) {
            trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                    rackBuffer.getPositionCode(), rackBuffer.getAisleCode(), rackBuffer.getRowNo(),
                    rackBuffer.getZoneType() != null ? rackBuffer.getZoneType().getCode() : "DOCK", "HAS_RACK",
                    "空架来源：补到接驳位"));
        }

        log.info("补空架 {} (巷道={}) → {} (巷道={}), 源存储位 {} (巷道={})",
                rackBuffer.getPositionCode(), rackBuffer.getAisleCode(),
                freeDock.getPositionCode(), freeDock.getAisleCode(),
                storageCode, storageAisle);

        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType("出库(含补空架)");
        plan.setFromCode(storageCode);
        plan.setToCode(targetBufferCode);

        // Step1(补空架): 潜伏AGV: BUFFER(HAS_RACK) → DOCK(FREE)
        String stepId1 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId1, taskNo, 1, StepType.LATENT,
                rackBuffer.getPositionCode(), freeDock.getPositionCode(),
                PositionState.HAS_RACK, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK,
                StepBuilder.buildRequestData(stepId1, StepType.LATENT,
                        rackBuffer.getPositionCode(), freeDock.getPositionCode()),
                storageAisle));

        // Step2(出库搬运): 搬运AGV: STORE(HAS_RACK_GOODS) → DOCK(HAS_RACK)
        String stepId2 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId2, taskNo, 2, StepType.CARRY,
                storageCode, freeDock.getPositionCode(),
                null, PositionState.HAS_RACK,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId2, StepType.CARRY,
                        storageCode, freeDock.getPositionCode()),
                storageAisle));

        // Step3(出库潜伏): 潜伏AGV: DOCK(HAS_RACK_GOODS) → BUFFER(FREE)
        String stepId3 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId3, taskNo, 3, StepType.LATENT,
                freeDock.getPositionCode(), targetBufferCode,
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId3, StepType.LATENT,
                        freeDock.getPositionCode(), targetBufferCode),
                storageAisle));

        // 追踪
        if (trace != null) {
            List<StrategyDecisionTrace.StepSummary> steps = new ArrayList<>();
            steps.add(new StrategyDecisionTrace.StepSummary(1, "LATENT(补空架)",
                    rackBuffer.getPositionCode(), freeDock.getPositionCode(),
                    "HAS_RACK→FREE", "FREE→HAS_RACK"));
            steps.add(new StrategyDecisionTrace.StepSummary(2, "CARRY(出库)",
                    storageCode, freeDock.getPositionCode(),
                    "HAS_RACK_GOODS→FREE", "HAS_RACK→HAS_RACK_GOODS"));
            steps.add(new StrategyDecisionTrace.StepSummary(3, "LATENT(回收)",
                    freeDock.getPositionCode(), targetBufferCode,
                    "HAS_RACK_GOODS→FREE", "FREE→HAS_RACK_GOODS"));
            ctx.traceSuccess(steps);
        }

        return plan;
    }
}
