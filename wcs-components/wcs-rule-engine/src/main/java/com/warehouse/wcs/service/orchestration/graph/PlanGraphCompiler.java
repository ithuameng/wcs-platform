package com.warehouse.wcs.service.orchestration.graph;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.orchestration.StepBuilder;
import com.warehouse.wcs.service.position.PositionService;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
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

    /** 子流程节点类型：把另一张启用中的策略图内联到当前位置 */
    public static final String SUB_CHAIN = "SUB_CHAIN";

    /** 内联展开时挂在节点上的引用链（用于循环引用检测，仅存在于编译期副本，不会落库） */
    private static final String CHAIN_TRACE_KEY = "__chainTrace";

    /** 子流程最大嵌套层级 */
    private static final int MAX_SUB_CHAIN_DEPTH = 10;

    /** 内联展开的最大轮次（防止异常配置导致死循环） */
    private static final int MAX_EXPAND_ROUNDS = 200;

    private PlanGraphCompiler() {
    }

    /**
     * 编译图定义（编排期）。
     *
     * <p>{@code ps} 非空时，{@code TARGET_SEARCH} 节点会在编译期真正执行 {@code findAndLock}
     * 搜索并锁定中间库位（与手写 Java 策略在 build() 里搜索的语义一致）；
     * {@code ps} 为空时（编译预览）只解析结构，不查库、不锁位。</p>
     *
     * @param graph       图定义 JSON（PlanGraphDefinition）
     * @param taskNo      任务号（写入步骤）
     * @param ps          位置服务（区域合法性校验 + 资源搜索；null 则跳过校验且不执行搜索）
     * @param runtimeVars 运行期变量（$source / $target / $aisle 等）
     */
    public static CompileOutcome compile(JSONObject graph, String taskNo, PositionService ps,
                                         Map<String, String> runtimeVars) {
        return compile(graph, taskNo, ps, runtimeVars, PositionSearch.of(ps, taskNo));
    }

    /**
     * 编译图定义（显式指定资源搜索会话，便于失败回滚与编排追踪）。
     *
     * @param search 资源搜索会话，{@link PositionSearch#preview()} 表示只预演不锁位
     */
    public static CompileOutcome compile(JSONObject graph, String taskNo, PositionService ps,
                                         Map<String, String> runtimeVars, PositionSearch search) {
        return compile(graph, taskNo, ps, runtimeVars, search, null);
    }

    /**
     * 编译图定义（支持子流程 {@code SUB_CHAIN} 内联展开）。
     *
     * <p>遇到 {@code SUB_CHAIN} 节点时，会用 {@code subChainResolver} 取出被引用策略的图定义，
     * 把其节点/连线内联到当前位置后再走正常的主线编译（守卫、资源搜索、步骤产出完全复用）。</p>
     *
     * @param subChainResolver 子流程解析器；为 null 时遇到子流程节点会直接报编译错误
     */
    public static CompileOutcome compile(JSONObject graph, String taskNo, PositionService ps,
                                         Map<String, String> runtimeVars, PositionSearch search,
                                         SubChainResolver subChainResolver) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        List<TaskStep> steps = new ArrayList<>();
        List<JSONObject> guards = new ArrayList<>();
        // 可变副本：编译期会把资源搜索命中的位置回填进来，且不污染调用方（可能传入不可变 Map）
        Map<String, String> vars = runtimeVars == null
                ? new LinkedHashMap<>() : new LinkedHashMap<>(runtimeVars);

        if (graph == null) {
            errors.add("图定义为空");
            return new CompileOutcome(false, steps, guards, errors, warnings, search);
        }

        // 先把 SUB_CHAIN 子流程内联展开成普通图，后续主线编译逻辑无需感知子流程
        graph = expandSubChains(graph, subChainResolver, errors, warnings);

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
            // 链条当前点位：非车辆步骤（信号等待/信号回写）不移动货物，起终点沿用该点位，
            // 与 MultiSegmentPlanBuilder、原 Java 策略保持一致（t_task_step.from/to_position 非空约束）
            String cursor = trimToNull(vars.get("source"));
            if (cursor == null) {
                cursor = trimToNull(vars.get("target"));
            }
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
                    TaskStep step = buildStep(nodeType, params, graphParams, vars,
                            taskNo, stepNo, ps, label, cursor, errors);
                    if (step != null) {
                        steps.add(step);
                        if (step.getToPosition() != null) {
                            cursor = step.getToPosition();
                        }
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
                    resolveSearch(params, graphParams, vars, search, label, errors, warnings);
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

        if (!errors.isEmpty()) {
            // 编译失败：回滚本次编排期已锁定的位置，避免编排未产出计划却长期占位
            search.releaseAll();
        }
        return new CompileOutcome(errors.isEmpty(), steps, guards, errors, warnings, search);
    }

    private static TaskStep buildStep(String nodeType, JSONObject p, JSONArray graphParams,
                                      Map<String, String> runtimeVars, String taskNo, int stepNo,
                                      PositionService ps, String label, String currentPos,
                                      List<String> errors) {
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

            // 四个状态字段都支持 $变量：$sourceExpect / $targetExpect / $sourceAfter / $targetAfter 等
            PositionState expectFrom = stateOf(sub(p.getStr("expectFromState"), graphParams, runtimeVars));
            PositionState expectTo = stateOf(sub(p.getStr("expectToState"), graphParams, runtimeVars));
            PositionState afterFrom = stateOf(sub(p.getStr("afterFromState"), graphParams, runtimeVars));
            PositionState afterTo = stateOf(sub(p.getStr("afterToState"), graphParams, runtimeVars));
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
            String timeout = trimToNull(sub(p.getStr("timeout"), graphParams, runtimeVars));
            if (timeout == null) {
                errors.add("信号等待「" + label + "」未填写超时时长(ms)");
                return null;
            }

            JSONObject cfg = new JSONObject();
            JSONArray conditions = p.getJSONArray("conditions");
            if (conditions != null && !conditions.isEmpty()) {
                // 多条件非空时覆盖顶层单信号字段（与 SignalWaitSpec.effectiveConditions 一致）
                JSONArray parsed = signalConditions(conditions, label, graphParams, runtimeVars, errors);
                if (parsed == null) {
                    return null;
                }
                cfg.set("conditions", parsed);
                cfg.set("logic", "ANY".equalsIgnoreCase(
                        trimToNull(sub(p.getStr("logic"), graphParams, runtimeVars))) ? "ANY" : "ALL");
            } else {
                String device = trimToNull(sub(p.getStr("device"), graphParams, runtimeVars));
                String tag = trimToNull(sub(p.getStr("tag"), graphParams, runtimeVars));
                boolean missing = false;
                if (device == null) {
                    errors.add("信号等待「" + label + "」未选择 PLC 设备");
                    missing = true;
                }
                if (tag == null) {
                    errors.add("信号等待「" + label + "」未填写信号点");
                    missing = true;
                }
                if (missing) {
                    return null;
                }
                cfg.set("device", device);
                cfg.set("tag", tag);
                cfg.set("expect", sub(p.getStr("expect"), graphParams, runtimeVars));
                cfg.set("mode", defaultIfBlank(p.getStr("mode"), "LEVEL"));
            }
            cfg.set("timeout", timeout);
            cfg.set("onTimeout", defaultIfBlank(p.getStr("onTimeout"), "SUSPEND"));
            cfg.set("fanout", Boolean.TRUE.equals(p.getBool("fanout")));

            return new TaskStep(stepId, taskNo, stepNo, StepKind.SIGNAL_WAIT, null, cfg.toString(),
                    currentPos, currentPos, null, null, null, null, null, null, null, null);
        }

        if ("SIGNAL_WRITE".equals(nodeType)) {
            JSONObject cfg = new JSONObject();
            JSONArray writes = p.getJSONArray("writes");
            if (writes != null && !writes.isEmpty()) {
                // 批量写非空时覆盖顶层单写字段（与 SignalWriteSpec.effectiveWrites 一致）
                JSONArray parsed = signalWrites(writes, label, graphParams, runtimeVars, errors);
                if (parsed == null) {
                    return null;
                }
                cfg.set("writes", parsed);
            } else {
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
                cfg.set("device", device);
                cfg.set("tag", tag);
                cfg.set("value", value);
                cfg.set("pulseMs", intOf(p.get("pulseMs")));
            }
            cfg.set("verify", Boolean.TRUE.equals(p.getBool("verify")));

            return new TaskStep(stepId, taskNo, stepNo, StepKind.SIGNAL_WRITE, null, cfg.toString(),
                    currentPos, currentPos, null, null, null, null, null, null, null, null);
        }

        return null;
    }

    /**
     * 解析多条件等待列表：每条 device/tag/expect 必填，mode 缺省 LEVEL；整组同时注册监听。
     *
     * @return 解析后的 stepConfig.conditions；有错误返回 null（错误已写入 errors）
     */
    private static JSONArray signalConditions(JSONArray raw, String label, JSONArray graphParams,
                                              Map<String, String> runtimeVars, List<String> errors) {
        JSONArray out = new JSONArray();
        boolean bad = false;
        for (int i = 0; i < raw.size(); i++) {
            JSONObject c = asObj(raw.get(i));
            if (c == null) {
                continue;
            }
            String at = "信号等待「" + label + "」conditions[" + (i + 1) + "]";
            String device = trimToNull(sub(strOf(c.get("device")), graphParams, runtimeVars));
            String tag = trimToNull(sub(strOf(c.get("tag")), graphParams, runtimeVars));
            String expect = trimToNull(sub(strOf(c.get("expect")), graphParams, runtimeVars));
            if (device == null) {
                errors.add(at + " 未选择 PLC 设备");
                bad = true;
            }
            if (tag == null) {
                errors.add(at + " 未填写信号点");
                bad = true;
            }
            if (expect == null) {
                errors.add(at + " 未填写期望值");
                bad = true;
            }
            JSONObject item = new JSONObject();
            item.set("device", device);
            item.set("tag", tag);
            item.set("expect", expect);
            item.set("mode", defaultIfBlank(
                    trimToNull(sub(strOf(c.get("mode")), graphParams, runtimeVars)), "LEVEL"));
            out.add(item);
        }
        if (out.isEmpty()) {
            errors.add("信号等待「" + label + "」conditions 列表为空");
            return null;
        }
        return bad ? null : out;
    }

    /**
     * 解析批量写入列表：每条 device/tag/value 必填，pulseMs 可选且支持 $变量。
     *
     * @return 解析后的 stepConfig.writes；有错误返回 null（错误已写入 errors）
     */
    private static JSONArray signalWrites(JSONArray raw, String label, JSONArray graphParams,
                                          Map<String, String> runtimeVars, List<String> errors) {
        JSONArray out = new JSONArray();
        boolean bad = false;
        for (int i = 0; i < raw.size(); i++) {
            JSONObject w = asObj(raw.get(i));
            if (w == null) {
                continue;
            }
            String at = "信号写入「" + label + "」writes[" + (i + 1) + "]";
            String device = trimToNull(sub(strOf(w.get("device")), graphParams, runtimeVars));
            String tag = trimToNull(sub(strOf(w.get("tag")), graphParams, runtimeVars));
            String value = trimToNull(sub(strOf(w.get("value")), graphParams, runtimeVars));
            if (device == null) {
                errors.add(at + " 未选择 PLC 设备");
                bad = true;
            }
            if (tag == null) {
                errors.add(at + " 未填写信号点");
                bad = true;
            }
            if (value == null) {
                errors.add(at + " 未填写写入值");
                bad = true;
            }
            JSONObject item = new JSONObject();
            item.set("device", device);
            item.set("tag", tag);
            item.set("value", value);
            item.set("pulseMs", intOf(sub(strOf(w.get("pulseMs")), graphParams, runtimeVars)));
            out.add(item);
        }
        if (out.isEmpty()) {
            errors.add("信号写入「" + label + "」writes 列表为空");
            return null;
        }
        return bad ? null : out;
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

    /**
     * 编排期资源搜索：按规则链 findAndLock，并把命中的位置编码回填为 {@code $变量}。
     *
     * <p>资源搜索<b>不产出步骤</b> —— 它只把「未定的位置」变成「已定的位置」。因此它必须出现在
     * 引用该变量的步骤之前；主线顺序遍历天然保证了这一点。</p>
     */
    private static void resolveSearch(JSONObject p, JSONArray graphParams, Map<String, String> vars,
                                      PositionSearch search, String label, List<String> errors,
                                      List<String> warnings) {
        // 真实编排（execute=true）下配置问题必须是 error（否则会拿错位置去跑）；
        // 编译预览下降级为 warning，避免历史图因为占位节点被卡住无法保存。
        final Consumer<String> report = search.isExecute()
                ? errors::add
                : msg -> warnOnce(warnings, "[预览] " + msg);

        String bindTo = trimToNull(sub(p.getStr("bindTo"), graphParams, vars));
        if (bindTo == null) {
            report.accept("资源搜索「" + label + "」未填写「结果绑定变量」");
            return;
        }
        if (bindTo.startsWith("$")) {
            bindTo = bindTo.substring(1);
        }

        String zoneText = trimToNull(sub(p.getStr("zoneType"), graphParams, vars));
        if (zoneText == null) {
            report.accept("资源搜索「" + label + "」未选择目标库区类型");
            return;
        }
        ZoneType zone = ZoneType.tryFromCode(zoneText);
        if (zone == null) {
            report.accept("资源搜索「" + label + "」暂不支持库区「" + zoneText + "」（资源搜索仅支持内置库区类型）");
            return;
        }

        PositionState state = stateOf(trimToNull(sub(p.getStr("expectState"), graphParams, vars)));
        if (state == null) {
            report.accept("资源搜索「" + label + "」未选择候选状态");
            return;
        }
        if (state == PositionState.LOCKED) {
            report.accept("资源搜索「" + label + "」候选状态不能为 LOCKED");
            return;
        }

        List<PositionSearch.Rule> rules = parseRules(p, graphParams, vars);
        if (rules.isEmpty()) {
            report.accept("资源搜索「" + label + "」未配置搜索规则");
            return;
        }
        if (hasInvalidRule(rules, label, report)) {
            return;
        }

        Position hit = search.search(zone, state, rules,
                parseCodes(sub(p.getStr("excludes"), graphParams, vars)));
        if (hit != null) {
            vars.put(bindTo, hit.getPositionCode());
            putVar(vars, bindTo + ".aisle", hit.getAisleCode());
            putVar(vars, bindTo + ".rowNo", hit.getRowNo() == null ? null : String.valueOf(hit.getRowNo()));
            putVar(vars, bindTo + ".zone", hit.getZoneType() == null ? null : hit.getZoneType().getCode());
            return;
        }
        if (search.isExecute()) {
            errors.add("资源搜索「" + label + "」未找到 " + zoneText + "/" + state.name()
                    + " 的可用库位（已按顺序尝试 " + rules.size() + " 条规则，可由编排器让位给下一条策略）");
            return;
        }
        // 编译预览：不查库，用占位值让后续步骤里的 $变量 可见
        vars.put(bindTo, "<搜索:" + zoneText + "/" + state.name() + ">");
        warnOnce(warnings, "编译预览不执行实际资源搜索，被绑定的 $变量 以占位值参与预演");
    }

    /** 规则链完整性校验，返回 true 表示存在问题（已写入报告） */
    private static boolean hasInvalidRule(List<PositionSearch.Rule> rules, String label,
                                          Consumer<String> report) {
        boolean bad = false;
        for (int i = 0; i < rules.size(); i++) {
            PositionSearch.Rule r = rules.get(i);
            String at = "资源搜索「" + label + "」第 " + (i + 1) + " 条规则";
            if (PositionSearch.DESIGNATED.equals(r.algo)) {
                if (r.codes == null || r.codes.isEmpty()) {
                    report.accept(at + "选择「指定编码」但未填写编码列表");
                    bad = true;
                }
            } else if (PositionSearch.SAME_ROW.equals(r.algo) || PositionSearch.EXACT_ROW.equals(r.algo)) {
                if (r.aisle == null || r.rowNo == null) {
                    report.accept(at + "使用排级搜索必须同时填写巷道与排号");
                    bad = true;
                }
            } else if (PositionSearch.SAME_AISLE.equals(r.algo) || PositionSearch.NEAREST_AISLE.equals(r.algo)) {
                if (r.aisle == null) {
                    report.accept(at + "使用巷道搜索必须填写巷道（可填 $aisle）");
                    bad = true;
                }
            } else if (PositionSearch.AISLE_DOCK_CONFIG.equals(r.algo)) {
                if (r.inbound() == null) {
                    report.accept(at + "使用「接驳位配置」搜索需指定方向（入库/出库），"
                            + "或让当前流向为入库/出库");
                    bad = true;
                }
            }
        }
        return bad;
    }

    /**
     * 解析搜索规则链（多级降级：按顺序尝试，首个命中即停止）。
     *
     * <p>节点参数 {@code rules} 为数组，每项形如
     * {@code {"algo":"SAME_ROW","aisle":"$aisle","rowNo":"2","codes":"DOCK_01,DOCK_02"}}，
     * 所有字段均支持 {@code $变量}。规则级 {@code zoneType} / {@code expectState}
     * 可覆盖节点级配置，用于跨库区降级（如出库缓存区无空架时改查接驳位）；
     * {@code role} 为「接驳位配置」搜索的方向角色，缺省按当前流向推导。</p>
     */
    private static List<PositionSearch.Rule> parseRules(JSONObject p, JSONArray graphParams,
                                                        Map<String, String> vars) {
        List<PositionSearch.Rule> rules = new ArrayList<>();
        JSONArray arr = p.getJSONArray("rules");
        if (arr == null) {
            return rules;
        }
        for (Object o : arr) {
            JSONObject r = asObj(o);
            if (r == null) {
                continue;
            }
            String algo = trimToNull(sub(strOf(r.get("algo")), graphParams, vars));
            String role = trimToNull(sub(strOf(r.get("role")), graphParams, vars));
            if (role == null) {
                role = PositionSearch.normalizeRole(vars.get("direction"));
            }
            rules.add(new PositionSearch.Rule(
                    algo == null ? PositionSearch.ANY : algo,
                    trimToNull(sub(strOf(r.get("aisle")), graphParams, vars)),
                    intOf(sub(strOf(r.get("rowNo")), graphParams, vars)),
                    role,
                    zoneOf(trimToNull(sub(strOf(r.get("zoneType")), graphParams, vars))),
                    stateOf(trimToNull(sub(strOf(r.get("expectState")), graphParams, vars))),
                    parseCodes(sub(strOf(r.get("codes")), graphParams, vars))));
        }
        return rules;
    }

    private static ZoneType zoneOf(String code) {
        return code == null ? null : ZoneType.tryFromCode(code);
    }

    /** 解析逗号/分号/空格分隔的编码列表（支持 $变量，如 "$owr_dock,$source"） */
    private static Set<String> parseCodes(String raw) {
        Set<String> set = new LinkedHashSet<>();
        if (raw == null) {
            return set;
        }
        for (String part : raw.split("[,;\\s]+")) {
            String t = part.trim();
            if (!t.isEmpty()) {
                set.add(t);
            }
        }
        return set;
    }

    private static String strOf(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static void putVar(Map<String, String> vars, String key, String value) {
        if (value != null && !value.isEmpty()) {
            vars.put(key, value);
        }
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

    // ==================== 子流程（SUB_CHAIN）内联展开 ====================

    /**
     * 把图中的 {@code SUB_CHAIN} 节点递归内联展开为被引用策略图的节点，返回新的图定义副本。
     *
     * <p>展开后图中不再有 SUB_CHAIN 节点，被引用图的图级参数会合并进父图（父图同名参数优先），
     * 因此后续主线编译、{@code $变量} 替换、资源搜索均无需区分「本图参数」与「子图参数」。</p>
     */
    static JSONObject expandSubChains(JSONObject graph, SubChainResolver resolver,
                                      List<String> errors, List<String> warnings) {
        JSONObject root = new JSONObject(graph.toString());
        int[] counter = {0};
        List<JSONObject> extraParams = new ArrayList<>();
        for (int round = 0; round < MAX_EXPAND_ROUNDS; round++) {
            JSONObject sc = firstSubChain(root);
            if (sc == null) {
                break;
            }
            inlineSubChain(root, sc, resolver, extraParams, counter, errors, warnings);
        }
        if (firstSubChain(root) != null) {
            errors.add("子流程展开层级过深或存在循环引用，已停止展开");
        }
        if (!extraParams.isEmpty()) {
            JSONArray params = root.getJSONArray("graphParams");
            if (params == null) {
                params = new JSONArray();
                root.set("graphParams", params);
            }
            for (JSONObject p : extraParams) {
                params.add(p);
            }
        }
        return root;
    }

    /** 取第一个未被展开的 SUB_CHAIN 节点 */
    private static JSONObject firstSubChain(JSONObject root) {
        JSONArray nodes = root.getJSONArray("nodes");
        if (nodes == null) {
            return null;
        }
        for (Object o : nodes) {
            JSONObject n = asObj(o);
            if (n != null && SUB_CHAIN.equals(n.getStr("nodeType"))) {
                return n;
            }
        }
        return null;
    }

    /** 把单个 SUB_CHAIN 节点替换为其引用策略图的节点与连线 */
    private static void inlineSubChain(JSONObject root, JSONObject sc, SubChainResolver resolver,
                                       List<JSONObject> extraParams, int[] counter,
                                       List<String> errors, List<String> warnings) {
        JSONArray nodes = root.getJSONArray("nodes");
        JSONArray edges = root.getJSONArray("edges");
        if (nodes == null) {
            return;
        }
        if (edges == null) {
            edges = new JSONArray();
            root.set("edges", edges);
        }
        String scId = sc.getStr("nodeId");
        String label = nodeLabel(sc);
        JSONObject params = sc.getJSONObject("params");
        String ref = params == null ? null : trimToNull(params.getStr("strategyName"));
        if (ref == null && params != null) {
            ref = trimToNull(params.getStr("graphCode"));
        }

        // 先摘除 SUB_CHAIN 节点本身，无论后续成败都保证不会死循环
        List<JSONObject> inEdges = edgesWithTarget(edges, scId);
        List<JSONObject> outEdges = edgesWithSource(edges, scId);
        removeNode(nodes, scId);
        removeEdgesTouching(edges, scId);

        if (ref == null) {
            errors.add("子流程「" + label + "」未选择被引用的策略");
            return;
        }
        if (resolver == null) {
            errors.add("子流程「" + label + "」无法解析：当前环境不支持子流程展开");
            return;
        }
        JSONObject subDef = resolver.resolve(ref);
        if (subDef == null) {
            errors.add("子流程「" + label + "」引用的策略「" + ref + "」不存在或未启用");
            return;
        }

        // 引用链循环检测（引用链随节点传递）
        JSONArray trace = sc.getJSONArray(CHAIN_TRACE_KEY);
        if (trace != null && trace.contains(ref)) {
            errors.add("子流程「" + label + "」存在循环引用（引用链：" + trace.join(" -> ") + " -> " + ref + "）");
            return;
        }
        JSONArray newTrace = trace == null ? new JSONArray() : new JSONArray(trace.toString());
        newTrace.add(ref);
        if (newTrace.size() > MAX_SUB_CHAIN_DEPTH) {
            errors.add("子流程「" + label + "」嵌套层级超过上限 " + MAX_SUB_CHAIN_DEPTH);
            return;
        }

        JSONObject sub = new JSONObject(subDef.toString());
        JSONArray subNodesArr = sub.getJSONArray("nodes");
        JSONArray subEdgesArr = sub.getJSONArray("edges");
        String startId = null;
        String endId = null;
        for (Object o : safeIter(subNodesArr)) {
            JSONObject n = asObj(o);
            if (n == null) {
                continue;
            }
            String t = n.getStr("nodeType");
            if ("START".equals(t)) {
                startId = n.getStr("nodeId");
            } else if ("END".equals(t)) {
                endId = n.getStr("nodeId");
            }
        }
        if (startId == null || endId == null) {
            errors.add("子流程「" + label + "」引用的策略「" + ref + "」缺少触发/结束节点，无法内联");
            return;
        }

        // START 的出边目标（子图原始 id），以及所有指向 END 的入边（保留其分支标签，供守卫分支重挂）
        String subStartTarget = null;
        List<JSONObject> subEndEdges = new ArrayList<>();
        for (Object o : safeIter(subEdgesArr)) {
            JSONObject e = asObj(o);
            if (e == null) {
                continue;
            }
            String s = e.getStr("source");
            String t = e.getStr("target");
            if (startId.equals(s)) {
                subStartTarget = t;
            }
            if (endId.equals(t)) {
                subEndEdges.add(e);
            }
        }

        String prefix = "sc" + (++counter[0]) + "_";
        Map<String, String> idMap = new LinkedHashMap<>();
        List<String> realIds = new ArrayList<>();
        for (Object o : safeIter(subNodesArr)) {
            JSONObject n = asObj(o);
            if (n == null) {
                continue;
            }
            String t = n.getStr("nodeType");
            if ("START".equals(t) || "END".equals(t)) {
                continue;
            }
            String oldId = n.getStr("nodeId");
            if (oldId == null) {
                continue;
            }
            String newId = prefix + oldId;
            idMap.put(oldId, newId);
            JSONObject clone = new JSONObject(n.toString());
            clone.set("nodeId", newId);
            clone.set(CHAIN_TRACE_KEY, newTrace);
            nodes.add(clone);
            realIds.add(newId);
        }
        // 子图内部连线（两端都是真实节点才保留；触及 START/END 的连线由下面的拼接替代）
        for (Object o : safeIter(subEdgesArr)) {
            JSONObject e = asObj(o);
            if (e == null) {
                continue;
            }
            String s = e.getStr("source");
            String t = e.getStr("target");
            if (!idMap.containsKey(s) || !idMap.containsKey(t)) {
                continue;
            }
            addEdge(edges, idMap.get(s), idMap.get(t), e.getStr("on"));
        }
        // 合并子图的图级参数（父图参数在前，命中优先）
        JSONArray subParams = sub.getJSONArray("graphParams");
        for (Object o : safeIter(subParams)) {
            JSONObject p = asObj(o);
            if (p != null) {
                extraParams.add(new JSONObject(p.toString()));
            }
        }

        String subStartTargetId = subStartTarget == null ? null : idMap.get(subStartTarget);

        if (realIds.isEmpty() || subStartTargetId == null) {
            // 空子流程（触发→结束直连）或起点未连线：透传（父入边直接连到父出边目标）
            if (realIds.isEmpty()) {
                warnOnce(warnings, "子流程「" + label + "」内联后不产出任何步骤");
            } else {
                errors.add("子流程「" + label + "」引用的策略「" + ref + "」触发节点未连线");
            }
            for (JSONObject in : inEdges) {
                for (JSONObject out : outEdges) {
                    addEdge(edges, in.getStr("source"), out.getStr("target"), out.getStr("on"));
                }
            }
            return;
        }

        // 父图指向 SUB_CHAIN 的入边 → 子图起点
        for (JSONObject in : inEdges) {
            addEdge(edges, in.getStr("source"), subStartTargetId, in.getStr("on"));
        }
        // 子图结尾 → SUB_CHAIN 的出边目标。守卫的 pass/fail 分支标签必须原样保留，
        // 否则父图会误报「守卫缺少条件满足/不满足分支连线」（守卫分支目标本身不参与主线推进）。
        boolean linkedEnd = false;
        for (JSONObject e : subEndEdges) {
            String mapped = idMap.get(e.getStr("source"));
            if (mapped == null) {
                continue;
            }
            linkedEnd = true;
            String on = branchLabel(e.getStr("on"));
            for (JSONObject out : outEdges) {
                addEdge(edges, mapped, out.getStr("target"), on != null ? on : out.getStr("on"));
            }
        }
        // 结尾缺失（子图未连到 END）：按节点顺序收到最后一个节点，避免断链并告警
        if (!linkedEnd) {
            String fallback = realIds.get(realIds.size() - 1);
            for (JSONObject out : outEdges) {
                addEdge(edges, fallback, out.getStr("target"), out.getStr("on"));
            }
            warnOnce(warnings, "子流程「" + label + "」内联后未连接到结束节点，已按节点顺序收尾");
        }
    }

    /** 守卫分支标签：仅 pass/fail 需要原样保留，其余返回 null 由调用方回退 */
    private static String branchLabel(String on) {
        if (on == null) {
            return null;
        }
        String v = on.trim();
        return ("pass".equals(v) || "fail".equals(v)) ? v : null;
    }

    private static List<Object> safeIter(JSONArray arr) {
        List<Object> list = new ArrayList<>();
        if (arr != null) {
            for (Object o : arr) {
                list.add(o);
            }
        }
        return list;
    }

    private static void addEdge(JSONArray edges, String source, String target, String on) {
        if (source == null || target == null) {
            return;
        }
        JSONObject e = new JSONObject();
        e.set("source", source);
        e.set("target", target);
        if (!isBlank(on)) {
            e.set("on", on.trim());
        }
        edges.add(e);
    }

    private static List<JSONObject> edgesWithTarget(JSONArray edges, String nodeId) {
        List<JSONObject> out = new ArrayList<>();
        for (Object o : safeIter(edges)) {
            JSONObject e = asObj(o);
            if (e != null && nodeId != null && nodeId.equals(e.getStr("target"))) {
                out.add(e);
            }
        }
        return out;
    }

    private static List<JSONObject> edgesWithSource(JSONArray edges, String nodeId) {
        List<JSONObject> out = new ArrayList<>();
        for (Object o : safeIter(edges)) {
            JSONObject e = asObj(o);
            if (e != null && nodeId != null && nodeId.equals(e.getStr("source"))) {
                out.add(e);
            }
        }
        return out;
    }

    private static void removeNode(JSONArray nodes, String nodeId) {
        if (nodes == null || nodeId == null) {
            return;
        }
        for (int i = nodes.size() - 1; i >= 0; i--) {
            JSONObject n = asObj(nodes.get(i));
            if (n != null && nodeId.equals(n.getStr("nodeId"))) {
                nodes.remove(i);
            }
        }
    }

    private static void removeEdgesTouching(JSONArray edges, String nodeId) {
        if (edges == null || nodeId == null) {
            return;
        }
        for (int i = edges.size() - 1; i >= 0; i--) {
            JSONObject e = asObj(edges.get(i));
            if (e != null && (nodeId.equals(e.getStr("source")) || nodeId.equals(e.getStr("target")))) {
                edges.remove(i);
            }
        }
    }

    private static String nodeLabel(JSONObject n) {
        String label = trimToNull(n.getStr("label"));
        return label != null ? label : String.valueOf(n.getStr("nodeId"));
    }
}
