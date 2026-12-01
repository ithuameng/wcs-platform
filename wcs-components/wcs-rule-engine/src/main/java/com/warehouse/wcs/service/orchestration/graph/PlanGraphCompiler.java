package com.warehouse.wcs.service.orchestration.graph;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.orchestration.StepBuilder;
import com.warehouse.wcs.service.position.PositionService;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 策略图编译器 —— 把可视化流程设计器产出的 PlanGraphDefinition（JSON）
 * 编译为执行器可直接消费的 {@link TaskStep} 步骤链。
 *
 * <p>语义与前端 {@code views/orchestration/compiler.ts} 保持一致：从唯一 START 出发沿主线
 * 推进（守卫走 pass 分支）并检测环路；VEHICLE_MOVE 产出车辆搬运步骤，
 * SIGNAL_WAIT / SIGNAL_WRITE 产出不占车辆的信号步骤。</p>
 *
 * <p>参数中的 {@code $key} 先按图级参数展开，未命中的再按运行期变量
 * （source / target / aisle / taskNo / direction）替换，仍未命中的原样保留。</p>
 */
public final class PlanGraphCompiler {

    /** 图级参数 / 运行期变量引用：$key */
    private static final Pattern VAR_PATTERN = Pattern.compile("\\$([A-Za-z_][A-Za-z0-9_.]*)");

    /** 会产出步骤的节点类型 */
    private static final Set<String> STEP_NODE_TYPES =
            new HashSet<>(Arrays.asList("VEHICLE_MOVE", "SIGNAL_WAIT", "SIGNAL_WRITE"));

    private PlanGraphCompiler() {
    }

    /**
     * 编译图定义。
     *
     * @param graph       图定义 JSON（PlanGraphDefinition）
     * @param taskNo      任务号（写入步骤）
     * @param ps          位置服务（区域合法性校验，可为 null 则跳过校验）
     * @param runtimeVars 运行期变量（$source / $target / $aisle 等）
     */
    public static CompileOutcome compile(JSONObject graph, String taskNo, PositionService ps,
                                         Map<String, String> runtimeVars) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        List<TaskStep> steps = new ArrayList<>();
        List<JSONObject> guards = new ArrayList<>();

        if (graph == null) {
            errors.add("图定义为空");
            return new CompileOutcome(false, steps, guards, errors, warnings);
        }

        if (isBlank(graph.getStr("strategyName"))) {
            errors.add("未填写「策略标识」");
        }
        if (isBlank(graph.getStr("displayName"))) {
            errors.add("未填写「策略名称」");
        }

        JSONArray graphParams = graph.getJSONArray("graphParams");

        Map<String, JSONObject> nodeById = new LinkedHashMap<>();
        JSONArray nodes = graph.getJSONArray("nodes");
        if (nodes != null) {
            for (Object o : nodes) {
                JSONObject n = asObj(o);
                if (n == null) {
                    continue;
                }
                String id = trimToNull(n.getStr("nodeId"));
                if (id != null) {
                    nodeById.put(id, n);
                }
            }
        }
        if (nodeById.isEmpty()) {
            errors.add("画布为空，请先添加节点");
        }

        Map<String, List<JSONObject>> outEdges = new LinkedHashMap<>();
        JSONArray edges = graph.getJSONArray("edges");
        if (edges != null) {
            for (Object o : edges) {
                JSONObject e = asObj(o);
                if (e == null) {
                    continue;
                }
                String src = e.getStr("source");
                String tgt = e.getStr("target");
                if (!nodeById.containsKey(src) || !nodeById.containsKey(tgt)) {
                    warnOnce(warnings, "存在悬空连线（端点节点已被删除）");
                    continue;
                }
                outEdges.computeIfAbsent(src, k -> new ArrayList<>()).add(e);
            }
        }

        List<JSONObject> starts = new ArrayList<>();
        List<JSONObject> ends = new ArrayList<>();
        for (JSONObject n : nodeById.values()) {
            String type = n.getStr("nodeType");
            if ("START".equals(type)) {
                starts.add(n);
            } else if ("END".equals(type)) {
                ends.add(n);
            }
        }
        if (starts.isEmpty()) {
            errors.add("缺少「任务触发」节点");
        } else if (starts.size() > 1) {
            errors.add("只允许一个「任务触发」节点");
        }
        if (ends.isEmpty()) {
            errors.add("缺少「编排结束」节点");
        }

