package com.warehouse.simulator.controller;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONUtil;
import com.warehouse.simulator.entity.CustomStrategyEntity;
import com.warehouse.simulator.model.CustomStrategy;
import com.warehouse.simulator.model.PositionState;
import com.warehouse.simulator.model.StepType;
import com.warehouse.simulator.model.ZoneType;
import com.warehouse.simulator.service.config.CustomStrategyService;
import com.warehouse.simulator.service.orchestration.StrategyChainFactory;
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
        CustomStrategyEntity entity = fromMap(body);
        CustomStrategyEntity saved = customStrategyService.saveOrUpdate(entity);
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
}
