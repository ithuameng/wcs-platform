package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.config.spi.AisleDockProvider;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;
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
@Component
public class InboundWithClearStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(InboundWithClearStrategy.class);

    private final AisleDockProvider aisleDockConfigService;

    public InboundWithClearStrategy(AisleDockProvider aisleDockConfigService) {
        this.aisleDockConfigService = aisleDockConfigService;
    }

    @Override
    public StrategyChainFactory.StrategyCapability getCapability() {
        return new StrategyChainFactory.StrategyCapability("InboundWithClearStrategy", true, true, true, 3, "INBOUND");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionService ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String bufferCode = ctx.getSourceCode();
        String storageCode = ctx.getTargetCode();
        String storageAisle = ctx.getStorageAisleCode();

        // 1. 查找目标巷道内待腾位的 HAS_RACK 接驳位
        //    若配置了入库指定接驳位，则只在指定列表中查找 HAS_RACK 来接腾位
        AisleDockConfig aisleConfig = aisleDockConfigService.getByAisle(storageAisle);
        Position dockWithRack;
        if (aisleConfig.isInboundActive()) {
            dockWithRack = ps.findAndLockInDesignatedCodes(ZoneType.DOCK, PositionState.HAS_RACK,
                    taskNo, aisleConfig.getInboundDockCodes());
        } else {
            dockWithRack = ps.findAndLockByAisleAndRow(ZoneType.DOCK, PositionState.HAS_RACK, taskNo, storageAisle, ctx.getStorageRowNo());
        }
        if (dockWithRack == null) {
            String reason = aisleConfig.isInboundActive()
                    ? "巷道 " + storageAisle + " 指定入库接驳位 " + aisleConfig.getInboundDockCodes() + " 无 HAS_RACK 空架可腾位"
                    : "巷道 " + storageAisle + " 的接驳位无 HAS_RACK 空架可腾位";
            log.error("异常：{}", reason);
            return null;
        }
        PositionState dockOriginalState = PositionState.HAS_RACK;

        // 2. 入库缓存区按编码从小到大找 FREE 位接收空架（缓存区不需要巷道判断）
        Set<String> excludes = Collections.singleton(bufferCode);
        Position freeBuffer = ps.findAndLockByCodeAscending(
                ZoneType.INBOUND_BUFFER, PositionState.FREE, taskNo, excludes);

        if (freeBuffer == null) {
            // 降级：入库缓存区无 FREE 位，从最近巷道找 INBOUND_BUFFER(FREE) 兜底
            log.info("入库缓存区无 FREE 位，从最近巷道兜底查找");
            freeBuffer = ps.findAndLockInNearestAisle(
                    ZoneType.INBOUND_BUFFER, PositionState.FREE, storageAisle, taskNo, excludes);
        }

        if (freeBuffer == null) {
            ps.unlockPosition(dockWithRack.getPositionCode(), dockOriginalState, taskNo);
            log.error("异常：所有巷道的入库缓存区均无 FREE 位可接收空架");
            ctx.addFailureReason("InboundWithClearStrategy", "所有巷道入库缓存区均无 FREE 位可接收空架");
            return null;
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

        return plan;
    }
}
