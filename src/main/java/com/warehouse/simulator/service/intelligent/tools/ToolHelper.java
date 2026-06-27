package com.warehouse.simulator.service.intelligent.tools;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.*;

import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 工具辅助方法（v3.10）
 * <p>
 * 为所有 AiTool 实现类提供共享的静态/实例辅助方法。
 * 所有原本在 AiService 中的 private helper 方法迁移至此。
 */
@Component
public class ToolHelper {

    /** 推断任务整体状态 */
    public static String inferPlanStatus(TaskPlan plan) {
        List<TaskStep> steps = plan.getAllSteps();
        if (steps == null || steps.isEmpty()) return "PENDING";
        boolean hasFailed = false, hasExecuting = false, allDone = true;
        for (TaskStep s : steps) {
            StepStatus st = s.getStatus();
            if (st == StepStatus.FAILED) hasFailed = true;
            if (st == StepStatus.EXECUTING) hasExecuting = true;
            if (st != StepStatus.DONE) allDone = false;
        }
        if (hasFailed) return "FAILED";
        if (hasExecuting) return "EXECUTING";
        if (allDone) return "DONE";
        return "PENDING";
    }

    /** 构建任务 JSON（用于 query_tasks 等） */
    public static JSONObject buildTaskJson(TaskPlan plan, String st) {
        JSONObject item = new JSONObject();
        item.set("taskNo", plan.getTaskNo());
        item.set("taskType", plan.getTaskType());
        item.set("status", st);
        item.set("fromCode", plan.getFromCode());
        item.set("toCode", plan.getToCode());
        item.set("stepIndex", plan.getCurrentStepIndex());
        item.set("totalSteps", plan.getTotalSteps());
        List<TaskStep> steps = plan.getAllSteps();
        if (steps != null) {
            JSONArray arr = new JSONArray();
            for (TaskStep step : steps) {
                JSONObject s = new JSONObject();
                s.set("stepNo", step.getStepNo());
                s.set("stepType", step.getStepType().name());
                s.set("status", step.getStatus().name());
                s.set("fromPosition", step.getFromPosition());
                s.set("toPosition", step.getToPosition());
                s.set("assignedAgvId", step.getAssignedAgvId());
                s.set("failReason", step.getFailReason());
                arr.add(s);
            }
            item.set("steps", arr);
        }
        return item;
    }

    /** 安全获取 boolean 参数 */
    public static boolean getBoolArg(JSONObject args, String key, boolean def) {
        Object v = args.get(key);
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof String) return Boolean.parseBoolean((String) v);
        return def;
    }

    /** JSONArray → List&lt;String&gt; */
    @SuppressWarnings("unchecked")
    public static List<String> toStrList(JSONArray arr) {
        if (arr == null || arr.isEmpty()) return new ArrayList<>();
        List<String> list = new ArrayList<>();
        for (int i = 0; i < arr.size(); i++) {
            list.add(arr.getStr(i));
        }
        return list;
    }

    /** 校验策略链名称是否合法 */
    public static String validateChainNames(List<String> chain, String chainLabel, Set<String> validNames) {
        if (chain == null || chain.isEmpty()) return null;
        for (String name : chain) {
            if (!validNames.contains(name)) {
                return "{\"error\": \"" + chainLabel + "中的策略 '" + name + "' 未注册。请先调用 list_custom_strategies 确认可用策略名，或先创建该自定义策略。\"}";
            }
        }
        return null;
    }

    /** 构建场景详情 JSON */
    public static JSONObject buildSceneDetail(SceneConfig scene) {
        JSONObject detail = new JSONObject();
        detail.set("sceneCode", scene.getSceneCode());
        detail.set("sceneName", scene.getSceneName());
        detail.set("description", scene.getDescription());
        detail.set("latentEnabled", scene.isLatentEnabled());
        detail.set("carryEnabled", scene.isCarryEnabled());
        detail.set("inboundEnabled", scene.isInboundEnabled());
        detail.set("outboundEnabled", scene.isOutboundEnabled());
        detail.set("moveEnabled", scene.isMoveEnabled());
        detail.set("replenishEnabled", scene.isReplenishEnabled());
        detail.set("dockStrategy", scene.getDockStrategy().name());
        detail.set("globalDirect", scene.isGlobalDirect());
        detail.set("directAisles", scene.getDirectAisles());
        detail.set("orderPoolEnabled", scene.isOrderPoolEnabled());
        detail.set("accumulationSeconds", scene.getAccumulationSeconds());
        detail.set("maxActiveChannels", scene.getMaxActiveChannels());
        detail.set("replenishAutoStart", scene.isReplenishAutoStart());
        detail.set("replenishThreshold", scene.getReplenishThreshold());
        detail.set("replenishIntervalSec", scene.getReplenishIntervalSec());
        detail.set("aislePriorityEnabled", scene.isAislePriorityEnabled());
        detail.set("aislePriorityMaxWaitMs", scene.getAislePriorityMaxWaitMs());
        detail.set("hotAisleEnabled", scene.isHotAisleEnabled());
        detail.set("highPriorityAisles", scene.getHighPriorityAisles());
        detail.set("hotAisleBoostFactor", scene.getHotAisleBoostFactor());
        detail.set("inboundStrategyChain", String.join(",", scene.getInboundStrategyChain()));
        detail.set("outboundStrategyChain", String.join(",", scene.getOutboundStrategyChain()));
        detail.set("replenishStrategyChain", String.join(",", scene.getReplenishStrategyChain()));
        detail.set("moveStrategyChain", String.join(",", scene.getMoveStrategyChain()));
        return detail;
    }

    /** 比较两个字段值，不同则加入 diffs */
    public static void compareField(JSONArray diffs, String field, Object v1, Object v2) {
        if (!Objects.equals(String.valueOf(v1), String.valueOf(v2))) {
            JSONObject d = new JSONObject();
            d.set("field", field);
            d.set("scene1Value", v1);
            d.set("scene2Value", v2);
            diffs.add(d);
        }
    }

    /** 查找任务中第一个 EXECUTING 状态的步骤 */
    public static TaskStep findExecutingStep(TaskPlan plan) {
        for (TaskStep step : plan.getAllSteps()) {
            if (step.getStatus() == StepStatus.EXECUTING) {
                return step;
            }
        }
        return null;
    }
}
