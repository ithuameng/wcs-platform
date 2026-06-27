package com.warehouse.simulator.service.orchestration;

import com.warehouse.simulator.model.*;
import com.warehouse.simulator.service.position.PositionService;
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
@Component
public class NormalInboundStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(NormalInboundStrategy.class);

    @Override
    public StrategyChainFactory.StrategyCapability getCapability() {
        return new StrategyChainFactory.StrategyCapability("NormalInboundStrategy", true, true, true, 2, "INBOUND");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionService ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String bufferCode = ctx.getSourceCode();
        String storageCode = ctx.getTargetCode();
        String storageAisle = ctx.getStorageAisleCode();

        // 按排优先级查找锁定目标巷道内的 FREE 接驳位：优先同排，再找其他排
        Position dock = ps.findAndLockByAisleAndRow(ZoneType.DOCK, PositionState.FREE, taskNo, storageAisle, ctx.getStorageRowNo());
        if (dock == null) {
            ctx.addFailureReason("NormalInboundStrategy", "目标巷道 " + storageAisle + " 无 FREE 接驳位可用");
            return null;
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

        return plan;
    }
}
