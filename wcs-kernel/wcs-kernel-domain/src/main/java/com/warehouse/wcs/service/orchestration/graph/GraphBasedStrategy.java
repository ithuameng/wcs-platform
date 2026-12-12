package com.warehouse.wcs.service.orchestration.graph;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.kernel.model.OrchestrationGraphView;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.StrategyDecisionTrace;
import com.warehouse.wcs.model.StrategyDecisionTrace.StepSummary;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.config.spi.AisleDockProvider;
import com.warehouse.wcs.service.orchestration.OrchestrationContext;
import com.warehouse.wcs.service.orchestration.OrchestrationStrategy;
import com.warehouse.wcs.service.orchestration.StepBuilder;
import com.warehouse.wcs.service.orchestration.StrategyTaskTypeLabel;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 图策略 —— 把 t_orchestration_graph 中可视化编排的图定义作为一条编排策略执行。
 *
 * <p>由 {@code StrategyChainFactory} 在场景策略链按名解析时按需创建，
 * 每次构建绑定一张具体的图，因此无需为每个策略编写 Java 类。</p>
 *
 * <p>执行流程：解析 payload → {@link PlanGraphCompiler} 编译为步骤链 → 守卫求值 →
 * 组装 {@link TaskPlan} → 记录追踪。任一环节失败均返回 null 并写入失败原因，
 * 由编排器决定是否尝试策略链中的下一条策略。</p>
 *
 * <p>守卫求值已下沉到 {@link GuardExpressionEngine}（SpEL）：
 * 条件既可直接写 EL 文本（{@code condition.expression}），
 * 也可由前端结构化条件行（{@code condition.rows}）编译而来，不再硬编码字段 switch。</p>
 */