        Set<String> visited = new HashSet<>();
        if (starts.size() == 1) {
            JSONObject cur = starts.get(0);
            int stepNo = 0;
            while (cur != null) {
                String nodeId = cur.getStr("nodeId");
                String nodeType = cur.getStr("nodeType");
                String label = nodeLabel(cur);

                if (!visited.add(nodeId)) {
                    errors.add("检测到环路：节点「" + label + "」被重复经过");
                    break;
                }
                if ("END".equals(nodeType)) {
                    break;
                }

                JSONObject params = cur.getJSONObject("params");
                if (params == null) {
                    params = new JSONObject();
                }

                if (STEP_NODE_TYPES.contains(nodeType)) {
                    stepNo++;
                    TaskStep step = buildStep(nodeType, params, graphParams, runtimeVars,
                            taskNo, stepNo, ps, label, errors);
                    if (step != null) {
                        steps.add(step);
                    }
                } else if ("GUARD".equals(nodeType)) {
                    JSONObject condition = params.getJSONObject("condition");
                    JSONArray rows = condition == null ? null : condition.getJSONArray("rows");
                    if (rows == null || rows.isEmpty()) {
                        errors.add("守卫「" + label + "」未配置条件");
                    }
                    JSONObject guard = new JSONObject();
                    guard.set("nodeId", nodeId);
                    guard.set("label", label);
                    guard.set("condition", condition);
                    guard.set("onFail", "fail".equalsIgnoreCase(params.getStr("failAction")) ? "fail" : "yield");
                    guards.add(guard);
                } else if ("TARGET_SEARCH".equals(nodeType)) {
                    warnOnce(warnings, "存在「查找目标位」节点，执行框架暂未接入，本次编译忽略");
                }

                List<JSONObject> outs = outEdges.getOrDefault(nodeId, Collections.emptyList());
                if ("GUARD".equals(nodeType)) {
                    JSONObject passEdge = null;
                    JSONObject failEdge = null;
                    for (JSONObject e : outs) {
                        if ("pass".equals(e.getStr("on"))) {
                            passEdge = e;
                        } else if ("fail".equals(e.getStr("on"))) {
                            failEdge = e;
                        }
                    }
                    if (passEdge == null) {
                        errors.add("守卫「" + label + "」缺少「条件满足」分支连线");
                    }
                    if (failEdge == null) {
                        errors.add("守卫「" + label + "」缺少「条件不满足」分支连线");
                    }
                    cur = passEdge == null ? null : nodeById.get(passEdge.getStr("target"));
                } else if (outs.isEmpty()) {
                    errors.add("节点「" + label + "」未连接到下一个节点");
                    cur = null;
                } else {
                    if (outs.size() > 1) {
                        warnOnce(warnings, "存在多出边节点，仅取第一条连线作为主线");
                    }
                    cur = nodeById.get(outs.get(0).getStr("target"));
                }
            }
        }

        for (JSONObject n : nodeById.values()) {
            if (!visited.contains(n.getStr("nodeId"))) {
                warnings.add("节点「" + nodeLabel(n) + "」不在主线路径上，不会被执行");
            }
        }
        if (steps.isEmpty() && starts.size() == 1 && !ends.isEmpty() && errors.isEmpty()) {
            warnings.add("当前链路不产出任何步骤");
        }

