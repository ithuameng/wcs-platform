package com.warehouse.wcs.controller;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.entity.CustomStrategyEntity;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.config.CustomStrategyService;
import com.warehouse.wcs.service.orchestration.StrategyChainFactory;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 自定义策略管理 REST API
 */
@RestController
@RequestMapping("/api/custom-strategy")
public class CustomStrategyController {

    private final CustomStrategyService customStrategyService;
    private final StrategyChainFactory strategyChainFactory;

    public CustomStrategyController(CustomStrategyService customStrategyService,
                                    StrategyChainFactory strategyChainFactory) {
        this.customStrategyService = customStrategyService;
        this.strategyChainFactory = strategyChainFactory;
    }

    /** 获取所有自定义策略列表 */
    @GetMapping("/list")
    public Map<String, Object> listAll() {
        List<CustomStrategyEntity> entities = customStrategyService.listAll();
        List<Map<String, Object>> list = entities.stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.getId());
            m.put("strategyName", e.getStrategyName());
            m.put("displayName", e.getDisplayName());
            m.put("description", e.getDescription());
            m.put("taskType", e.getTaskType());
            m.put("enabled", e.getEnabled());
            m.put("createTime", e.getCreateTime());
            m.put("stepCount", parseStepCount(e.getStepDefinitions()));
            return m;
        }).collect(Collectors.toList());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", list);
        return result;
    }

    /** 获取单个策略详情 */
    @GetMapping("/{id}")
    public Map<String, Object> getById(@PathVariable Long id) {
        CustomStrategyEntity entity = customStrategyService.getById(id);
        Map<String, Object> result = new LinkedHashMap<>();
        if (entity == null) {
            result.put("success", false);
            result.put("message", "策略不存在");
        } else {
            result.put("success", true);
            result.put("data", toMap(entity));
        }
        return result;
    }

    /** 保存或更新 */
    @PostMapping("/save")
    public Map<String, Object> save(@RequestBody Map<String, Object> body) {
        // 保存前语义校验：串联引用范围、zone/state 枚举合法性
        List<String> errors = validateSteps(body.get("stepDefinitions"));
        if (!errors.isEmpty()) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", false);
            result.put("message", "步骤配置校验未通过");
            result.put("errors", errors);
            return result;
        }

        CustomStrategyEntity entity = fromMap(body);
        CustomStrategyEntity saved = customStrategyService.saveOrUpdate(entity);
        // 保存成功后刷新策略链工厂缓存，使最新步骤定义立即生效
        strategyChainFactory.refreshCustomStrategies();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "自定义策略已保存");
        result.put("data", toMap(saved));
        return result;
    }

    /** 删除 */
    @PostMapping("/delete/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        boolean ok = customStrategyService.delete(id);
        if (ok) {
            // 删除成功后刷新缓存，避免已删除策略仍被加载
            strategyChainFactory.refreshCustomStrategies();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", ok);
        result.put("message", ok ? "已删除" : "删除失败");
        return result;
    }

    /** 获取可用 Step 原子列表（供前端低代码编排选择） */
    @GetMapping("/atoms")
    public Map<String, Object> getAtoms() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        Map<String, Object> data = new LinkedHashMap<>();
        // AGV 类型
        data.put("stepTypes", Arrays.stream(StepType.values())
                .map(t -> { Map<String,String> m = new LinkedHashMap<>(); m.put("value", t.name()); m.put("label", t.getDesc()); return m; })
                .collect(Collectors.toList()));
        // 区域类型
        data.put("zoneTypes", Arrays.stream(ZoneType.values())
                .map(z -> { Map<String,String> m = new LinkedHashMap<>(); m.put("value", z.name()); m.put("label", z.getDesc()); return m; })
                .collect(Collectors.toList()));
        // 位置状态
        data.put("positionStates", Arrays.stream(PositionState.values())
                .map(s -> { Map<String,String> m = new LinkedHashMap<>(); m.put("value", s.name()); m.put("label", s.getDesc()); return m; })
                .collect(Collectors.toList()));
        // 内置策略列表（供参考）
        data.put("builtinStrategies", strategyChainFactory.getRegisteredStrategyNames());
        result.put("data", data);
        return result;
    }

    // ==================== 模型转换 ====================

    private Map<String, Object> toMap(CustomStrategyEntity entity) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", entity.getId());
        m.put("strategyName", entity.getStrategyName());
        m.put("displayName", entity.getDisplayName());
        m.put("description", entity.getDescription());
        m.put("taskType", entity.getTaskType());
        m.put("enabled", entity.getEnabled());
        m.put("stepDefinitions", entity.getStepDefinitions());
        m.put("createTime", entity.getCreateTime());
        m.put("updateTime", entity.getUpdateTime());
        // 解析 stepDefinitions 为数组方便前端使用
        if (entity.getStepDefinitions() != null && !entity.getStepDefinitions().isEmpty()) {
            try {
                m.put("steps", JSONUtil.parseArray(entity.getStepDefinitions()));
            } catch (Exception ignored) {}
        }
        return m;
    }

    private CustomStrategyEntity fromMap(Map<String, Object> body) {
        CustomStrategyEntity entity = new CustomStrategyEntity();
        if (body.get("id") != null) {
            Object idVal = body.get("id");
            entity.setId(idVal instanceof Number ? ((Number) idVal).longValue() : Long.parseLong(idVal.toString()));
        }
        entity.setStrategyName((String) body.get("strategyName"));
        entity.setDisplayName((String) body.get("displayName"));
        entity.setDescription((String) body.get("description"));
        entity.setTaskType((String) body.get("taskType"));
        entity.setEnabled(body.get("enabled") instanceof Boolean ? (Boolean) body.get("enabled") : true);

        // stepDefinitions: 前端传数组或字符串
        Object stepsVal = body.get("stepDefinitions");
        if (stepsVal instanceof List) {
            entity.setStepDefinitions(JSONUtil.toJsonStr(stepsVal));
        } else if (stepsVal instanceof String) {
            entity.setStepDefinitions((String) stepsVal);
        }
        return entity;
    }

    private int parseStepCount(String stepDefinitions) {
        if (stepDefinitions == null || stepDefinitions.isEmpty()) return 0;
        try {
            JSONArray arr = JSONUtil.parseArray(stepDefinitions);
            return arr.size();
        } catch (Exception e) {
            return 0;
        }
    }

    // ==================== 保存前语义校验 ====================

    private static final Set<String> VALID_SCOPES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "SAME_AISLE", "SAME_ROW", "SAME_ROW_PREFERRED",
            "NEAREST_AISLE", "CODE_ASC", "CODE_DESC", "DESIGNATED", "ANY")));

    /**
     * 保存前对步骤定义做语义校验：
     * 1) stepType / zone / state / scope 枚举合法性
     * 2) 串联引用范围（useStepToAsFrom 只能引用已完成步骤；第一步不能用 usePrevToAsFrom）
     * 3) fallbackSources 的 zone / expectState / scope 合法性
     * 4) DESIGNATED scope 必须配套 designatedCodes
     */
    private List<String> validateSteps(Object stepsVal) {
        List<String> errors = new ArrayList<>();
        if (stepsVal == null) {
            errors.add("步骤定义不能为空");
            return errors;
        }
        JSONArray arr;
        try {
            if (stepsVal instanceof String) {
                arr = JSONUtil.parseArray((String) stepsVal);
            } else if (stepsVal instanceof List) {
                arr = JSONUtil.parseArray(JSONUtil.toJsonStr(stepsVal));
            } else {
                errors.add("步骤定义格式非法");
                return errors;
            }
        } catch (Exception e) {
            errors.add("步骤定义不是合法的 JSON 数组");
            return errors;
        }
        if (arr == null || arr.isEmpty()) {
            errors.add("步骤定义不能为空");
            return errors;
        }

        int totalSteps = arr.size();
        for (int i = 0; i < totalSteps; i++) {
            int stepNo = i + 1;
            cn.hutool.json.JSONObject obj = arr.getJSONObject(i);
            if (obj == null) {
                errors.add("步骤 #" + stepNo + " 配置为空");
                continue;
            }
            String prefix = "步骤 #" + stepNo + " ";

            // 1. stepType
            String stepType = obj.getStr("stepType", "CARRY");
            if (!isValidEnum(StepType.values(), stepType)) {
                errors.add(prefix + "stepType '" + stepType + "' 非法，可选值: " + enumNames(StepType.values()));
            }

            // 2. zone
            validateZoneField(errors, prefix, "fromZone", obj.getStr("fromZone"));
            validateZoneField(errors, prefix, "toZone", obj.getStr("toZone"));

            // 3. state
            validateStateField(errors, prefix, "fromExpect", obj.getStr("fromExpect"));
            validateStateField(errors, prefix, "toExpect", obj.getStr("toExpect"));
            validateStateField(errors, prefix, "fromAfter", obj.getStr("fromAfter"));
            validateStateField(errors, prefix, "toAfter", obj.getStr("toAfter"));

            // 4. scope（主查找）
            String primaryScope = obj.getStr("primaryScope", "");
            if (!primaryScope.isEmpty() && !VALID_SCOPES.contains(primaryScope.toUpperCase())) {
                errors.add(prefix + "primaryScope '" + primaryScope + "' 非法，可选值: " + VALID_SCOPES);
            }
            if (primaryScope.toUpperCase().equals("DESIGNATED") && isBlank(obj.getStr("designatedCodes"))) {
                errors.add(prefix + "primaryScope=DESIGNATED 需要配置 designatedCodes");
            }

            // 5. 串联引用范围
            int useStepToAsFrom = obj.getInt("useStepToAsFrom", 0);
            if (useStepToAsFrom > 0 && useStepToAsFrom >= stepNo) {
                errors.add(prefix + "useStepToAsFrom=" + useStepToAsFrom
                        + " 只能引用已完成步骤（当前第 " + stepNo + " 步，可引用 1~" + (stepNo - 1) + "）");
            }
            if (i == 0 && obj.getBool("usePrevToAsFrom", false)) {
                errors.add(prefix + "usePrevToAsFrom 在第一步无效（没有上一步可串联），请移除该配置");
            }

            // 6. fallbackSources
            JSONArray fbArr = obj.getJSONArray("fallbackSources");
            if (fbArr != null) {
                for (int j = 0; j < fbArr.size(); j++) {
                    cn.hutool.json.JSONObject fbObj = fbArr.getJSONObject(j);
                    if (fbObj == null) {
                        errors.add(prefix + "降级源 #" + (j + 1) + " 配置为空");
                        continue;
                    }
                    String fbPrefix = prefix + "降级源 #" + (j + 1) + " ";
                    String zone = fbObj.getStr("zone");
                    if (zone == null || zone.isEmpty()) {
                        errors.add(fbPrefix + "zone 不能为空");
                    } else if (!isValidEnum(ZoneType.values(), zone)) {
                        errors.add(fbPrefix + "zone '" + zone + "' 非法");
                    }
                    String state = fbObj.getStr("expectState");
                    if (state != null && !state.isEmpty() && !isValidEnum(PositionState.values(), state)) {
                        errors.add(fbPrefix + "expectState '" + state + "' 非法");
                    }
                    String scope = fbObj.getStr("scope", "CODE_ASC");
                    if (!VALID_SCOPES.contains(scope.toUpperCase())) {
                        errors.add(fbPrefix + "scope '" + scope + "' 非法，可选值: " + VALID_SCOPES);
                    }
                    if (scope.toUpperCase().equals("DESIGNATED") && isBlank(fbObj.getStr("designatedCodes"))) {
                        errors.add(fbPrefix + "scope=DESIGNATED 需要配置 designatedCodes");
                    }
                }
            }
        }
        return errors;
    }

    private void validateZoneField(List<String> errors, String prefix, String field, String value) {
        if (value != null && !value.isEmpty() && !isValidEnum(ZoneType.values(), value)) {
            errors.add(prefix + field + " '" + value + "' 非法，可选值: " + enumNames(ZoneType.values()));
        }
    }

    private void validateStateField(List<String> errors, String prefix, String field, String value) {
        if (value != null && !value.isEmpty() && !isValidEnum(PositionState.values(), value)) {
            errors.add(prefix + field + " '" + value + "' 非法，可选值: " + enumNames(PositionState.values()));
        }
    }

    private <T extends Enum<T>> boolean isValidEnum(T[] values, String name) {
        for (T v : values) {
            if (v.name().equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private <T extends Enum<T>> String enumNames(T[] values) {
        return Arrays.stream(values).map(Enum::name).collect(Collectors.joining(", "));
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