public class GraphBasedStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(GraphBasedStrategy.class);

    private final OrchestrationGraphView entity;

    /** 接驳位配置提供者（「接驳位配置」搜索规则使用，可为 null） */
    private final AisleDockProvider aisleDockProvider;

    /** 子流程解析器（SUB_CHAIN 节点内联展开使用，可为 null） */
    private final SubChainResolver subChainResolver;

    /** 宿主注入的步骤构建器（robotTag / 点位映射扩展点） */
    private final StepBuilder stepBuilder;

    public GraphBasedStrategy(OrchestrationGraphView entity) {
        this(entity, null, null, StepBuilder.defaults());
    }

    public GraphBasedStrategy(OrchestrationGraphView entity, AisleDockProvider aisleDockProvider) {
        this(entity, aisleDockProvider, null, StepBuilder.defaults());
    }

    public GraphBasedStrategy(OrchestrationGraphView entity, AisleDockProvider aisleDockProvider,
                              SubChainResolver subChainResolver) {
        this(entity, aisleDockProvider, subChainResolver, StepBuilder.defaults());
    }

    public GraphBasedStrategy(OrchestrationGraphView entity, AisleDockProvider aisleDockProvider,
                              SubChainResolver subChainResolver, StepBuilder stepBuilder) {
        this.entity = Objects.requireNonNull(entity, "策略图实体不能为空");
        this.aisleDockProvider = aisleDockProvider;
        this.subChainResolver = subChainResolver;
        this.stepBuilder = stepBuilder == null ? StepBuilder.defaults() : stepBuilder;
    }

    public String getStrategyName() {
        return entity.getStrategyName();
    }

    public OrchestrationGraphView getEntity() {
        return entity;
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        JSONObject graph;
        try {
            graph = JSONUtil.parseObj(entity.getPayload());
        } catch (Exception e) {
            return fail(ctx, "图定义解析失败", e.getMessage());
        }

        // 编排期资源搜索会话：TARGET_SEARCH 节点会在此会话内 findAndLock，失败时必须回滚解锁
        PositionSearch search = PositionSearch.of(ctx.getPositionService(), ctx.getTaskNo(),
                aisleDockProvider, ctx.getStorageAisleCode(), ctx.getStorageRowNo());
        CompileOutcome outcome;
        try {
            outcome = PlanGraphCompiler.compile(graph, ctx.getTaskNo(),
                    ctx.getPositionService(), runtimeVars(ctx), search, subChainResolver, stepBuilder);
        } catch (RuntimeException e) {
            search.releaseAll();
            return fail(ctx, "策略图编译异常", e.getMessage());
        }
        if (!outcome.isOk()) {
            // 编译失败时锁已在 compile 内部回滚，这里再做一次幂等兜底
            outcome.releaseSearchLocks();
            return fail(ctx, "策略图编译失败", outcome.errorSummary());
        }
        for (String warning : outcome.getWarnings()) {
            log.debug("策略图[{}]编译告警：{}", entity.getStrategyName(), warning);
        }

        GuardResult guard = evaluateGuards(outcome.getGuards(), ctx);
        if (!guard.passed) {
            // 让位给策略链的下一条策略前，必须释放本次编排期占用的库位
            outcome.releaseSearchLocks();
            String detail = guard.expressionError != null
                    ? "守卫「" + guard.label + "」表达式错误：" + guard.expressionError
                    : "守卫「" + guard.label + "」条件不满足";
            return fail(ctx, "fail".equals(guard.onFail) ? "守卫不通过（配置为直接失败）" : "守卫不通过", detail);
        }

        if (outcome.getSteps().isEmpty()) {
            outcome.releaseSearchLocks();
            return fail(ctx, "策略图未产出任何步骤", null);
        }

        TaskPlan plan = new TaskPlan(ctx.getTaskNo());
        // 任务类型标签 = 场景流向规则配置的标签 + 图级后缀（如"(纯潜伏)"），未配置标签时退回图显示名
        plan.setTaskType(StrategyTaskTypeLabel.of(ctx.getTaskTypeLabel(),
                graph.getStr("taskLabelSuffix", ""), label()));
        plan.setFromCode(ctx.getSourceCode());
        plan.setToCode(ctx.getTargetCode());
        for (TaskStep step : outcome.getSteps()) {
            plan.addStep(step);
        }

        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();
        if (trace != null) {
            trace.setSearchScope("策略图「" + label() + "」(" + outcome.getSteps().size() + " 步"
                    + (outcome.getLockedCount() > 0 ? "，编排期预锁 " + outcome.getLockedCount() + " 个库位" : "")
                    + ")");
            // 版本快照：记录本次编排锁定的图版本（编辑期 entity 已加载，全程使用该版本）
            trace.setGraphCode(entity.getGraphCode());
            trace.setGraphVersion(entity.getVersion());
        }
        ctx.traceSuccess(buildSummaries(outcome.getSteps()));

        log.debug("策略图[{}]编排完成：{} 步", entity.getStrategyName(), outcome.getSteps().size());
        return plan;
    }

    private TaskPlan fail(OrchestrationContext ctx, String reason, String detail) {
        String message = reason + (detail == null || detail.trim().isEmpty() ? "" : "：" + detail);
        ctx.addFailureReason(entity.getStrategyName(), message);
        ctx.traceFailure(reason, detail);
        log.warn("策略图[{}]编排失败：{}", entity.getStrategyName(), message);
        return null;
    }

    /**
     * 运行期变量：图节点里用 {@code $名字} 引用，编译期替换为真实值。
     *
     * <p>与手写策略一一对应的变量：{@code $source/$target/$aisle/$taskNo/$direction}
     * 为位置与流向；{@code $rowNo} 为存储排号；
     * {@code $sourceExpect/$targetExpect} 为流向规则的作业前校验状态；
     * {@code $sourceAfter/$targetAfter} 为流向规则的作业后状态（入库保留空架 / 出库清空等）；
     * {@code $sourceZone/$targetZone} 为库区编码；{@code $taskType} 为任务类型标签。</p>
     */
    private Map<String, String> runtimeVars(OrchestrationContext ctx) {
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("source", ctx.getSourceCode());
        vars.put("target", ctx.getTargetCode());
        vars.put("aisle", ctx.getStorageAisleCode());
        vars.put("taskNo", ctx.getTaskNo());
        vars.put("direction", ctx.getTaskDirection());
        vars.put("rowNo", ctx.getStorageRowNo() == null ? null : String.valueOf(ctx.getStorageRowNo()));
        vars.put("sourceExpect", valueName(ctx.getSourceExpectState()));
        vars.put("targetExpect", valueName(ctx.getTargetExpectState()));
        vars.put("sourceAfter", valueName(ctx.getSourceAfterState()));
        vars.put("targetAfter", valueName(ctx.getTargetAfterState()));
        vars.put("sourceZone", valueName(ctx.getSourceZoneType()));
        vars.put("targetZone", valueName(ctx.getTargetZoneType()));
        vars.put("taskType", ctx.getTaskTypeLabel());
        return vars;
    }

    private List<StepSummary> buildSummaries(List<TaskStep> steps) {
        List<StepSummary> summaries = new ArrayList<>();
        for (TaskStep step : steps) {
            String type = step.getKind() == StepKind.VEHICLE_MOVE
                    ? String.valueOf(step.getVehicleClass())
                    : step.getKind().name();
            summaries.add(new StepSummary(
                    step.getStepNo(),
                    type,
                    step.getFromPosition(),
                    step.getToPosition(),
                    StepBuilder.stateLabel(step.getExpectFromState()) + "→" + StepBuilder.stateLabel(step.getAfterFromState()),
                    StepBuilder.stateLabel(step.getExpectToState()) + "→" + StepBuilder.stateLabel(step.getAfterToState())));
        }
        return summaries;
    }

    /**
     * 守卫求值 —— 交由 {@link GuardExpressionEngine}（SpEL）执行，
     * 字段名直接作为 {@link GuardVars} 属性路径，不再枚举字段 switch。
     */
    private GuardResult evaluateGuards(List<JSONObject> guards, OrchestrationContext ctx) {
        GuardResult result = new GuardResult();
        if (guards == null || guards.isEmpty()) {
            return result;
        }
        GuardVars vars = buildGuardVars(ctx);
        for (JSONObject guard : guards) {
            boolean matched;
            try {
                matched = GuardExpressionEngine.evaluate(guard.getJSONObject("condition"), vars);
            } catch (IllegalArgumentException ex) {
                result.passed = false;
                result.label = guard.getStr("label", String.valueOf(guard.getStr("nodeId")));
                result.onFail = guard.getStr("onFail", "yield");
                result.expressionError = ex.getMessage();
                return result;
            }
            if (matched) {
                continue;
            }
            result.passed = false;
            result.label = guard.getStr("label", String.valueOf(guard.getStr("nodeId")));
            result.onFail = guard.getStr("onFail", "yield");
            return result;
        }
        return result;
    }

    /** 把编排上下文装配为守卫变量空间（数据绑定职责，字段语义仍是白名单） */
    private GuardVars buildGuardVars(OrchestrationContext ctx) {
        GuardVars.PosRef source = new GuardVars.PosRef(
                valueName(ctx.getSourceZoneType()),
                valueName(ctx.getSourceExpectState()),
                "HAS_RACK_GOODS".equals(valueName(ctx.getSourceExpectState())),
                "STORAGE".equals(valueName(ctx.getSourceZoneType())));
        GuardVars.PosRef target = new GuardVars.PosRef(
                valueName(ctx.getTargetZoneType()),
                valueName(ctx.getTargetExpectState()),
                "HAS_RACK_GOODS".equals(valueName(ctx.getTargetExpectState())),
                "STORAGE".equals(valueName(ctx.getTargetZoneType())));
        boolean hasTargetCode = ctx.getTargetCode() != null && !ctx.getTargetCode().trim().isEmpty();
        return new GuardVars(ctx.getTaskDirection(), ctx.getStorageAisleCode(),
                ctx.getTaskTypeLabel(), hasTargetCode, source, target);
    }

    private static String valueName(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Enum) {
            return ((Enum<?>) value).name();
        }
        return String.valueOf(value);
    }

    private String label() {
        String display = entity.getDisplayName();
        return display == null || display.trim().isEmpty() ? entity.getStrategyName() : display.trim();
    }

    /** 守卫求值结果 */
    private static final class GuardResult {
        private boolean passed = true;
        private String label;
        private String onFail = "yield";
        /** 表达式语法/求值错误信息（非空时 detail 优先展示） */
        private String expressionError;
    }
}
