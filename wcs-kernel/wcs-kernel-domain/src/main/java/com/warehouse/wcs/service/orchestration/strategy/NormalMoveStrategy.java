package com.warehouse.wcs.service.orchestration.strategy;

import com.warehouse.wcs.service.orchestration.StepBuilder;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.StrategyDecisionTrace;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.orchestration.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 移库策略 — 搬运AGV单步直达
 *
 * 存储区 A（HAS_RACK_GOODS） → 存储区 B（FREE）
 * 单步 CARRY，无需潜伏AGV和接驳位。
 */
@StrategyMetadata(
        displayName = "标准移库",
        description = "搬运AGV在存储区内单步移库",
        group = "builtin"
)
@Component
public class NormalMoveStrategy implements OrchestrationStrategy {
    @Autowired
    private StepBuilder stepBuilder = StepBuilder.defaults();


    private static final Logger log = LoggerFactory.getLogger(NormalMoveStrategy.class);

    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability("NormalMoveStrategy", false, true, false, 1, "MOVE");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();

        // 源位必须是 STORAGE
        // 目标位必须是 STORAGE
        // 期望状态由流向规则(MOVE.sourceExpect/targetExpect)控制，置空表示不校验
        if (ctx.getSourceZoneType() != null && ctx.getSourceZoneType() != ZoneType.STORAGE) {
            log.debug("[NormalMoveStrategy] 源位非存储区，跳过");
            ctx.addFailureReason("NormalMoveStrategy", "源位非存储区(当前=" + ctx.getSourceZoneType() + ")，仅支持STORAGE→STORAGE移库");
            if (trace != null) {
                trace.setFailureReason("源位非存储区");
                trace.setFailureDetail("期望=STORAGE, 实际=" + ctx.getSourceZoneType());
            }
            return null;
        }

        String stepId = StepBuilder.generateStepId();
        String aisle = ctx.getPositionService().getAisleCode(ctx.getSourceCode());

        // 期望状态由流向规则控制（置空则跳过校验），完成后源位/目标位状态为策略领域逻辑
        PositionState sourceExpect = ctx.getSourceExpectState();
        PositionState targetExpect = ctx.getTargetExpectState();

        TaskPlan plan = new TaskPlan(ctx.getTaskNo());
        plan.setTaskType(StrategyTaskTypeLabel.of(ctx.getTaskTypeLabel(), "", "移库"));
        plan.setFromCode(ctx.getSourceCode());
        plan.setToCode(ctx.getTargetCode());

        plan.addStep(StepBuilder.buildStep(ctx.getPositionService(),
                stepId, ctx.getTaskNo(), 1, StepType.CARRY,
                ctx.getSourceCode(), ctx.getTargetCode(),
                sourceExpect, targetExpect,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                stepBuilder.buildRequestData(stepId, StepType.CARRY,
                        ctx.getSourceCode(), ctx.getTargetCode()),
                aisle));

        // 追踪
        if (trace != null) {
            trace.setSearchScope("移库直达（源=" + ctx.getSourceCode() + ", 目标=" + ctx.getTargetCode() + ", 巷道=" + aisle + "）");
            List<StrategyDecisionTrace.StepSummary> steps = new ArrayList<>();
            steps.add(new StrategyDecisionTrace.StepSummary(1, "CARRY", ctx.getSourceCode(), ctx.getTargetCode(),
                    StepBuilder.stateLabel(sourceExpect) + "→FREE", StepBuilder.stateLabel(targetExpect) + "→HAS_RACK_GOODS"));
            ctx.traceSuccess(steps);
        }

        log.info("[NormalMoveStrategy] 移库编排成功: {} → {} (1步，搬运AGV直达)",
                ctx.getSourceCode(), ctx.getTargetCode());
        return plan;
    }
}
