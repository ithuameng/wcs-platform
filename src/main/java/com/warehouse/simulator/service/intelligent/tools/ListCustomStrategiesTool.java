package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.entity.CustomStrategyEntity;
import com.warehouse.simulator.service.config.CustomStrategyService;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.orchestration.StrategyChainFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * list_custom_strategies 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class ListCustomStrategiesTool implements AiTool {
    private final CustomStrategyService customStrategyService;
    private final StrategyChainFactory strategyChainFactory;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(ListCustomStrategiesTool.class);

    public ListCustomStrategiesTool(CustomStrategyService customStrategyService, StrategyChainFactory strategyChainFactory, ToolRegistry toolRegistry) {
        this.customStrategyService = customStrategyService;
        this.strategyChainFactory = strategyChainFactory;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("list_custom_strategies", this::execute);
        log.info("[ListCustomStrategiesTool] 已注册");
    }

    @Override
    public String getName() {
        return "list_custom_strategies";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("list_custom_strategies");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("list_custom_strategies");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    JSONObject result = new JSONObject();

                    // 内置策略列表（从 StrategyChainFactory 获取）
                    Set<String> builtinNames = strategyChainFactory.getRegisteredStrategyNames();
                    List<CustomStrategyEntity> customEntities = customStrategyService.listAll();
                    Set<String> customNames = new LinkedHashSet<>();
                    for (CustomStrategyEntity e : customEntities) {
                        customNames.add(e.getStrategyName());
                    }
                    // 内置 = 全部注册 - 自定义
                    Set<String> pureBuiltin = new LinkedHashSet<>(builtinNames);
                    pureBuiltin.removeAll(customNames);

                    JSONArray builtinArr = new JSONArray();
                    for (String name : pureBuiltin) {
                        StrategyChainFactory.StrategyCapability cap = strategyChainFactory.getStrategyCapability(name);
                        JSONObject item = new JSONObject();
                        item.set("name", name);
                        item.set("taskType", cap != null ? cap.taskType : "UNKNOWN");
                        item.set("needsLatent", cap != null && cap.needsLatent);
                        item.set("needsCarry", cap != null && cap.needsCarry);
                        item.set("needsDock", cap != null && cap.needsDock);
                        item.set("stepCount", cap != null ? cap.stepCount : 0);
                        builtinArr.add(item);
                    }
                    result.set("builtinStrategies", builtinArr);

                    JSONArray customArr = new JSONArray();
                    for (CustomStrategyEntity e : customEntities) {
                        JSONObject item = new JSONObject();
                        item.set("id", e.getId());
                        item.set("strategyName", e.getStrategyName());
                        item.set("displayName", e.getDisplayName());
                        item.set("description", e.getDescription());
                        item.set("taskType", e.getTaskType());
                        item.set("enabled", e.getEnabled());
                        item.set("stepDefinitions", e.getStepDefinitions());
                        customArr.add(item);
                    }
                    result.set("customStrategies", customArr);
                    result.set("builtinCount", builtinArr.size());
                    result.set("customCount", customArr.size());

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[list_custom_strategies] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
