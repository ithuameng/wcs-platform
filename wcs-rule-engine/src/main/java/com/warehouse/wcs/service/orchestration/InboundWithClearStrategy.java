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
 * 入库含腾位路径（场景二，3步），同时支持余料回库。
 *
 * 前提：目标仓储位所在巷道无 FREE 接驳位，需要腾位
 *
 * 腾位逻辑（空架始终腾到入库缓存区）：
 *   1. 在目标巷道找 HAS_RACK 接驳位（腾位源，巷道必须一致）
 *   2. 入库缓存区按编码从小到大找 FREE 位（缓存区不需要巷道判断）
 *   3. 若入库缓存区无 FREE → 从最近巷道找 INBOUND_BUFFER(FREE) 兜底
 *
 * Step1(腾位) 潜伏AGV: DOCK(HAS_RACK → FREE) → INBOUND_BUFFER(FREE → HAS_RACK)
 * Step2(入库) 潜伏AGV: BUFFER(HAS_RACK_GOODS → FREE) → DOCK(FREE → HAS_RACK_GOODS)
 * Step3(搬运) 搬运AGV: DOCK(HAS_RACK_GOODS → HAS_RACK) → STORE(FREE → HAS_RACK_GOODS)
 */
@StrategyMetadata(
        displayName = "入库(含腾位)",
        description = "目标接驳位占满时自动腾位再入库",
        group = "builtin"
)
@Component
public class InboundWithClearStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(InboundWithClearStrategy.class);

    private final AisleDockProvider aisleDockConfigService;

    public InboundWithClearStrategy(AisleDockProvider aisleDockConfigService) {
        this.aisleDockConfigService = aisleDockConfigService;
    }

    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability("InboundWithClearStrategy", true, true, true, 3, "INBOUND");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionService ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String bufferCode = ctx.getSourceCode();
        String storageCode = ctx.getTargetCode();
        String storageAisle = ctx.getStorageAisleCode();
        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();

        // 1. 查找目标巷道内待腾位的 HAS_RACK 接驳位
        //    若配置了入库指定接驳位，则只在指定列表中查找 HAS_RACK 来接腾位
        AisleDockConfig aisleConfig = aisleDockConfigService.getByAisle(storageAisle);
        Position dockWithRack;
        if (aisleConfig.isInboundActive()) {
            java.util.Set<String> designatedCodes = aisleConfig.getInboundDockCodes();
            if (trace != null) {
                trace.setSearchScope("腾位模式: 指定接驳位=" + designatedCodes + ", 巷道=" + storageAisle + ", 优先同排" + ctx.getStorageRowNo());
            }
            dockWithRack = ps.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.HAS_RACK,
                    taskNo, designatedCodes);
            if (dockWithRack == null && trace != null) {
                // 追踪：记录所有指定接驳位均无空架
                for (String code : designatedCodes) {
                    Position p = ps.getPosition(code);
                    if (p != null) {
                        trace.addCandidate(StrategyDecisionTrace.CandidatePosition.rejected(
                                code, p.getAisleCode(), p.getRowNo(),
                                "DOCK", p.getState().name(),
                                "状态≠HAS_RACK(当前=" + p.getState().getDesc() + ")，不可腾位", "指定列表"));
                    }
                }
            }
        } else {
            if (trace != null) {
                trace.setSearchScope("腾位模式: 巷道=" + storageAisle + ", 优先同排" + ctx.getStorageRowNo() + ", 降级其他排, 期望状态=HAS_RACK(可腾位空架)");
            }
            dockWithRack = ps.findAndLockByAisleAndRow(ZoneType.DOCK, PositionState.HAS_RACK, taskNo, storageAisle, ctx.getStorageRowNo());
        }
        if (dockWithRack == null) {
            String reason = aisleConfig.isInboundActive()
                    ? "巷道 " + storageAisle + " 指定入库接驳位 " + aisleConfig.getInboundDockCodes() + " 无 HAS_RACK 空架可腾位"
                    : "巷道 " + storageAisle + " 的接驳位无 HAS_RACK 空架可腾位";
            if (trace != null) {
                trace.setFailureReason("接驳位无HAS_RACK空架可腾位");
                trace.setFailureDetail(reason);
            }
            log.error("异常：{}", reason);
            return null;
        }
        PositionState dockOriginalState = PositionState.HAS_RACK;

        // 追踪：记录腾位源
        if (trace != null) {
            trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                    dockWithRack.getPositionCode(), dockWithRack.getAisleCode(), dockWithRack.getRowNo(),
                    "DOCK", "HAS_RACK", "腾位源：需腾走到入库缓存区"));
        }

        // 2. 入库缓存区按编码从小到大找 FREE 位接收空架（缓存区不需要巷道判断）
        Set<String> excludes = Collections.singleton(bufferCode);
        if (trace != null) {
            trace.setSearchScope(trace.getSearchScope() + " → 缓存区搜索: INBOUND_BUFFER(FREE), 升序, 排除=" + bufferCode);
        }
        Position freeBuffer = ps.findAndLockByCodeAscending(
                ZoneType.INBOUND_BUFFER, PositionState.FREE, taskNo, excludes);

        if (freeBuffer == null) {
            // 降级：入库缓存区无 FREE 位，从最近巷道找 INBOUND_BUFFER(FREE) 兜底
            log.info("入库缓存区无 FREE 位，从最近巷道兜底查找");
            if (trace != null) {
                trace.setSearchScope(trace.getSearchScope() + " → 降级: findAndLockInNearestAisle(INBOUND_BUFFER, FREE, " + storageAisle + "))");
            }
            freeBuffer = ps.findAndLockInNearestAisle(
                    ZoneType.INBOUND_BUFFER, PositionState.FREE, storageAisle, taskNo, excludes);
        }

        if (freeBuffer == null) {
            ps.unlockPosition(dockWithRack.getPositionCode(), dockOriginalState, taskNo);
            if (trace != null) {
                trace.addCandidate(StrategyDecisionTrace.CandidatePosition.rejected(
                        "INBOUND_BUFFER-*", null, null,
                        "INBOUND_BUFFER", "FREE",
                        "所有巷道入库缓存区均无FREE位", "降级兜底"));
                trace.setFailureReason("所有入库缓存区均无FREE位可接收空架");
                trace.setFailureDetail("搜索范围: 编码升序→最近巷道");
            }
            log.error("异常：所有巷道的入库缓存区均无 FREE 位可接收空架");
            ctx.addFailureReason("InboundWithClearStrategy", "所有巷道入库缓存区均无 FREE 位可接收空架");
            return null;
        }

        // 追踪：记录接收位
        if (trace != null) {
            trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                    freeBuffer.getPositionCode(), freeBuffer.getAisleCode(), freeBuffer.getRowNo(),
                    "INBOUND_BUFFER", "FREE", "接收位：接收腾位空架"));
        }

        log.info("腾位 {} (巷道={}) → {} (巷道={}), 目标存储位 {} (巷道={})",
                dockWithRack.getPositionCode(), dockWithRack.getAisleCode(),
                freeBuffer.getPositionCode(), freeBuffer.getAisleCode(),
                storageCode, storageAisle);

        TaskPlan plan = new TaskPlan(taskNo);
        String label = ctx.getTaskTypeLabel();
        plan.setTaskType(label != null ? label + "(含腾位)" : "入库(含腾位)");
        plan.setFromCode(bufferCode);
        plan.setToCode(storageCode);

        // Step1(腾位): 潜伏AGV: DOCK(HAS_RACK) → BUFFER(FREE)
        String stepId1 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId1, taskNo, 1, StepType.LATENT,
                dockWithRack.getPositionCode(), freeBuffer.getPositionCode(),
                dockOriginalState, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK,
                StepBuilder.buildRequestData(stepId1, StepType.LATENT,
                        dockWithRack.getPositionCode(), freeBuffer.getPositionCode()),
                storageAisle));

        // Step2(入库): 潜伏AGV: BUFFER(HAS_RACK_GOODS) → 刚腾出的接驳位(FREE)
        String stepId2 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId2, taskNo, 2, StepType.LATENT,
                bufferCode, dockWithRack.getPositionCode(),
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId2, StepType.LATENT,
                        bufferCode, dockWithRack.getPositionCode()),
                storageAisle));

        // Step3(搬运): 搬运AGV: DOCK(HAS_RACK_GOODS) → STORE
        String stepId3 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId3, taskNo, 3, StepType.CARRY,
                dockWithRack.getPositionCode(), storageCode,
                PositionState.HAS_RACK_GOODS, null,
                PositionState.HAS_RACK, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId3, StepType.CARRY,
                        dockWithRack.getPositionCode(), storageCode),
                storageAisle));

        // 追踪：记录3步摘要
        if (trace != null) {
            List<StrategyDecisionTrace.StepSummary> steps = new ArrayList<>();
            steps.add(new StrategyDecisionTrace.StepSummary(1, "LATENT(腾位)",
                    dockWithRack.getPositionCode(), freeBuffer.getPositionCode(),
                    "HAS_RACK→FREE", "FREE→HAS_RACK"));
            steps.add(new StrategyDecisionTrace.StepSummary(2, "LATENT(入库)",
                    bufferCode, dockWithRack.getPositionCode(),
                    "HAS_RACK_GOODS→FREE", "FREE→HAS_RACK_GOODS"));
            steps.add(new StrategyDecisionTrace.StepSummary(3, "CARRY(搬运)",
                    dockWithRack.getPositionCode(), storageCode,
                    "HAS_RACK_GOODS→HAS_RACK", "FREE→HAS_RACK_GOODS"));
            ctx.traceSuccess(steps);
        }

        return plan;
    }
}
