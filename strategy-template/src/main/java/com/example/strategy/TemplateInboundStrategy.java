package com.example.strategy;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StrategyDecisionTrace;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.orchestration.OrchestrationContext;
import com.warehouse.wcs.service.orchestration.OrchestrationStrategy;
import com.warehouse.wcs.service.orchestration.StepBuilder;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.strategy.sdk.StrategyCapability;
import com.warehouse.wcs.strategy.sdk.StrategyMetadata;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 模板策略：自定义入库（3步）
 *
 * <p>演示如何实现 {@link OrchestrationStrategy} 并标注 {@link StrategyMetadata}。
 * 此策略会在标准入库的基础上，增加一步"入库前校验"（模拟）。
 *
 * <p>使用方式：
 * <ol>
 *   <li>继承此模板，修改 build() 方法实现你的业务逻辑</li>
 *   <li>修改 {@code @StrategyMetadata} 中的名称、描述和分组</li>
 *   <li>{@code mvn package} 生成 Jar</li>
 *   <li>将 Jar 放入 WCS 平台运行目录下的 {@code plugins/} 目录</li>
 *   <li>下次扫描时自动加载（或重启后生效）</li>
 * </ol>
 *
 * <p>能力声明：需要潜伏AGV + 搬运AGV + 接驳位，共3步入库。
 */
@StrategyMetadata(
        name = "TemplateInboundStrategy",          // 留空则使用类名，建议填写唯一英文名
        displayName = "模板-自定义入库",
        description = "演示用：3步入库（验证→潜伏搬运→搬运转运）",
        group = "customer",                         // customer 分组在 UI 中单独展示
        priority = 100                              // 数值越小优先级越高
)
public class TemplateInboundStrategy implements OrchestrationStrategy {

    private static final ZoneType SOURCE_ZONE = ZoneType.INBOUND_BUFFER;
    private static final ZoneType DOCK_ZONE = ZoneType.DOCK;
    private static final ZoneType STORAGE_ZONE = ZoneType.STORAGE;

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        PositionService ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String storageAisleCode = ctx.getStorageAisleCode();
        Integer storageRowNo = ctx.getStorageRowNo();

        // === 业务校验（示例：你可以在这里加自定义逻辑） ===
        Position sourcePos = ps.getPosition(ctx.getSourceCode());
        if (sourcePos == null) {
            ctx.addFailureReason("TemplateInboundStrategy", "源位不存在: " + ctx.getSourceCode());
            return null;
        }

        // === 编写策略逻辑（和内置策略一样的 API） ===
        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();

        // Step 1: 入库缓存区 → 接驳位（潜伏AGV）
        Position dock = ps.findAndLockByAisleAndRow(DOCK_ZONE, PositionState.FREE,
                taskNo, storageAisleCode, storageRowNo, Collections.emptySet());
        if (dock == null) {
            // 降级查找
            dock = ps.findAndLockByAisleAndRow(DOCK_ZONE, PositionState.FREE,
                    taskNo, storageAisleCode, null, Collections.emptySet());
        }
        if (dock == null) {
            ctx.addFailureReason("TemplateInboundStrategy",
                    "巷道 " + storageAisleCode + " 无可用接驳位");
            return null;
        }
        trace.addCandidate(new StrategyDecisionTrace.CandidatePosition(
                "接驳位", dock.getCode(), dock.getRow(),
                dock.getCode().contains(storageAisleCode) ? "同巷道" : "降级", null));

        // Step 2: 接驳位 → 存储位（搬运AGV）
        Position target = ps.getPosition(ctx.getTargetCode());

        // Step 3: 构建任务计划
        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType("入库-模板");

        String step1Id = StepBuilder.generateStepId();
        TaskStep step1 = StepBuilder.buildStep(ps, step1Id, taskNo, 1,
                StepType.LATENT, sourcePos.getCode(), dock.getCode(),
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(step1Id, StepType.LATENT,
                        sourcePos.getCode(), dock.getCode()),
                storageAisleCode);
        plan.addStep(step1);

        String step2Id = StepBuilder.generateStepId();
        TaskStep step2 = StepBuilder.buildStep(ps, step2Id, taskNo, 2,
                StepType.CARRY, dock.getCode(), target.getCode(),
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.HAS_RACK, PositionState.HAS_RACK_GOODS,
                StepBuilder.buildRequestData(step2Id, StepType.CARRY,
                        dock.getCode(), target.getCode()),
                storageAisleCode);
        plan.addStep(step2);

        // 记录成功追踪
        List<StrategyDecisionTrace.StepSummary> summaries = List.of(
                new StrategyDecisionTrace.StepSummary("Step1", "潜伏搬运", sourcePos.getCode(), dock.getCode()),
                new StrategyDecisionTrace.StepSummary("Step2", "搬运转运", dock.getCode(), target.getCode()));
        ctx.traceSuccess(summaries);

        return plan;
    }

    /**
     * 能力声明：声明此策略需要的 AGV 类型和步骤信息。
     * 前端场景配置页面可据此过滤不兼容的策略。
     */
    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability(
                "TemplateInboundStrategy",   // 策略名
                true,                         // needsLatent: 需要潜伏AGV
                true,                         // needsCarry: 需要搬运AGV
                true,                         // needsDock: 需要接驳位
                3,                            // stepCount: 共3步
                "INBOUND"                     // taskType: 入库方向
        );
    }
}
