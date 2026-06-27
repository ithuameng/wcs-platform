package com.warehouse.simulator.service.intelligent.tools;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.SceneConfig;
import com.warehouse.simulator.service.config.SceneConfigService;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.*;

/**
 * query_scenes 工具实现类（v3.10 自动迁移）
 * <p>
 * 查询场景列表/当前激活场景/对比/切换激活。从 AiService 中提取。
 */
@Component
public class QueryScenesTool implements AiTool {
    private static final Logger log = LoggerFactory.getLogger(QueryScenesTool.class);

    private final SceneConfigService sceneConfigService;
    private final CompareScenesTool compareScenesTool;
    private final ToolRegistry toolRegistry;

    public QueryScenesTool(SceneConfigService sceneConfigService,
                           CompareScenesTool compareScenesTool,
                           ToolRegistry toolRegistry) {
        this.sceneConfigService = sceneConfigService;
        this.compareScenesTool = compareScenesTool;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("query_scenes", this::execute);
        log.info("[QueryScenesTool] 已注册");
    }

    @Override
    public String getName() { return "query_scenes"; }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_scenes");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_scenes");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            String action = args.getStr("action", "list");
            String sceneCode = args.getStr("sceneCode", "");
            switch (action) {
                case "list":
                    return listScenesForAi();
                case "active":
                    return activeSceneForAi();
                case "compare":
                    JSONObject compareArgs = new JSONObject();
                    compareArgs.set("sceneCodes", sceneCode);
                    return compareScenesTool.execute(compareArgs);
                case "activate":
                    return activateSceneForAi(sceneCode);
                default:
                    return "{\"error\": \"未知 action: " + action + "，可选: list/active/compare/activate\"}";
            }
        } catch (Exception e) {
            log.error("[query_scenes] 执行失败", e);
            return "{\"error\": \"" + e.getMessage() + "\"}";
        }
    }

    // ── 辅助方法 ──

    private String listScenesForAi() {
        List<com.warehouse.simulator.entity.SceneConfigEntity> entities = sceneConfigService.listAllEntities();
        SceneConfig active = sceneConfigService.getActiveScene();

        JSONObject result = new JSONObject();
        result.set("activeSceneCode", active != null ? active.getSceneCode() : null);
        result.set("totalCount", entities.size());

        JSONArray scenes = new JSONArray();
        for (com.warehouse.simulator.entity.SceneConfigEntity e : entities) {
            JSONObject s = new JSONObject();
            s.set("sceneCode", e.getSceneCode());
            s.set("sceneName", e.getSceneName());
            s.set("description", e.getDescription());
            s.set("latentEnabled", e.getLatentEnabled());
            s.set("carryEnabled", e.getCarryEnabled());
            s.set("inboundEnabled", e.getInboundEnabled());
            s.set("outboundEnabled", e.getOutboundEnabled());
            s.set("moveEnabled", e.getMoveEnabled());
            s.set("dockStrategy", e.getDockStrategy());
            s.set("orderPoolEnabled", e.getOrderPoolEnabled());
            s.set("globalDirect", e.getGlobalDirect());
            s.set("active", Boolean.TRUE.equals(e.getActive()));
            scenes.add(s);
        }
        result.set("scenes", scenes);
        return result.toString();
    }

    private String activeSceneForAi() {
        SceneConfig active = sceneConfigService.getActiveScene();
        if (active == null) {
            return "{\"error\": \"无激活场景\"}";
        }

        JSONObject result = new JSONObject();
        result.set("sceneCode", active.getSceneCode());
        result.set("sceneName", active.getSceneName());
        result.set("description", active.getDescription());
        result.set("latentEnabled", active.isLatentEnabled());
        result.set("carryEnabled", active.isCarryEnabled());
        result.set("inboundEnabled", active.isInboundEnabled());
        result.set("outboundEnabled", active.isOutboundEnabled());
        result.set("moveEnabled", active.isMoveEnabled());
        result.set("replenishEnabled", active.isReplenishEnabled());
        result.set("dockStrategy", active.getDockStrategy().name());
        result.set("globalDirect", active.isGlobalDirect());
        result.set("directAisles", active.getDirectAisles());
        result.set("orderPoolEnabled", active.isOrderPoolEnabled());
        result.set("accumulationSeconds", active.getAccumulationSeconds());
        result.set("maxActiveChannels", active.getMaxActiveChannels());
        result.set("replenishAutoStart", active.isReplenishAutoStart());
        result.set("replenishThreshold", active.getReplenishThreshold());
        result.set("replenishIntervalSec", active.getReplenishIntervalSec());
        result.set("aislePriorityEnabled", active.isAislePriorityEnabled());
        result.set("aislePriorityMaxWaitMs", active.getAislePriorityMaxWaitMs());
        result.set("hotAisleEnabled", active.isHotAisleEnabled());
        result.set("highPriorityAisles", active.getHighPriorityAisles());
        result.set("hotAisleBoostFactor", active.getHotAisleBoostFactor());
        result.set("inboundStrategyChain", active.getInboundStrategyChain());
        result.set("outboundStrategyChain", active.getOutboundStrategyChain());
        result.set("replenishStrategyChain", active.getReplenishStrategyChain());
        result.set("moveStrategyChain", active.getMoveStrategyChain());
        return result.toString();
    }

    private String activateSceneForAi(String sceneCode) {
        if (sceneCode == null || sceneCode.trim().isEmpty()) {
            return "{\"error\": \"请提供要切换的场景编码\"}";
        }
        try {
            SceneConfig result = sceneConfigService.activateSceneByCode(sceneCode.trim());
            if (result == null) {
                return "{\"error\": \"场景 " + sceneCode + " 切换失败，请检查编码是否存在\"}";
            }
            JSONObject resp = new JSONObject();
            resp.set("success", true);
            resp.set("activeScene", result.getSceneCode());
            resp.set("sceneName", result.getSceneName());
            resp.set("message", "已切换到场景: " + result.getSceneName() + " (" + result.getSceneCode() + ")");
            return resp.toString();
        } catch (IllegalStateException e) {
            return "{\"error\": \"切换被阻止: " + e.getMessage() + "\"}";
        } catch (Exception e) {
            log.error("场景切换失败: {}", sceneCode, e);
            return "{\"error\": \"切换异常: " + e.getMessage() + "\"}";
        }
    }
}
