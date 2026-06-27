package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.SceneConfig;
import com.warehouse.simulator.service.config.SceneConfigService;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.intelligent.tools.ToolHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * modify_scene 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class ModifySceneTool implements AiTool {
    private final SceneConfigService sceneConfigService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(ModifySceneTool.class);

    public ModifySceneTool(SceneConfigService sceneConfigService, ToolRegistry toolRegistry) {
        this.sceneConfigService = sceneConfigService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("modify_scene", this::execute);
        log.info("[ModifySceneTool] 已注册");
    }

    @Override
    public String getName() {
        return "modify_scene";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("modify_scene");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("modify_scene");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    SceneConfig active = sceneConfigService.getActiveScene();
                    if (active == null) {
                        return "{\"error\": \"当前没有激活的场景\"}";
                    }

                    JSONObject changes = new JSONObject();
                    SceneConfig.SceneConfigBuilder builder = active.toBuilder();

                    // 蓄单池
                    if (args.containsKey("orderPoolEnabled")) {
                        boolean val = ToolHelper.getBoolArg(args, "orderPoolEnabled", active.isOrderPoolEnabled());
                        changes.set("蓄单池", active.isOrderPoolEnabled() + " → " + val);
                        builder.orderPoolEnabled(val);
                    }
                    if (args.containsKey("accumulationSeconds")) {
                        int old = active.getAccumulationSeconds();
                        int val = args.getInt("accumulationSeconds", old);
                        changes.set("蓄单倒计时(秒)", old + " → " + val);
                        builder.accumulationSeconds(val);
                    }
                    if (args.containsKey("maxActiveChannels")) {
                        int old = active.getMaxActiveChannels();
                        int val = args.getInt("maxActiveChannels", old);
                        changes.set("最大活跃通道数", old + " → " + val);
                        builder.maxActiveChannels(val);
                    }
                    if (args.containsKey("aislePriorityEnabled")) {
                        boolean val = ToolHelper.getBoolArg(args, "aislePriorityEnabled", active.isAislePriorityEnabled());
                        changes.set("巷道优先调度", active.isAislePriorityEnabled() + " → " + val);
                        builder.aislePriorityEnabled(val);
                    }

                    // 补空架
                    if (args.containsKey("replenishAutoStart")) {
                        boolean val = ToolHelper.getBoolArg(args, "replenishAutoStart", active.isReplenishAutoStart());
                        changes.set("自动补空架", active.isReplenishAutoStart() + " → " + val);
                        builder.replenishAutoStart(val);
                    }
                    if (args.containsKey("replenishThreshold")) {
                        int old = active.getReplenishThreshold();
                        int val = args.getInt("replenishThreshold", old);
                        changes.set("补空架阈值", old + " → " + val);
                        builder.replenishThreshold(val);
                    }
                    if (args.containsKey("replenishIntervalSec")) {
                        int old = active.getReplenishIntervalSec();
                        int val = args.getInt("replenishIntervalSec", old);
                        changes.set("补空架检测间隔(秒)", old + " → " + val);
                        builder.replenishIntervalSec(val);
                    }

                    if (changes.isEmpty()) {
                        return "{\"error\": \"未提供任何要修改的参数。可修改: orderPoolEnabled/accumulationSeconds/maxActiveChannels/aislePriorityEnabled/replenishAutoStart/replenishThreshold/replenishIntervalSec\"}";
                    }

                    try {
                        SceneConfig modified = builder.build();
                        sceneConfigService.saveOrUpdate(modified);
                        JSONObject resp = new JSONObject();
                        resp.set("success", true);
                        resp.set("sceneCode", modified.getSceneCode());
                        resp.set("sceneName", modified.getSceneName());
                        resp.set("changes", changes);
                        resp.set("message", "场景 '" + modified.getSceneName() + "' 已更新 " + changes.size() + " 项配置，已同步到运行时");
                        return resp.toString();
                    } catch (Exception e) {
                        log.error("修改场景参数失败: {}", active.getSceneCode(), e);
                        return "{\"error\": \"修改场景异常: " + e.getMessage() + "\"}";
                    }
                }
        } catch (Exception e) {
            log.error("[modify_scene] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
