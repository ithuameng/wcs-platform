package com.warehouse.wcs.service.orchestration.graph;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.entity.OrchestrationGraphEntity;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.StrategyDecisionTrace;
import com.warehouse.wcs.model.StrategyDecisionTrace.StepSummary;
import com.warehouse.wcs.model.TaskStep;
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
 */
public class GraphBasedStrategy implements OrchestrationStrategy {

    private static final Logger log = LoggerFactory.getLogger(GraphBasedStrategy.class);

    private final OrchestrationGraphEntity entity;

    public GraphBasedStrategy(OrchestrationGraphEntity entity) {
        this.entity = Objects.requireNonNull(entity, "策略图实体不能为空");
    }

    public String getStrategyName() {
        return entity.getStrategyName();
    }

    public OrchestrationGraphEntity getEntity() {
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

        CompileOutcome outcome = PlanGraphCompiler.compile(graph, ctx.getTaskNo(),
                ctx.getPositionService(), runtimeVars(ctx));
        if (!outcome.isOk()) {
            return fail(ctx, "策略图编译失败", outcome.errorSummary());
        }
        for (String warning : outcome.getWarnings()) {
            log.debug("策略图[{}]编译告警：{}", entity.getStrategyName(), warning);
        }

        GuardResult guard = evaluateGuards(outcome.getGuards(), ctx);
        if (!guard.passed) {
            return fail(ctx, "fail".equals(guard.onFail) ? "守卫不通过（配置为直接失败）" : "守卫不通过",
                    "守卫「" + guard.label + "」条件不满足");
        }

        if (outcome.getSteps().isEmpty()) {
            return fail(ctx, "策略图未产出任何步骤", null);
        }

        TaskPlan plan = new TaskPlan(ctx.getTaskNo());
        plan.setTaskType(StrategyTaskTypeLabel.of(ctx.getTaskTypeLabel(), "", label()));
        plan.setFromCode(ctx.getSourceCode());
        plan.setToCode(ctx.getTargetCode());
        for (TaskStep step : outcome.getSteps()) {
            plan.addStep(step);
        }

        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();
        if (trace != null) {
            trace.setSearchScope("策略图「" + label() + "」(" + outcome.getSteps().size() + " 步)");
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

    private Map<String, String> runtimeVars(OrchestrationContext ctx) {
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("source", ctx.getSourceCode());
        vars.put("target", ctx.getTargetCode());
        vars.put("aisle", ctx.getStorageAisleCode());
        vars.put("taskNo", ctx.getTaskNo());
        vars.put("direction", ctx.getTaskDirection());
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

    private GuardResult evaluateGuards(List<JSONObject> guards, OrchestrationContext ctx) {
        GuardResult result = new GuardResult();
        for (JSONObject guard : guards) {
            if (evalCondition(guard.getJSONObject("condition"), ctx)) {
                continue;
            }
            result.passed = false;
            result.label = guard.getStr("label", String.valueOf(guard.getStr("nodeId")));
            result.onFail = guard.getStr("onFail", "yield");
            return result;
        }
        return result;
    }

    private boolean evalCondition(JSONObject condition, OrchestrationContext ctx) {
        if (condition == null) {
            return true;
        }
        JSONArray rows = condition.getJSONArray("rows");
        if (rows == null || rows.isEmpty()) {
            return true;
        }
        boolean orLogic = "OR".equalsIgnoreCase(condition.getStr("logic", "AND"));
        for (Object o : rows) {
            if (!(o instanceof JSONObject)) {
                continue;
            }
            boolean matched = evalRow((JSONObject) o, ctx);
            if (orLogic && matched) {
                return true;
            }
            if (!orLogic && !matched) {
                return false;
            }
        }
        return !orLogic;
    }

    private boolean evalRow(JSONObject row, OrchestrationContext ctx) {
        String actual = resolveField(row.getStr("field"), ctx);
        String expected = row.getStr("value");
        String op = row.getStr("op", "eq");
        switch (op) {
            case "eq":
                return Objects.equals(actual, expected);
            case "ne":
                return !Objects.equals(actual, expected);
            case "in":
                if (actual == null || expected == null) {
                    return false;
                }
                for (String part : expected.split(",")) {
                    if (actual.equals(part.trim())) {
                        return true;
                    }
                }
                return false;
            case "notEmpty":
                return actual != null && !actual.trim().isEmpty();
            case "isEmpty":
                return actual == null || actual.trim().isEmpty();
            case "isTrue":
                return "true".equalsIgnoreCase(actual);
            case "isFalse":
                return !"true".equalsIgnoreCase(actual);
            default:
                return false;
        }
    }

    /** 解析守卫字段当前值（变量名与前端 nodeCatalog 的 conditionFields 一致） */
    private String resolveField(String field, OrchestrationContext ctx) {
        if (field == null) {
            return null;
        }
        switch (field) {
            case "direction":
                return ctx.getTaskDirection();
            case "source.zoneType":
                return valueName(ctx.getSourceZoneType());
            case "target.zoneType":
                return valueName(ctx.getTargetZoneType());
            case "source.state":
                return valueName(ctx.getSourceExpectState());
            case "target.state":
                return valueName(ctx.getTargetExpectState());
            case "source.hasRackGoods":
                return String.valueOf("HAS_RACK_GOODS".equals(valueName(ctx.getSourceExpectState())));
            case "target.hasRackGoods":
                return String.valueOf("HAS_RACK_GOODS".equals(valueName(ctx.getTargetExpectState())));
            case "target.isStorage":
                return String.valueOf("STORAGE".equals(valueName(ctx.getTargetZoneType())));
            case "hasTargetCode":
                return String.valueOf(ctx.getTargetCode() != null && !ctx.getTargetCode().trim().isEmpty());
            case "storageAisleCode":
                return ctx.getStorageAisleCode();
            case "taskType":
                return ctx.getTaskTypeLabel();
            default:
                return null;
        }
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
    }
}