        return new CompileOutcome(errors.isEmpty(), steps, guards, errors, warnings);
    }

    private static TaskStep buildStep(String nodeType, JSONObject p, JSONArray graphParams,
                                      Map<String, String> runtimeVars, String taskNo, int stepNo,
                                      PositionService ps, String label, List<String> errors) {
        String stepId = StepBuilder.generateStepId();

        if ("VEHICLE_MOVE".equals(nodeType)) {
            String vehicleClass = trimToNull(p.getStr("vehicleClass"));
            String from = trimToNull(sub(p.getStr("fromPosition"), graphParams, runtimeVars));
            String to = trimToNull(sub(p.getStr("toPosition"), graphParams, runtimeVars));
            boolean missing = false;
            if (vehicleClass == null) {
                errors.add("步骤「" + label + "」未选择车辆类型");
                missing = true;
            }
            if (from == null) {
                errors.add("步骤「" + label + "」未选择起点位置");
                missing = true;
            }
            if (to == null) {
                errors.add("步骤「" + label + "」未选择目标位置");
                missing = true;
            }
            if (missing) {
                return null;
            }

            PositionState expectFrom = stateOf(p.getStr("expectFromState"));
            PositionState expectTo = stateOf(p.getStr("expectToState"));
            PositionState afterFrom = stateOf(p.getStr("afterFromState"));
            PositionState afterTo = stateOf(p.getStr("afterToState"));
            Integer maxHeight = intOf(p.get("maxHeight"));
            String aisle = trimToNull(sub(p.getStr("storageAisleCode"), graphParams, runtimeVars));

            if (ps != null) {
                StepBuilder.validateZone(ps, from, afterFrom, stepNo, "afterFrom");
                StepBuilder.validateZone(ps, to, afterTo, stepNo, "afterTo");
            }

            String requestData = maxHeight == null
                    ? StepBuilder.buildRequestData(stepId, vehicleClass, from, to)
                    : StepBuilder.buildRequestData(stepId, vehicleClass, from, to, maxHeight);

            return new TaskStep(stepId, taskNo, stepNo, StepKind.VEHICLE_MOVE, vehicleClass, null,
                    from, to, expectFrom, expectTo, afterFrom, afterTo,
                    requestData, null, null, aisle);
        }

        if ("SIGNAL_WAIT".equals(nodeType)) {
            String device = trimToNull(sub(p.getStr("device"), graphParams, runtimeVars));
            String tag = trimToNull(sub(p.getStr("tag"), graphParams, runtimeVars));
            String timeout = trimToNull(sub(p.getStr("timeout"), graphParams, runtimeVars));
            boolean missing = false;
            if (device == null) {
                errors.add("信号等待「" + label + "」未选择 PLC 设备");
                missing = true;
            }
            if (tag == null) {
                errors.add("信号等待「" + label + "」未填写信号点");
                missing = true;
            }
            if (timeout == null) {
                errors.add("信号等待「" + label + "」未填写超时时长(ms)");
                missing = true;
            }
            if (missing) {
                return null;
            }

            JSONObject cfg = new JSONObject();
            cfg.set("device", device);
            cfg.set("tag", tag);
            cfg.set("expect", sub(p.getStr("expect"), graphParams, runtimeVars));
            cfg.set("mode", defaultIfBlank(p.getStr("mode"), "LEVEL"));
            cfg.set("timeout", timeout);
            cfg.set("onTimeout", defaultIfBlank(p.getStr("onTimeout"), "SUSPEND"));
            cfg.set("fanout", Boolean.TRUE.equals(p.getBool("fanout")));

            return new TaskStep(stepId, taskNo, stepNo, StepKind.SIGNAL_WAIT, null, cfg.toString(),
                    null, null, null, null, null, null, null, null, null, null);
        }

        if ("SIGNAL_WRITE".equals(nodeType)) {
            String device = trimToNull(sub(p.getStr("device"), graphParams, runtimeVars));
            String tag = trimToNull(sub(p.getStr("tag"), graphParams, runtimeVars));
            String value = trimToNull(sub(p.getStr("value"), graphParams, runtimeVars));
            boolean missing = false;
            if (device == null) {
                errors.add("信号写入「" + label + "」未选择 PLC 设备");
                missing = true;
            }
            if (tag == null) {
                errors.add("信号写入「" + label + "」未填写信号点");
                missing = true;
            }
            if (value == null) {
                errors.add("信号写入「" + label + "」未填写写入值");
                missing = true;
            }
            if (missing) {
                return null;
            }

            JSONObject cfg = new JSONObject();
            cfg.set("device", device);
            cfg.set("tag", tag);
            cfg.set("value", value);
            cfg.set("pulseMs", intOf(p.get("pulseMs")));
            cfg.set("verify", Boolean.TRUE.equals(p.getBool("verify")));

            return new TaskStep(stepId, taskNo, stepNo, StepKind.SIGNAL_WRITE, null, cfg.toString(),
                    null, null, null, null, null, null, null, null, null, null);
        }

        return null;
    }

    /** 变量替换：图级参数优先，其次运行期变量，未命中保留原样 */
    private static String sub(String value, JSONArray graphParams, Map<String, String> runtimeVars) {
        if (value == null || value.indexOf('$') < 0) {
            return value;
        }
        return VAR_PATTERN.matcher(value).replaceAll(mr -> {
            String key = mr.group(1);
            String hit = graphParamValue(graphParams, key);
            if (hit == null && runtimeVars != null) {
                hit = runtimeVars.get(key);
            }
            return Matcher.quoteReplacement(hit != null ? hit : mr.group(0));
        });
    }

    private static String graphParamValue(JSONArray graphParams, String key) {
        if (graphParams == null || key == null) {
            return null;
        }
        for (Object o : graphParams) {
            JSONObject item = asObj(o);
            if (item == null || !key.equals(item.getStr("key"))) {
                continue;
            }
            String v = item.getStr("value");
            return isBlank(v) ? null : v;
        }
        return null;
    }

    private static void warnOnce(List<String> warnings, String message) {
        if (!warnings.contains(message)) {
            warnings.add(message);
        }
    }

    private static JSONObject asObj(Object o) {
        if (o instanceof JSONObject) {
            return (JSONObject) o;
        }
        if (o instanceof Map) {
            return new JSONObject((Map<?, ?>) o);
        }
        return null;
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static String defaultIfBlank(String s, String def) {
        return isBlank(s) ? def : s.trim();
    }

    private static PositionState stateOf(String s) {
        String t = trimToNull(s);
        if (t == null) {
            return null;
        }
        try {
            return PositionState.valueOf(t);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Integer intOf(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof Number) {
            return ((Number) v).intValue();
        }
        String t = trimToNull(String.valueOf(v));
        if (t == null) {
            return null;
        }
        try {
            return Integer.valueOf(t);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String nodeLabel(JSONObject n) {
        String label = trimToNull(n.getStr("label"));
        return label != null ? label : String.valueOf(n.getStr("nodeId"));
    }
}
