package com.warehouse.wcs.plc.controller;

import com.warehouse.wcs.plc.entity.*;
import com.warehouse.wcs.plc.engine.PlcRuleEngine;
import com.warehouse.wcs.plc.service.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PLC 复合条件规则 REST API（路径前缀 /api/plc/rule）
 *
 * 提供规则头 + 条件的增删改查、缓存刷新，以及「手动评估」和「模拟执行」用于调试，
 * 以及「触发历史」查询用于可视化时间线。
 */
@RestController
@RequestMapping("/api/plc/rule")
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcRuleController {

    private final PlcRuleService ruleService;
    private final PlcRuleEngine ruleEngine;
    private final PlcRuleWriteService writeService;
    private final PlcRuleFireHistoryService fireHistoryService;
    private final PlcRuleActionLogService actionLogService;

    public PlcRuleController(PlcRuleService ruleService,
                             PlcRuleEngine ruleEngine,
                             PlcRuleWriteService writeService,
                             PlcRuleFireHistoryService fireHistoryService,
                             PlcRuleActionLogService actionLogService) {
        this.ruleService = ruleService;
        this.ruleEngine = ruleEngine;
        this.writeService = writeService;
        this.fireHistoryService = fireHistoryService;
        this.actionLogService = actionLogService;
    }

    // ==================== 规则头 ====================

    @PostMapping("/save")
    public Map<String, Object> saveRule(@RequestBody PlcRuleEntity entity) {
        try {
            PlcRuleEntity saved = ruleService.saveRule(entity);
            return ok("data", toRuleMap(saved));
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @GetMapping("/list")
    public Map<String, Object> listRule() {
        try {
            List<Map<String, Object>> data = new ArrayList<>();
            for (PlcRuleEntity r : ruleService.listAll()) {
                data.add(toRuleMap(r));
            }
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/delete/{id}")
    public Map<String, Object> deleteRule(@PathVariable Long id) {
        try {
            boolean ok = ruleService.deleteRule(id);
            return result(ok, ok ? "删除成功" : "规则不存在");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    // ==================== 条件行 ====================

    @PostMapping("/condition/save")
    public Map<String, Object> saveCondition(@RequestBody PlcRuleConditionEntity entity) {
        try {
            PlcRuleConditionEntity saved = ruleService.saveCondition(entity);
            return ok("data", saved);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @GetMapping("/condition/list")
    public Map<String, Object> listCondition(@RequestParam Long ruleId) {
        try {
            List<Map<String, Object>> data = new ArrayList<>();
            for (PlcRuleConditionEntity c : ruleService.listConditions(ruleId)) {
                data.add(toConditionMap(c));
            }
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/condition/delete/{id}")
    public Map<String, Object> deleteCondition(@PathVariable Long id) {
        try {
            boolean ok = ruleService.deleteCondition(id);
            return result(ok, ok ? "删除成功" : "条件不存在");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    // ==================== 写回动作（action_type 含 WRITE 时生效） ====================

    @PostMapping("/write/save")
    public Map<String, Object> saveWrite(@RequestBody PlcRuleWriteEntity entity) {
        try {
            PlcRuleWriteEntity saved = writeService.save(entity);
            return ok("data", saved);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @GetMapping("/write/list")
    public Map<String, Object> listWrite(@RequestParam Long ruleId) {
        try {
            List<Map<String, Object>> data = new ArrayList<>();
            for (PlcRuleWriteEntity w : writeService.listByRuleId(ruleId)) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", w.getId());
                m.put("ruleId", w.getRuleId());
                m.put("deviceCode", w.getDeviceCode());
                m.put("varName", w.getVarName());
                m.put("varAddress", w.getVarAddress());
                m.put("dataType", w.getDataType());
                m.put("writeValue", w.getWriteValue());
                m.put("seq", w.getSeq());
                m.put("description", w.getDescription());
                data.add(m);
            }
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    @PostMapping("/write/delete/{id}")
    public Map<String, Object> deleteWrite(@PathVariable Long id) {
        try {
            boolean ok = writeService.delete(id);
            return result(ok, ok ? "删除成功" : "写回动作不存在");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    // ==================== 其它 ====================

    @PostMapping("/reload")
    public Map<String, Object> reload() {
        try {
            ruleService.reloadCache();
            return result(true, "规则缓存已刷新");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 手动评估某规则（从 PLC 读实时值，不触发动作），返回是否满足 + 各条件明细 */
    @PostMapping("/evaluate/{ruleCode}")
    public Map<String, Object> evaluate(@PathVariable String ruleCode) {
        try {
            PlcRuleEntity rule = ruleService.getByCode(ruleCode);
            if (rule == null) {
                return fail("规则不存在: " + ruleCode);
            }
            PlcRuleEngine.RuleEvalResult res = ruleEngine.evaluate(rule, false);
            return buildEvalResponse(ruleCode, res);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /**
     * 模拟执行——传入 mock 值代替 PLC 实时值，预览规则是否满足，不触发动作。
     *
     * 请求体：{ "ruleCode": "...", "mockValues": { "alias1": 1, "alias2": 50 } }
     */
    @PostMapping("/simulate")
    public Map<String, Object> simulate(@RequestBody Map<String, Object> body) {
        try {
            String ruleCode = (String) body.get("ruleCode");
            if (ruleCode == null || ruleCode.isEmpty()) {
                return fail("ruleCode 不能为空");
            }
            PlcRuleEntity rule = ruleService.getByCode(ruleCode);
            if (rule == null) {
                return fail("规则不存在: " + ruleCode);
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> mockValues = (Map<String, Object>) body.getOrDefault("mockValues", new LinkedHashMap<>());
            PlcRuleEngine.RuleEvalResult res = ruleEngine.simulate(rule, mockValues);
            return buildEvalResponse(ruleCode, res);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 查询触发历史（最近 N 条，按时间倒序，用于列表展示） */
    @GetMapping("/fire-history")
    public Map<String, Object> fireHistory(@RequestParam String ruleCode,
                                           @RequestParam(defaultValue = "20") int limit) {
        try {
            if (ruleCode == null || ruleCode.isEmpty()) {
                return fail("ruleCode 不能为空");
            }
            List<PlcRuleFireHistoryEntity> list = fireHistoryService.getRecentByRule(ruleCode, limit);
            return ok("data", toFireHistoryList(list));
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 查询触发历史（按时间范围，升序，用于图表展示） */
    @GetMapping("/fire-history/chart")
    public Map<String, Object> fireHistoryChart(@RequestParam String ruleCode,
                                                @RequestParam(defaultValue = "24") int hours) {
        try {
            if (ruleCode == null || ruleCode.isEmpty()) {
                return fail("ruleCode 不能为空");
            }
            List<PlcRuleFireHistoryEntity> list = fireHistoryService.getByRuleAndTimeRange(ruleCode, hours);
            return ok("data", toFireHistoryList(list));
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 查询所有规则的触发统计（触发次数 + 最近触发时间） */
    @GetMapping("/fire-history/stats")
    public Map<String, Object> fireStats() {
        try {
            return ok("data", fireHistoryService.getFireStats());
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 查询动作执行日志（按触发历史ID） */
    @GetMapping("/action-log/{historyId}")
    public Map<String, Object> actionLog(@PathVariable Long historyId) {
        try {
            List<PlcRuleActionLogEntity> list = actionLogService.getByHistoryId(historyId);
            List<Map<String, Object>> data = new ArrayList<>();
            for (PlcRuleActionLogEntity log : list) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", log.getId());
                m.put("historyId", log.getHistoryId());
                m.put("ruleCode", log.getRuleCode());
                m.put("actionType", log.getActionType());
                m.put("success", log.getSuccess());
                m.put("durationMs", log.getDurationMs());
                m.put("errorMessage", log.getErrorMessage());
                m.put("actionSummary", log.getActionSummary());
                m.put("createTime", log.getCreateTime() != null
                        ? log.getCreateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                        : null);
                data.add(m);
            }
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 手动重试一条失败的动作（重试成功则更新原记录，失败不新增） */
    @PostMapping("/action-log/{id}/retry")
    public Map<String, Object> retryAction(@PathVariable Long id) {
        try {
            PlcRuleActionLogEntity original = actionLogService.getById(id);
            if (original == null) {
                return fail("动作日志不存在: " + id);
            }
            // 执行重试
            Map<String, Object> retryResult = ruleEngine.retryAction(
                    original.getRuleCode(), original.getActionType(), original.getActionSummary());
            boolean success = (Boolean) retryResult.get("success");
            Object dur = retryResult.get("durationMs");
            if (success) {
                // 重试成功：更新原记录为成功
                original.setSuccess(true);
                original.setDurationMs(dur instanceof Number ? ((Number) dur).longValue() : 0);
                original.setErrorMessage(null);
                actionLogService.update(original);
                return ok("data", original);
            } else {
                // 重试失败：不新增记录，返回错误
                return fail((String) retryResult.get("errorMessage"));
            }
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    // ==================== 工具 ====================

    private List<Map<String, Object>> toFireHistoryList(List<PlcRuleFireHistoryEntity> list) {
        List<Map<String, Object>> data = new ArrayList<>();
        for (PlcRuleFireHistoryEntity h : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", h.getId());
            m.put("ruleCode", h.getRuleCode());
            m.put("ruleName", h.getRuleName());
            m.put("deviceCode", h.getDeviceCode());
            m.put("satisfied", h.getSatisfied());
            m.put("triggered", h.getTriggered());
            m.put("captured", h.getCaptured());
            m.put("detail", h.getDetail());
            m.put("actionType", h.getActionType());
            m.put("createTime", h.getCreateTime() != null
                    ? h.getCreateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                    : null);
            data.add(m);
        }
        return data;
    }

    /** 构建评估响应（evaluate / simulate 共用） */
    private Map<String, Object> buildEvalResponse(String ruleCode, PlcRuleEngine.RuleEvalResult res) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ruleCode", ruleCode);
        data.put("satisfied", res.isSatisfied());
        data.put("captured", res.getCaptured());
        List<Map<String, Object>> detail = new ArrayList<>();
        for (PlcRuleEngine.ConditionResult cr : res.getDetail()) {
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
            detail.add(m);
        }
        data.put("detail", detail);
        return ok("data", data);
    }

    private Map<String, Object> toRuleMap(PlcRuleEntity r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("ruleCode", r.getRuleCode());
        m.put("ruleName", r.getRuleName());
        m.put("enabled", r.getEnabled());
        m.put("triggerMode", r.getTriggerMode());
        m.put("debounceMs", r.getDebounceMs());
        m.put("logicExpr", r.getLogicExpr());
        m.put("actionType", r.getActionType());
        m.put("actionConfig", r.getActionConfig());
        m.put("payloadTemplate", r.getPayloadTemplate());
        m.put("description", r.getDescription());
        m.put("conditionCount", ruleService.listConditions(r.getId()).size());
        return m;
    }

    private Map<String, Object> toConditionMap(PlcRuleConditionEntity c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("ruleId", c.getRuleId());
        m.put("deviceCode", c.getDeviceCode());
        m.put("varName", c.getVarName());
        m.put("varAddress", c.getVarAddress());
        m.put("dataType", c.getDataType());
        m.put("operator", c.getOperator());
        m.put("expectedValue", c.getExpectedValue());
        m.put("alias", c.getAlias());
        m.put("seq", c.getSeq());
        m.put("description", c.getDescription());
        return m;
    }

    private Map<String, Object> ok(String key, Object data) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put(key, data);
        return r;
    }

    private Map<String, Object> result(boolean success, String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", success);
        r.put("message", message);
        return r;
    }

    private Map<String, Object> fail(String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", false);
        r.put("message", message);
        return r;
    }
}