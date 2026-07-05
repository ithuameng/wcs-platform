package com.warehouse.simulator.service.orchestration;

import com.warehouse.simulator.model.*;
import com.warehouse.simulator.service.config.AisleDockConfigService;
import com.warehouse.simulator.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Set;

/**
 * 出库含补空架路径（场景三，3步）
 *
 * 前提：源仓储位所在巷道无 HAS_RACK 接驳位，需先补空架
 *
 * 补空架逻辑：
 *   1. 在目标巷道找 FREE 接驳位（补空架目标，巷道必须一致）
 *   2. 从源巷道最近的附近巷道找 DOCK(HAS_RACK) 空架
 *   3. 若附近巷道无空架 → 降级到出库缓存区按编码从小到大找 HAS_RACK
 *
 * Step1(补空架) 潜伏AGV: 空架来源(HAS_RACK) → DOCK(FREE → HAS_RACK)
 * Step2(出库)   搬运AGV: STORE(HAS_RACK_GOODS → FREE) → DOCK(HAS_RACK → HAS_RACK_GOODS)
 * Step3(回收)   潜伏AGV: DOCK(HAS_RACK_GOODS → FREE) → OUTBOUND_BUFFER(FREE → HAS_RACK_GOODS)
 */
@Component
public class OutboundWithReplenishStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(OutboundWithReplenishStrategy.class);

    private final AisleDockConfigService aisleDockConfigService;

    public OutboundWithReplenishStrategy(AisleDockConfigService aisleDockConfigService) {
        this.aisleDockConfigService = aisleDockConfigService;
    }

    @Override
    public StrategyChainFactory.StrategyCapability getCapability() {
        return new StrategyChainFactory.StrategyCapability("OutboundWithReplenishStrategy", true, true, true, 3, "OUTBOUND");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionService ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String storageCode = ctx.getSourceCode();
        String targetBufferCode = ctx.getTargetCode();
        String storageAisle = ctx.getStorageAisleCode();

        // 1. 查找 FREE 接驳位（补空架目标）
        //    若配置了出库指定接驳位，则只在指定列表中查找；否则按排优先级查找
        AisleDockConfig aisleConfig = aisleDockConfigService.getByAisle(storageAisle);
        Position freeDock;
        if (aisleConfig.isOutboundActive()) {
            freeDock = ps.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.FREE,
                    taskNo, aisleConfig.getOutboundDockCodes());
        } else {
            freeDock = ps.findAndLockByAisleAndRow(ZoneType.DOCK, PositionState.FREE, taskNo, storageAisle, ctx.getStorageRowNo());
        }
        if (freeDock == null) {
            String reason = aisleConfig.isOutboundActive()
                    ? "巷道 " + storageAisle + " 指定出库接驳位 " + aisleConfig.getOutboundDockCodes() + " 无 FREE 位可做补空架目标"
                    : "巷道 " + storageAisle + " 接驳位无 FREE 位可做补空架目标";
            log.error("异常：{}", reason);
            ctx.addFailureReason("OutboundWithReplenishStrategy", reason);
            return null;
        }

        // 2. 先从源巷道附近的巷道找 DOCK(HAS_RACK) 空架（补空架来源不受指定接驳位约束）
        Position rackBuffer = ps.findAndLockInNearestAisle(
                ZoneType.DOCK, PositionState.HAS_RACK, storageAisle, taskNo, null);

        if (rackBuffer == null) {
            // 降级：附近巷道无空架，从出库缓存区按编码升序找 HAS_RACK
            log.info("附近巷道无 HAS_RACK 空架，降级到出库缓存区查找");
            Set<String> excludes = Collections.singleton(targetBufferCode);
            rackBuffer = ps.findAndLockByCodeAscending(
                    ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK, taskNo, excludes);
        }

        if (rackBuffer == null) {
            ps.unlockPosition(freeDock.getPositionCode(), PositionState.FREE, taskNo);
            log.error("异常：所有巷道均无 HAS_RACK 空架可用");
            ctx.addFailureReason("OutboundWithReplenishStrategy", "所有巷道均无 HAS_RACK 空架可用");
            return null;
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

        return plan;
    }
}
