package com.warehouse.wcs.plc.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.wcs.plc.entity.PlcRuleConditionEntity;
import com.warehouse.wcs.plc.entity.PlcRuleEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.core.PlcRuleActionExecutor;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcRuleFireHistoryService;
import com.warehouse.wcs.plc.entity.PlcRuleFireHistoryEntity;
import com.warehouse.wcs.plc.service.PlcRuleActionLogService;
import com.warehouse.wcs.plc.entity.PlcRuleActionLogEntity;
import com.warehouse.wcs.plc.service.PlcRuleService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import com.warehouse.wcs.plc.core.PlcIoRouter;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * PLC 复合条件规则引擎（增强版，覆盖大多数开发场景）
 *
 * 能力：
 *   1. 多条件组合：默认全部 AND；支持 logic_expr 逻辑表达式
 *      (arrived AND temp_ok) OR busy，引用条件 alias，支持 AND/OR/NOT/括号。
 *   2. 取值方式：点表 var_name 或 裸地址+类型；合并读取（同地址只连读一次）。
 *   3. 条件运算：EQ/NE/GT/GE/LT/LE/TRUE/FALSE/BETWEEN；
 *      整型可配 bit_index 取某 bit 作为 0/1 比较。
 *   4. 触发方式：
 *      - EDGE：仅「不成立→成立」跳变触发一次（内置状态机去重，无需 Redis）。
 *      - LEVEL：成立按 interval 重发。
 *   5. hold_ms：条件成立后需持续满足该时长才真正触发（抗抖动/稳态确认）。
 *   6. cooldown_ms：触发后冷却静默；LEVEL 下与 debounce_ms 取较大值。
 *   7. error_policy：读失败 FAIL(视为不满足) / SKIP(本拍跳过、保留状态)。
 *   8. 多动作出口：action_type 逗号分隔，逐执行器触发（WEBHOOK,EVENT...）。
 *
 * 所有能力配置化，无需写 Java。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcRuleEngine {

    private static final Logger log = LoggerFactory.getLogger(PlcRuleEngine.class);
    private static final long TICK = 500;
    private static final ObjectMapper OM = new ObjectMapper();

    private final PlcRuleService ruleService;
    private final PlcVariableService variableService;
    private final PlcIoRouter readWriteService;
    private final PlcRuleFireHistoryService fireHistoryService;
    private final PlcRuleActionLogService actionLogService;
    private final Map<String, PlcRuleActionExecutor> executorMap = new ConcurrentHashMap<>();

    /** ruleCode → 上次是否有效成立（EDGE 去重用，含 hold 稳态） */
    private final ConcurrentHashMap<String, Boolean> lastSatisfied = new ConcurrentHashMap<>();
    /** ruleCode → 上次触发时间(ms)（冷却/防抖用） */
    private final ConcurrentHashMap<String, Long> lastFiredTime = new ConcurrentHashMap<>();
    /** ruleCode → 逻辑首次成立时间(ms)（hold 稳态用） */
    private final ConcurrentHashMap<String, Long> firstTrueTime = new ConcurrentHashMap<>();

    public PlcRuleEngine(PlcRuleService ruleService,
                         PlcVariableService variableService,
                         PlcIoRouter readWriteService,
                         PlcRuleFireHistoryService fireHistoryService,
                         PlcRuleActionLogService actionLogService,
                         List<PlcRuleActionExecutor> executors) {
        this.ruleService = ruleService;
        this.variableService = variableService;
        this.readWriteService = readWriteService;
        this.fireHistoryService = fireHistoryService;
        this.actionLogService = actionLogService;
        for (PlcRuleActionExecutor ex : executors) {
            executorMap.put(ex.getActionType().toUpperCase(), ex);
        }
    }

    @Scheduled(initialDelay = 3000, fixedDelay = TICK)
    public void tick() {
        List<PlcRuleEntity> rules = ruleService.listEnabled();
        for (PlcRuleEntity rule : rules) {
            try {
                evaluate(rule, true);
            } catch (Exception e) {
                log.warn("PLC 规则评估异常 rule={} : {}", rule.getRuleCode(), e.getMessage());
            }
        }
    }

    /** 单规则评估（fireIfMatch=true 时满足条件会触发动作；手动评估传 false） */
    public RuleEvalResult evaluate(PlcRuleEntity rule, boolean fireIfMatch) {
        List<PlcRuleConditionEntity> conditions = ruleService.listConditions(rule.getId());
        if (conditions.isEmpty()) {
            return new RuleEvalResult(false, new HashMap<>(), new ArrayList<>());
        }
        Map<String, Object> tickCache = new HashMap<>();
        Map<String, Object> captured = new HashMap<>();
        Map<String, Boolean> varOk = new HashMap<>();
        List<ConditionResult> detail = new ArrayList<>();
        boolean anyReadError = false;

        for (PlcRuleConditionEntity c : conditions) {
            ConditionResult cr;
            try {
                Resolved ra = resolve(c);
                Object value = readValue(ra, tickCache);
                Object cmpValue = applyBitIndex(c, value);
                boolean ok = evaluateCondition(c, cmpValue);
                String varKey = (c.getAlias() != null && !c.getAlias().isEmpty())
                        ? c.getAlias() : c.getVarName();
                if (varKey != null) {
                    varOk.put(varKey, ok);
                    captured.put(varKey, value);
                }
                cr = new ConditionResult(c, value, ok);
            } catch (Exception e) {
                anyReadError = true;
                String varKey = (c.getAlias() != null && !c.getAlias().isEmpty())
                        ? c.getAlias() : c.getVarName();
                if (varKey != null) {
                    varOk.put(varKey, false);
                }
                cr = new ConditionResult(c, null, false, e.getMessage());
            }
            detail.add(cr);
        }

        // 读失败策略 SKIP：本拍整体跳过，保留 lastSatisfied / firstTrueTime / lastFiredTime
        if (anyReadError && "SKIP".equalsIgnoreCase(rule.getErrorPolicy())) {
            return new RuleEvalResult(false, captured, detail);
        }

        // 逻辑求值
        boolean logicTrue;
        String expr = rule.getLogicExpr();
        if (expr != null && !expr.trim().isEmpty()) {
            try {
                logicTrue = LogicEvaluator.eval(expr, varOk);
            } catch (Exception e) {
                log.warn("PLC 规则逻辑表达式解析失败 rule={} expr={} : {}", rule.getRuleCode(), expr, e.getMessage());
                logicTrue = false;
            }
        } else {
            boolean all = true;
            for (Boolean b : varOk.values()) {
                if (!b) { all = false; break; }
            }
            logicTrue = !varOk.isEmpty() && all;
        }

        // 稳态 hold_ms：逻辑成立后需持续满足该时长才视为"有效成立"
        long now = System.currentTimeMillis();
        long holdMs = rule.getHoldMs() != null ? rule.getHoldMs() : 0;
        boolean holdReady;
        if (logicTrue) {
            Long first = firstTrueTime.get(rule.getRuleCode());
            if (first == null) {
                first = now;
                firstTrueTime.put(rule.getRuleCode(), now);
            }
            holdReady = (now - first) >= holdMs;
        } else {
            firstTrueTime.remove(rule.getRuleCode());
            holdReady = false;
        }
        boolean effective = logicTrue && holdReady;

        // 冷却 / 防抖：LEVEL 模式下取 cooldown 与 debounce 较大值
        long cooldown = rule.getCooldownMs() != null ? rule.getCooldownMs() : 0;
        long debounce = rule.getDebounceMs() != null ? rule.getDebounceMs() : 0;
        long interval = "LEVEL".equalsIgnoreCase(rule.getTriggerMode()) ? Math.max(cooldown, debounce) : cooldown;
        Long last = lastFiredTime.get(rule.getRuleCode());
        boolean intervalOk = (last == null) || (now - last) >= interval;

        boolean prev = lastSatisfied.getOrDefault(rule.getRuleCode(), false);
        boolean fire;
        if ("LEVEL".equalsIgnoreCase(rule.getTriggerMode())) {
            fire = effective && intervalOk;
        } else { // EDGE 默认
            fire = effective && intervalOk && !prev;
        }
        if (fire) {
            lastFiredTime.put(rule.getRuleCode(), now);
        }
        lastSatisfied.put(rule.getRuleCode(), effective);

        // 记录评估历史：先写历史（获取ID），再触发动作（动作日志关联historyId）
        boolean fireTrigger = fire && fireIfMatch;
        boolean recovery = !effective && prev;
        Long historyId = null;
        if (fireTrigger || recovery) {
            historyId = recordHistory(rule, conditions, logicTrue, fireTrigger, captured, detail, null);
        }
        // 触发动作（此时 historyId 已生成，动作日志可关联）
        if (fireTrigger) {
            fire(rule, captured, historyId);
        } else if (recovery && fireIfMatch) {
            // 条件从「成立」跳变回「不成立」：通知有状态执行器（如 ALARM_NATIVE 告警）恢复自动关闭。
            // 受 fireIfMatch 保护，手动模拟评估（evaluate(rule, false)）不会产生关闭副作用。
            for (PlcRuleActionExecutor ex : executorMap.values()) {
                ex.onRuleRecovered(rule);
            }
        }

        return new RuleEvalResult(logicTrue, captured, detail);
    }

    /**
     * 模拟执行——使用传入的 mock 值代替从 PLC 读取，不触发动作。
     *
     * @param rule      规则
     * @param mockValues 变量名/别名 → 模拟值
     * @return 评估结果
     */
    public RuleEvalResult simulate(PlcRuleEntity rule, Map<String, Object> mockValues) {
        List<PlcRuleConditionEntity> conditions = ruleService.listConditions(rule.getId());
        if (conditions.isEmpty()) {
            return new RuleEvalResult(false, new HashMap<>(), new ArrayList<>());
        }
        Map<String, Object> captured = new HashMap<>();
        Map<String, Boolean> varOk = new HashMap<>();
        List<ConditionResult> detail = new ArrayList<>();

        for (PlcRuleConditionEntity c : conditions) {
            String varKey = (c.getAlias() != null && !c.getAlias().isEmpty())
                    ? c.getAlias() : c.getVarName();
            Object mockVal = (varKey != null) ? mockValues.get(varKey) : null;
            ConditionResult cr;
            try {
                Object cmpValue = applyBitIndex(c, mockVal);
                boolean ok = evaluateCondition(c, cmpValue);
                if (varKey != null) {
                    varOk.put(varKey, ok);
                    captured.put(varKey, mockVal);
                }
                cr = new ConditionResult(c, mockVal, ok);
            } catch (Exception e) {
                if (varKey != null) {
                    varOk.put(varKey, false);
                }
                cr = new ConditionResult(c, null, false, e.getMessage());
            }
            detail.add(cr);
        }

        // 逻辑求值
        boolean logicTrue;
        String expr = rule.getLogicExpr();
        if (expr != null && !expr.trim().isEmpty()) {
            try {
                logicTrue = LogicEvaluator.eval(expr, varOk);
            } catch (Exception e) {
                logicTrue = false;
            }
        } else {
            boolean all = true;
            for (Boolean b : varOk.values()) {
                if (!b) { all = false; break; }
            }
            logicTrue = !varOk.isEmpty() && all;
        }

        // 模拟执行不触发动作，但记录历史
        recordHistory(rule, conditions, logicTrue, false, captured, detail, mockValues);

        return new RuleEvalResult(logicTrue, captured, detail);
    }

    private Object applyBitIndex(PlcRuleConditionEntity c, Object value) {
        if (c.getBitIndex() == null || !(value instanceof Number)) {
            return value;
        }
        int bit = c.getBitIndex();
        int v = ((Number) value).intValue();
        return (((v >> bit) & 1) != 0) ? 1 : 0;
    }

    private void fire(PlcRuleEntity rule, Map<String, Object> captured, Long historyId) {
        String payload = resolveTemplate(rule.getPayloadTemplate(), captured);
        String types = rule.getActionType();
        if (types == null || types.trim().isEmpty()) {
            log.warn("规则未配置 action_type, rule={}", rule.getRuleCode());
            return;
        }
        for (String t : types.split(",")) {
            String tt = t.trim().toUpperCase();
            if (tt.isEmpty()) continue;
            PlcRuleActionExecutor ex = executorMap.get(tt);
            if (ex == null) {
                log.warn("未找到动作执行器 actionType={}, rule={}", tt, rule.getRuleCode());
                recordActionLog(rule.getRuleCode(), tt, false, 0, "未找到动作执行器: " + tt, payload, historyId);
                continue;
            }
            long start = System.currentTimeMillis();
            try {
                ex.execute(rule, payload, captured);
                long cost = System.currentTimeMillis() - start;
                log.info("动作执行成功 {} rule={} cost={}ms", tt, rule.getRuleCode(), cost);
                recordActionLog(rule.getRuleCode(), tt, true, cost, null, payload, historyId);
            } catch (Exception e) {
                long cost = System.currentTimeMillis() - start;
                String errMsg = e.getMessage();
                log.error("动作执行器异常 {} rule={} : {}", tt, rule.getRuleCode(), errMsg);
                recordActionLog(rule.getRuleCode(), tt, false, cost, errMsg, payload, historyId);
            }
        }
    }

    /** 记录动作执行日志 */
    private void recordActionLog(String ruleCode, String actionType, boolean success,
                                  long durationMs, String errorMessage, String payload, Long historyId) {
        try {
            PlcRuleActionLogEntity log = new PlcRuleActionLogEntity();
            log.setRuleCode(ruleCode);
            log.setActionType(actionType);
            log.setSuccess(success);
            log.setDurationMs(durationMs);
            log.setErrorMessage(errorMessage);
            log.setHistoryId(historyId);
            log.setActionSummary(truncate(payload, 200));
            actionLogService.insert(log);
        } catch (Exception e) {
            log.warn("记录动作执行日志失败 rule={} action={}: {}", ruleCode, actionType, e.getMessage());
        }
    }

    /** 截断长字符串 */
    private static String truncate(String s, int max) {
        return s != null && s.length() > max ? s.substring(0, max) + "..." : s;
    }

    /** 记录规则评估历史（异步写入数据库，不阻塞主流程） */
    private Long recordHistory(PlcRuleEntity rule, List<PlcRuleConditionEntity> conditions,
                               boolean satisfied, boolean triggered,
                               Map<String, Object> captured,
                               List<ConditionResult> detail,
                               Map<String, Object> mockValues) {
        try {
            PlcRuleFireHistoryEntity h = new PlcRuleFireHistoryEntity();
            h.setRuleCode(rule.getRuleCode());
            h.setRuleName(rule.getRuleName());
            // 取第一个条件所属设备作为主设备
            String dev = conditions.isEmpty() ? null : conditions.get(0).getDeviceCode();
            h.setDeviceCode(dev);
            h.setSatisfied(satisfied);
            h.setTriggered(triggered);
            h.setCaptured(OM.writeValueAsString(captured));
            h.setDetail(OM.writeValueAsString(detail.stream().map(cr -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("deviceCode", cr.getCondition().getDeviceCode());
                m.put("varName", cr.getCondition().getVarName());
                m.put("varAddress", cr.getCondition().getVarAddress());
                m.put("operator", cr.getCondition().getOperator());
                m.put("expectedValue", cr.getCondition().getExpectedValue());
                m.put("alias", cr.getCondition().getAlias());
                m.put("value", cr.getValue());
                m.put("ok", cr.isOk());
                m.put("error", cr.getError());
                return m;
            }).collect(Collectors.toList())));
            h.setActionType(triggered ? rule.getActionType() : null);
            h.setPayload(null);
            fireHistoryService.insert(h);
            return h.getId();
        } catch (Exception e) {
            log.warn("记录规则评估历史失败 rule={}: {}", rule.getRuleCode(), e.getMessage());
            return null;
        }
    }

    /** 手动重试单条动作——根据 actionLog 信息重新执行动作 */
    public Map<String, Object> retryAction(String ruleCode, String actionType, String payload) {
        Map<String, Object> result = new LinkedHashMap<>();
        PlcRuleEntity rule = ruleService.getByCode(ruleCode);
        if (rule == null) {
            result.put("success", false);
            result.put("errorMessage", "规则不存在: " + ruleCode);
            return result;
        }
        String tt = actionType.toUpperCase();
        PlcRuleActionExecutor ex = executorMap.get(tt);
        if (ex == null) {
            result.put("success", false);
            result.put("errorMessage", "未找到动作执行器: " + tt);
            return result;
        }
        Map<String, Object> emptyCaptured = new HashMap<>();
        long start = System.currentTimeMillis();
        try {
            ex.execute(rule, payload, emptyCaptured);
            long cost = System.currentTimeMillis() - start;
            log.info("重试成功 {} rule={} cost={}ms", tt, ruleCode, cost);
            result.put("success", true);
            result.put("durationMs", cost);
        } catch (Exception e) {
            long cost = System.currentTimeMillis() - start;
            log.error("重试失败 {} rule={} : {}", tt, ruleCode, e.getMessage());
            result.put("success", false);
            result.put("durationMs", cost);
            result.put("errorMessage", e.getMessage());
        }
        return result;
    }

    // ==================== 取值 / 求值 ====================

    private Resolved resolve(PlcRuleConditionEntity c) {
        if (c.getVarName() != null && !c.getVarName().isEmpty()) {
            PlcVariableEntity v = variableService.getByVarName(c.getDeviceCode(), c.getVarName());
            if (v == null) {
                throw new IllegalArgumentException("点表变量不存在: " + c.getDeviceCode() + "/" + c.getVarName());
            }
            Integer strLen = "STRING".equalsIgnoreCase(v.getDataType()) ? v.getStrLength() : null;
            return new Resolved(c.getDeviceCode(), v.getVarAddress(), v.getDataType(), strLen);
        }
        if (c.getVarAddress() == null || c.getVarAddress().isEmpty()) {
            throw new IllegalArgumentException("条件未配置 var_name 也未配置 var_address: ruleId=" + c.getRuleId());
        }
        Integer strLen = "STRING".equalsIgnoreCase(c.getDataType()) ? 0 : null;
        return new Resolved(c.getDeviceCode(), c.getVarAddress(), c.getDataType(), strLen);
    }

    private Object readValue(Resolved ra, Map<String, Object> tickCache) {
        String key = ra.device + "#" + ra.address + "#" + ra.type + "#" + ra.strLen;
        if (tickCache.containsKey(key)) {
            return tickCache.get(key);
        }
        PlcDataType t = PlcDataType.of(ra.type);
        Object val = readWriteService.read(ra.device, ra.address, t, ra.strLen);
        tickCache.put(key, val);
        return val;
    }

    private boolean evaluateCondition(PlcRuleConditionEntity c, Object value) {
        String op = c.getOperator() == null ? "" : c.getOperator().toUpperCase();
        switch (op) {
            case "TRUE":
                return asBool(value);
            case "FALSE":
                return !asBool(value);
            case "EQ":
            case "NE":
            case "GT":
            case "GE":
            case "LT":
            case "LE":
                return compare(op, value, c.getExpectedValue());
            case "BETWEEN":
                return between(value, c.getExpectedValue());
            default:
                log.warn("未知运算符: {}", op);
                return false;
        }
    }

    private boolean asBool(Object value) {
        if (value instanceof Boolean) return (Boolean) value;
        if (value instanceof Number) return ((Number) value).intValue() != 0;
        return false;
    }

    private boolean between(Object value, String expected) {
        if (expected == null) return false;
        String[] parts = expected.split(",");
        if (parts.length != 2) return false;
        try {
            double v = toDouble(value);
            double lo = Double.parseDouble(parts[0].trim());
            double hi = Double.parseDouble(parts[1].trim());
            return v >= lo && v <= hi;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private double toDouble(Object value) {
        if (value instanceof Number) return ((Number) value).doubleValue();
        return Double.parseDouble(String.valueOf(value));
    }

    private boolean compare(String op, Object value, String expected) {
        if (expected == null) {
            return "EQ".equals(op) ? value == null : "NE".equals(op);
        }
        if (value instanceof Number && isNumeric(expected)) {
            double v = ((Number) value).doubleValue();
            double e = Double.parseDouble(expected);
            switch (op) {
                case "EQ": return v == e;
                case "NE": return v != e;
                case "GT": return v > e;
                case "GE": return v >= e;
                case "LT": return v < e;
                case "LE": return v <= e;
            }
        }
        String vs = value == null ? "" : String.valueOf(value);
        int cmp = vs.compareTo(expected);
        switch (op) {
            case "EQ": return vs.equals(expected);
            case "NE": return !vs.equals(expected);
            case "GT": return cmp > 0;
            case "GE": return cmp >= 0;
            case "LT": return cmp < 0;
            case "LE": return cmp <= 0;
        }
        return false;
    }

    private boolean isNumeric(String s) {
        try {
            Double.parseDouble(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private String resolveTemplate(String template, Map<String, Object> captured) {
        if (template == null || StringUtils.isBlank(template)) {
            try {
                return OM.writeValueAsString(captured);
            } catch (Exception e) {
                return "{}";
            }
        }
        String result = template;
        for (Map.Entry<String, Object> e : captured.entrySet()) {
            String placeholder = "${" + e.getKey() + "}";
            if (result.contains(placeholder)) {
                result = result.replace(placeholder, e.getValue() == null ? "" : String.valueOf(e.getValue()));
            }
        }
        return result;
    }

    // ==================== 内部类型 ====================

    private static final class Resolved {
        final String device;
        final String address;
        final String type;
        final Integer strLen;

        Resolved(String device, String address, String type, Integer strLen) {
            this.device = device;
            this.address = address;
            this.type = type;
            this.strLen = strLen;
        }
    }

    /** 逻辑表达式求值器：支持 AND/OR/NOT/括号，变量名引用条件的 alias（缺省用 varName） */
    private static final class LogicEvaluator {
        static boolean eval(String expr, Map<String, Boolean> vars) {
            List<String> tokens = tokenize(expr);
            if (tokens.isEmpty()) return false;
            try {
                return new Parser(tokens, vars).parseExpr();
            } catch (Exception e) {
                throw new IllegalArgumentException("逻辑表达式语法错误: " + expr, e);
            }
        }

        static List<String> tokenize(String expr) {
            List<String> out = new ArrayList<>();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < expr.length(); i++) {
                char c = expr.charAt(i);
                if (Character.isWhitespace(c)) { flush(sb, out); continue; }
                if (c == '(' || c == ')') { flush(sb, out); out.add(String.valueOf(c)); continue; }
                if (Character.isLetterOrDigit(c) || c == '_') { sb.append(c); continue; }
                // 其它字符忽略
            }
            flush(sb, out);
            return out;
        }

        static void flush(StringBuilder sb, List<String> out) {
            if (sb.length() > 0) { out.add(sb.toString()); sb.setLength(0); }
        }

        static class Parser {
            final List<String> tokens;
            final Map<String, Boolean> vars;
            int pos = 0;

            Parser(List<String> tokens, Map<String, Boolean> vars) {
                this.tokens = tokens;
                this.vars = vars;
            }

            boolean parseExpr() {
                boolean v = parseTerm();
                while (pos < tokens.size() && "OR".equals(tokens.get(pos).toUpperCase())) {
                    pos++;
                    v = v || parseTerm();
                }
                return v;
            }

            boolean parseTerm() {
                boolean v = parseFactor();
                while (pos < tokens.size() && "AND".equals(tokens.get(pos).toUpperCase())) {
                    pos++;
                    v = v && parseFactor();
                }
                return v;
            }

            boolean parseFactor() {
                if (pos >= tokens.size()) return false;
                String t = tokens.get(pos);
                String up = t.toUpperCase();
                if ("NOT".equals(up)) {
                    pos++;
                    return !parseFactor();
                }
                if ("(".equals(t)) {
                    pos++;
                    boolean v = parseExpr();
                    if (pos < tokens.size() && ")".equals(tokens.get(pos))) {
                        pos++;
                    } else {
                        throw new IllegalArgumentException("缺少右括号");
                    }
                    return v;
                }
                pos++;
                return vars.getOrDefault(t, false);
            }
        }
    }

    /** 评估结果（供手动评估接口返回） */
    public static final class RuleEvalResult {
        private final boolean satisfied;
        private final Map<String, Object> captured;
        private final List<ConditionResult> detail;

        RuleEvalResult(boolean satisfied, Map<String, Object> captured, List<ConditionResult> detail) {
            this.satisfied = satisfied;
            this.captured = captured;
            this.detail = detail;
        }

        public boolean isSatisfied() { return satisfied; }
        public Map<String, Object> getCaptured() { return captured; }
        public List<ConditionResult> getDetail() { return detail; }
    }

    /** 单条件评估结果 */
    public static final class ConditionResult {
        private final PlcRuleConditionEntity condition;
        private final Object value;
        private final boolean ok;
        private final String error;

        ConditionResult(PlcRuleConditionEntity condition, Object value, boolean ok) {
            this(condition, value, ok, null);
        }

        ConditionResult(PlcRuleConditionEntity condition, Object value, boolean ok, String error) {
            this.condition = condition;
            this.value = value;
            this.ok = ok;
            this.error = error;
        }

        public PlcRuleConditionEntity getCondition() { return condition; }
        public Object getValue() { return value; }
        public boolean isOk() { return ok; }
        public String getError() { return error; }
    }
}
