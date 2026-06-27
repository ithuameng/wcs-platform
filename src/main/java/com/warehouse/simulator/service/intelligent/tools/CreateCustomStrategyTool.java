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
 * create_custom_strategy 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class CreateCustomStrategyTool implements AiTool {
    private final CustomStrategyService customStrategyService;
    private final StrategyChainFactory strategyChainFactory;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(CreateCustomStrategyTool.class);

    public CreateCustomStrategyTool(CustomStrategyService customStrategyService, StrategyChainFactory strategyChainFactory, ToolRegistry toolRegistry) {
        this.customStrategyService = customStrategyService;
        this.strategyChainFactory = strategyChainFactory;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("create_custom_strategy", this::execute);
        log.info("[CreateCustomStrategyTool] 已注册");
    }

    @Override
    public String getName() {
        return "create_custom_strategy";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("create_custom_strategy");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("create_custom_strategy");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String strategyName = args.getStr("strategyName");
                    if (strategyName == null || strategyName.trim().isEmpty()) {
                        return "{\"error\": \"strategyName 不能为空\"}";
                    }

                    String taskType = args.getStr("taskType", "INBOUND");
                    String displayName = args.getStr("displayName", strategyName);
                    String description = args.getStr("description", "");

                    JSONArray stepsArr = args.getJSONArray("steps");
                    if (stepsArr == null || stepsArr.isEmpty()) {
                        return "{\"error\": \"steps 不能为空，至少需要一个步骤\"}";
                    }

                    // 校验步骤基本字段
                    for (int i = 0; i < stepsArr.size(); i++) {
                        JSONObject step = stepsArr.getJSONObject(i);
                        String stepType = step.getStr("stepType", "");
                        String fromZone = step.getStr("fromZone", "");
                        String toZone = step.getStr("toZone", "");

                        if (!"LATENT".equals(stepType) && !"CARRY".equals(stepType)) {
                            return "{\"error\": \"Step \" + (i + 1) + \" stepType 必须是 LATENT 或 CARRY，当前: " + stepType + "\"}";
                        }
                        if (fromZone.isEmpty() || toZone.isEmpty()) {
                            return "{\"error\": \"Step \" + (i + 1) + \" fromZone/toZone 不能为空\"}";
                        }

                        // 补充默认值
                        step.set("stepNo", step.getInt("stepNo", i + 1));
                        step.set("fromExpect", step.getStr("fromExpect", "HAS_RACK_GOODS"));
                        step.set("fromAfter", step.getStr("fromAfter", "FREE"));
                        step.set("toExpect", step.getStr("toExpect", "FREE"));
                        step.set("toAfter", step.getStr("toAfter", "HAS_RACK_GOODS"));
                        step.set("label", step.getStr("label", "Step " + (i + 1)));
                        step.set("usePrevToAsFrom", step.getBool("usePrevToAsFrom", false));
                        step.set("useStepToAsFrom", step.getInt("useStepToAsFrom", 0));
                    }

                    // 构建 Entity
                    CustomStrategyEntity entity = new CustomStrategyEntity();
                    entity.setStrategyName(strategyName.trim());
                    entity.setDisplayName(displayName);
                    entity.setDescription(description);
                    entity.setTaskType(taskType);
                    entity.setStepDefinitions(stepsArr.toString());
                    entity.setEnabled(true);

                    // 保存
                    try {
                        customStrategyService.saveOrUpdate(entity);
                        strategyChainFactory.refreshCustomStrategies();
                    } catch (Exception e) {
                        log.error("保存自定义策略失败: {}", strategyName, e);
                        return "{\"error\": \"保存失败: " + e.getMessage() + "\"}";
                    }

                    JSONObject resp = new JSONObject();
                    resp.set("success", true);
                    resp.set("strategyName", strategyName);
                    resp.set("taskType", taskType);
                    resp.set("stepCount", stepsArr.size());
                    resp.set("message", "策略 '" + strategyName + "' 已保存并注册到策略链工厂。可在场景配置的策略链中引用。");
                    return resp.toString();
                }
        } catch (Exception e) {
            log.error("[create_custom_strategy] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
