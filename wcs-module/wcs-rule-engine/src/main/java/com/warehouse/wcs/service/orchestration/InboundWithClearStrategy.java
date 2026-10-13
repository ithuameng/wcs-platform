package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.config.spi.AisleDockProvider;
import com.warehouse.wcs.service.position.PositionService;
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
 * 腾位逻辑（空架腾到入库缓存区，缓存区满则降级到空闲接驳位）：
 *   1. 在目标巷道找 HAS_RACK 接驳位（腾位源，巷道必须一致）
 *   2. 入库缓存区按编码从小到大找 FREE 位（缓存区不需要巷道判断）
 *   3. 若入库缓存区无 FREE → 从最近巷道找 DOCK(FREE) 兜底（腾到其他巷道的空闲接驳位）
 *
 * Step1(腾位) 潜伏AGV: DOCK(HAS_RACK → FREE) → INBOUND_BUFFER/DOCK(FREE → HAS_RACK)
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
        AisleDockConfig aisleConfig = aisleDockConfigService.getByAisle(storageAisle);
        Integer storageRowNo = ctx.getStorageRowNo();
        Position dockWithRack;

        if (aisleConfig.hasRowLevelConfig()) {
            // ========== 排级模式：仅从目标存储位所在排查找 HAS_RACK 接驳位来腾位（不可跨排） ==========
            java.util.Set<String> designatedCodes = aisleConfig.getInboundDockCodesForRow(storageRowNo);
            if (designatedCodes != null && !designatedCodes.isEmpty()) {
                if (trace != null) {
                    trace.setSearchScope("腾位模式(排级): 排=" + storageRowNo
                            + " 指定接驳位=" + designatedCodes + ", 巷道=" + storageAisle + ", 期望状态=HAS_RACK");
                }
                dockWithRack = ps.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.HAS_RACK,
                        taskNo, designatedCodes);
                if (dockWithRack == null && trace != null) {
                    for (String code : designatedCodes) {
                        Position p = ps.getPosition(code);
                        if (p != null) {
                            trace.addCandidate(StrategyDecisionTrace.CandidatePosition.rejected(
                                    code, p.getAisleCode(), p.getRowNo(),
                                    "DOCK", p.getState().name(),
                                    "状态≠HAS_RACK(当前=" + p.getState().getDesc() + ")，不可腾位", "排级指定列表"));
                        }
                    }
                }
            } else {
                if (trace != null) {
                    trace.setSearchScope("腾位模式(排级): 巷道=" + storageAisle + ", 仅同排=" + storageRowNo
                            + ", 不可跨排, 期望状态=HAS_RACK(可腾位空架)");
                }
                dockWithRack = ps.findAndLockExactRow(ZoneType.DOCK, PositionState.HAS_RACK,
                        taskNo, storageAisle, storageRowNo);
            }
        } else if (aisleConfig.isInboundActive()) {
            // ========== 巷道级模式：原有逻辑（巷道级指定接驳位） ==========
            java.util.Set<String> designatedCodes = aisleConfig.getInboundDockCodes();
            if (trace != null) {
                trace.setSearchScope("腾位模式: 指定接驳位=" + designatedCodes + ", 巷道=" + storageAisle + ", 优先同排" + storageRowNo);
            }
            dockWithRack = ps.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.HAS_RACK,
                    taskNo, designatedCodes);
            if (dockWithRack == null && trace != null) {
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
            // ========== 无任何配置：仅同排查找，不可跨排 ==========
            if (trace != null) {
                trace.setSearchScope("腾位模式: 巷道=" + storageAisle + ", 仅同排=" + storageRowNo
                        + ", 不可跨排, 期望状态=HAS_RACK(可腾位空架)");
            }
            dockWithRack = ps.findAndLockExactRow(ZoneType.DOCK, PositionState.HAS_RACK, taskNo, storageAisle, storageRowNo);
        }
        if (dockWithRack == null) {
            String reason;
            if (aisleConfig.hasRowLevelConfig()) {
                reason = "巷道 " + storageAisle + " 排 " + storageRowNo + " 接驳位无 HAS_RACK 空架可腾位（排级模式：不可跨排）";
            } else if (aisleConfig.isInboundActive()) {
                reason = "巷道 " + storageAisle + " 指定入库接驳位 " + aisleConfig.getInboundDockCodes() + " 无 HAS_RACK 空架可腾位";
            } else {
                reason = "巷道 " + storageAisle + " 排 " + storageRowNo + " 接驳位无 HAS_RACK 空架可腾位（不可跨排）";
            }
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
            // 降级1：入库缓存区无 FREE 位，优先同巷道找 DOCK(FREE) 不限排（腾到同巷道空闲接驳位，减少跨巷道移动）
            log.info("入库缓存区无 FREE 位，优先同巷道 DOCK 查找 (巷道={})", storageAisle);
            if (trace != null) {
                trace.setSearchScope(trace.getSearchScope() + " → 降级1: 同巷道DOCK(FREE), 不限排");
            }
            freeBuffer = ps.findAndLock(ZoneType.DOCK, PositionState.FREE, taskNo, storageAisle);
        }

        if (freeBuffer == null) {
            // 降级2：同巷道仍无，跨巷道最近扩散找 DOCK(FREE) 兜底（腾到其他巷道的空闲接驳位）
            log.info("同巷道无 FREE 接驳位，跨巷道最近扩散找 DOCK(FREE) 兜底");
            if (trace != null) {
                trace.setSearchScope(trace.getSearchScope() + " → 降级2: findAndLockInNearestAisle(DOCK, FREE, " + storageAisle + ")");
            }
            freeBuffer = ps.findAndLockInNearestAisle(
                    ZoneType.DOCK, PositionState.FREE, storageAisle, taskNo, excludes);
        }

        if (freeBuffer == null) {
            ps.unlockPosition(dockWithRack.getPositionCode(), dockOriginalState, taskNo);
            if (trace != null) {
                trace.addCandidate(StrategyDecisionTrace.CandidatePosition.rejected(
                        "INBOUND_BUFFER/DOCK-*", null, null,
                        "INBOUND_BUFFER→DOCK", "FREE",
                        "入库缓存区及最近巷道接驳位均无FREE位", "降级兜底"));
                trace.setFailureReason("入库缓存区及最近巷道接驳位均无FREE位可接收空架");
                trace.setFailureDetail("搜索范围: 缓存区升序→最近巷道DOCK(FREE)");
            }
            log.error("异常：入库缓存区及最近巷道接驳位均无 FREE 位可接收空架");
            ctx.addFailureReason("InboundWithClearStrategy", "入库缓存区及最近巷道接驳位均无 FREE 位可接收空架");
            return null;
        }

        // 追踪：记录接收位
        if (trace != null) {
            String recvZone = freeBuffer.getZoneType() != null ? freeBuffer.getZoneType().name() : "UNKNOWN";
            String recvDesc = ZoneType.DOCK.equals(freeBuffer.getZoneType())
                    ? "接收位(降级接驳位)：接收腾位空架"
                    : "接收位：接收腾位空架";
            trace.addCandidate(StrategyDecisionTrace.CandidatePosition.selected(
                    freeBuffer.getPositionCode(), freeBuffer.getAisleCode(), freeBuffer.getRowNo(),
                    recvZone, "FREE", recvDesc));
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

        // 期望状态由流向规则控制；腾位步骤(Step1)接驳位/缓存区为策略内部逻辑，保持
        PositionState sourceExpect = ctx.getSourceExpectState();
        PositionState targetExpect = ctx.getTargetExpectState();

        // Step1(腾位): 潜伏AGV: DOCK(HAS_RACK) → BUFFER(FREE)
        String stepId1 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId1, taskNo, 1, StepType.LATENT,
                dockWithRack.getPositionCode(), freeBuffer.getPositionCode(),
                dockOriginalState, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK,
                StepBuilder.buildRequestData(stepId1, StepType.LATENT,
                        dockWithRack.getPositionCode(), freeBuffer.getPositionCode()),
                storageAisle));

        // Step2(入库): 潜伏AGV: BUFFER → 刚腾出的接驳位(FREE)
        String stepId2 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId2, taskNo, 2, StepType.LATENT,
                bufferCode, dockWithRack.getPositionCode(),
                sourceExpect, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(stepId2, StepType.LATENT,
                        bufferCode, dockWithRack.getPositionCode()),
                storageAisle));

        // Step3(搬运): 搬运AGV: DOCK(HAS_RACK_GOODS) → STORE
        String stepId3 = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, stepId3, taskNo, 3, StepType.CARRY,
                dockWithRack.getPositionCode(), storageCode,
                PositionState.HAS_RACK_GOODS, targetExpect,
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
                    StepBuilder.stateLabel(sourceExpect) + "→FREE", "FREE→HAS_RACK_GOODS"));
            steps.add(new StrategyDecisionTrace.StepSummary(3, "CARRY(搬运)",
                    dockWithRack.getPositionCode(), storageCode,
                    "HAS_RACK_GOODS→HAS_RACK", StepBuilder.stateLabel(targetExpect) + "→HAS_RACK_GOODS"));
            ctx.traceSuccess(steps);
        }

        return plan;
    }
}
