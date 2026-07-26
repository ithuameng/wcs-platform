package com.warehouse.wcs.plc.controller;

import com.warehouse.wcs.plc.entity.PlcRuleConditionEntity;
import com.warehouse.wcs.plc.entity.PlcRuleEntity;
import com.warehouse.wcs.plc.entity.PlcRuleWriteEntity;
import com.warehouse.wcs.plc.engine.PlcRuleEngine;
import com.warehouse.wcs.plc.service.PlcRuleService;
import com.warehouse.wcs.plc.service.PlcRuleWriteService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PLC 复合条件规则 REST API（路径前缀 /api/plc/rule）
 *
 * 提供规则头 + 条件的增删改查、缓存刷新，以及「手动评估（不触发）」用于调试。
 */
@RestController
@RequestMapping("/api/plc/rule")
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcRuleController {

    private final PlcRuleService ruleService;
    private final PlcRuleEngine ruleEngine;
    private final PlcRuleWriteService writeService;

    public PlcRuleController(PlcRuleService ruleService, PlcRuleEngine ruleEngine, PlcRuleWriteService writeService) {
        this.ruleService = ruleService;
        this.ruleEngine = ruleEngine;
        this.writeService = writeService;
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

    /** 手动评估某规则（不触发动作），返回是否满足 + 各条件当前值与捕获值，便于调试 */
    @PostMapping("/evaluate/{ruleCode}")
    public Map<String, Object> evaluate(@PathVariable String ruleCode) {
        try {
            PlcRuleEntity rule = ruleService.getByCode(ruleCode);
            if (rule == null) {
                return fail("规则不存在: " + ruleCode);
            }
            PlcRuleEngine.RuleEvalResult res = ruleEngine.evaluate(rule, false);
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
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    // ==================== 工具 ====================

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
