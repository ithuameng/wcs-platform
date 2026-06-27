package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.DockStrategy;
import com.warehouse.simulator.model.SceneConfig;
import com.warehouse.simulator.service.config.SceneConfigService;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.intelligent.tools.ToolHelper;
import com.warehouse.simulator.service.orchestration.StrategyChainFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * create_scene 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class CreateSceneTool implements AiTool {
    private final SceneConfigService sceneConfigService;
    private final StrategyChainFactory strategyChainFactory;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(CreateSceneTool.class);

    public CreateSceneTool(SceneConfigService sceneConfigService, StrategyChainFactory strategyChainFactory, ToolRegistry toolRegistry) {
        this.sceneConfigService = sceneConfigService;
        this.strategyChainFactory = strategyChainFactory;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("create_scene", this::execute);
        log.info("[CreateSceneTool] 已注册");
    }

    @Override
    public String getName() {
        return "create_scene";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("create_scene");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("create_scene");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String sceneCode = args.getStr("sceneCode");
                    if (sceneCode == null || sceneCode.trim().isEmpty()) {
                        return "{\"error\": \"sceneCode 不能为空\"}";
                    }
                    String sceneName = args.getStr("sceneName");
                    if (sceneName == null || sceneName.trim().isEmpty()) {
                        return "{\"error\": \"sceneName 不能为空\"}";
                    }

                    // 检查场景编码是否已存在
                    SceneConfig existing = sceneConfigService.getByCode(sceneCode.trim());
                    if (existing != null) {
                        return "{\"error\": \"场景编码 '" + sceneCode + "' 已存在，不能重复创建。请使用其他编码或删除旧场景。\"}";
                    }

                    // 解析参数（参考 SceneConfigController.fromMap）
                    boolean latentEnabled = ToolHelper.getBoolArg(args, "latentEnabled", true);
                    boolean carryEnabled = ToolHelper.getBoolArg(args, "carryEnabled", true);
                    boolean inboundEnabled = ToolHelper.getBoolArg(args, "inboundEnabled", true);
                    boolean outboundEnabled = ToolHelper.getBoolArg(args, "outboundEnabled", true);
                    boolean moveEnabled = ToolHelper.getBoolArg(args, "moveEnabled", true);
                    boolean replenishEnabled = ToolHelper.getBoolArg(args, "replenishEnabled", true);
                    boolean globalDirect = ToolHelper.getBoolArg(args, "globalDirect", false);
                    boolean orderPoolEnabled = ToolHelper.getBoolArg(args, "orderPoolEnabled", true);
                    boolean aislePriorityEnabled = ToolHelper.getBoolArg(args, "aislePriorityEnabled", false);
                    boolean hotAisleEnabled = ToolHelper.getBoolArg(args, "hotAisleEnabled", false);
                    boolean replenishAutoStart = ToolHelper.getBoolArg(args, "replenishAutoStart", false);
                    boolean activateAfterCreate = ToolHelper.getBoolArg(args, "activateAfterCreate", false);

                    DockStrategy dockStrategy = DockStrategy.fromOrDefault(args.getStr("dockStrategy", "NORMAL"));

                    // 策略链
                    List<String> inboundChain = ToolHelper.toStrList(args.getJSONArray("inboundStrategyChain"));
                    List<String> outboundChain = ToolHelper.toStrList(args.getJSONArray("outboundStrategyChain"));
                    List<String> replenishChain = ToolHelper.toStrList(args.getJSONArray("replenishStrategyChain"));
                    List<String> moveChain = ToolHelper.toStrList(args.getJSONArray("moveStrategyChain"));

                    // 校验策略链中的策略名是否有效
                    Set<String> validNames = strategyChainFactory.getRegisteredStrategyNames();
                    String chainError = ToolHelper.validateChainNames(inboundChain, "入库策略链", validNames);
                    if (chainError != null) return chainError;
                    chainError = ToolHelper.validateChainNames(outboundChain, "出库策略链", validNames);
                    if (chainError != null) return chainError;
                    chainError = ToolHelper.validateChainNames(replenishChain, "补空架策略链", validNames);
                    if (chainError != null) return chainError;
                    chainError = ToolHelper.validateChainNames(moveChain, "移库策略链", validNames);
                    if (chainError != null) return chainError;

                    // 构建 SceneConfig 并保存
                    try {
                        SceneConfig scene = SceneConfig.builder()
                                .sceneCode(sceneCode.trim())
                                .sceneName(sceneName.trim())
                                .description(args.getStr("description", ""))
                                .latentEnabled(latentEnabled)
                                .carryEnabled(carryEnabled)
                                .inboundEnabled(inboundEnabled)
                                .outboundEnabled(outboundEnabled)
                                .moveEnabled(moveEnabled)
                                .replenishEnabled(replenishEnabled)
                                .inboundStrategyChain(inboundChain)
                                .outboundStrategyChain(outboundChain)
                                .replenishStrategyChain(replenishChain)
                                .moveStrategyChain(moveChain)
                                .directAisles(args.getStr("directAisles", ""))
                                .globalDirect(globalDirect)
                                .dockStrategy(dockStrategy)
                                .orderPoolEnabled(orderPoolEnabled)
                                .accumulationSeconds(args.getInt("accumulationSeconds", 300))
                                .maxActiveChannels(args.getInt("maxActiveChannels", 1))
                                .replenishAutoStart(replenishAutoStart)
                                .replenishThreshold(args.getInt("replenishThreshold", 3))
                                .replenishIntervalSec(args.getInt("replenishIntervalSec", 30))
                                .aislePriorityEnabled(aislePriorityEnabled)
                                .aislePriorityMaxWaitMs(args.getLong("aislePriorityMaxWaitMs", 600000L))
                                .hotAisleEnabled(hotAisleEnabled)
                                .highPriorityAisles(args.getStr("highPriorityAisles", ""))
                                .hotAisleBoostFactor(args.getInt("hotAisleBoostFactor", 2))
                                .taskFlowRules(args.getStr("taskFlowRules", "{}"))
                                .inboundTaskLabels(args.getStr("inboundTaskLabels", "{}"))
                                .build();

                        sceneConfigService.saveOrUpdate(scene);

                        // 构建响应
                        JSONObject resp = new JSONObject();
                        resp.set("success", true);
                        resp.set("sceneCode", scene.getSceneCode());
                        resp.set("sceneName", scene.getSceneName());
                        resp.set("message", "场景 '" + scene.getSceneName() + "' (" + scene.getSceneCode() + ") 已创建保存");

                        // 策略链摘要
                        JSONObject chainSummary = new JSONObject();
                        chainSummary.set("inbound", inboundChain);
                        chainSummary.set("outbound", outboundChain);
                        chainSummary.set("replenish", replenishChain);
                        chainSummary.set("move", moveChain);
                        resp.set("strategyChains", chainSummary);

                        // 是否激活
                        if (activateAfterCreate) {
                            try {
                                SceneConfig activated = sceneConfigService.activateSceneByCode(sceneCode.trim());
                                if (activated != null) {
                                    resp.set("activated", true);
                                    resp.set("message", resp.getStr("message") + "，已激活");
                                }
                            } catch (IllegalStateException e) {
                                resp.set("activated", false);
                                resp.set("activateWarning", "创建成功但无法自动激活: " + e.getMessage() + "。请稍后手动切换。");
                            }
                        }

                        return resp.toString();
                    } catch (Exception e) {
                        log.error("创建场景失败: {}", sceneCode, e);
                        return "{\"error\": \"创建场景异常: " + e.getMessage() + "\"}";
                    }
                }
        } catch (Exception e) {
            log.error("[create_scene] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
