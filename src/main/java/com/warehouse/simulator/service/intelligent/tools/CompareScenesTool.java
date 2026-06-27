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
 * compare_scenes 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class CompareScenesTool implements AiTool {
    private final SceneConfigService sceneConfigService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(CompareScenesTool.class);

    public CompareScenesTool(SceneConfigService sceneConfigService, ToolRegistry toolRegistry) {
        this.sceneConfigService = sceneConfigService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("compare_scenes", this::execute);
        log.info("[CompareScenesTool] 已注册");
    }

    @Override
    public String getName() {
        return "compare_scenes";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("compare_scenes");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("compare_scenes");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String codes = args.getStr("sceneCodes");
                    if (codes == null || codes.isEmpty() || !codes.contains(",")) {
                        return "{\"error\": \"请提供逗号分隔的两个场景编码(sceneCodes)，如 STANDARD,GLOBAL_DIRECT\"}";
                    }
                    String[] parts = codes.split(",", 2);
                    SceneConfig s1 = sceneConfigService.getByCode(parts[0].trim());
                    SceneConfig s2 = sceneConfigService.getByCode(parts[1].trim());

                    if (s1 == null) return "{\"error\": \"场景不存在: " + parts[0].trim() + "\"}";
                    if (s2 == null) return "{\"error\": \"场景不存在: " + parts[1].trim() + "\"}";

                    JSONObject result = new JSONObject();
                    result.set("scene1", parts[0].trim());
                    result.set("scene2", parts[1].trim());
                    result.set("scene1Name", s1.getSceneName());
                    result.set("scene2Name", s2.getSceneName());

                    // 并排详情
                    JSONObject scene1Detail = ToolHelper.buildSceneDetail(s1);
                    JSONObject scene2Detail = ToolHelper.buildSceneDetail(s2);
                    result.set("scene1Detail", scene1Detail);
                    result.set("scene2Detail", scene2Detail);

                    // 差异
                    JSONArray diffs = new JSONArray();
                    ToolHelper.compareField(diffs, "场景名称", s1.getSceneName(), s2.getSceneName());
                    ToolHelper.compareField(diffs, "潜伏AGV", s1.isLatentEnabled(), s2.isLatentEnabled());
                    ToolHelper.compareField(diffs, "搬运AGV", s1.isCarryEnabled(), s2.isCarryEnabled());
                    ToolHelper.compareField(diffs, "入库", s1.isInboundEnabled(), s2.isInboundEnabled());
                    ToolHelper.compareField(diffs, "出库", s1.isOutboundEnabled(), s2.isOutboundEnabled());
                    ToolHelper.compareField(diffs, "移库", s1.isMoveEnabled(), s2.isMoveEnabled());
                    ToolHelper.compareField(diffs, "补空架", s1.isReplenishEnabled(), s2.isReplenishEnabled());
                    ToolHelper.compareField(diffs, "接驳位策略", s1.getDockStrategy().name(), s2.getDockStrategy().name());
                    ToolHelper.compareField(diffs, "全域直运", s1.isGlobalDirect(), s2.isGlobalDirect());
                    ToolHelper.compareField(diffs, "蓄单池", s1.isOrderPoolEnabled(), s2.isOrderPoolEnabled());
                    ToolHelper.compareField(diffs, "蓄单时长(s)", s1.getAccumulationSeconds(), s2.getAccumulationSeconds());
                    ToolHelper.compareField(diffs, "最大活跃通道", s1.getMaxActiveChannels(), s2.getMaxActiveChannels());
                    ToolHelper.compareField(diffs, "自动补空架", s1.isReplenishAutoStart(), s2.isReplenishAutoStart());
                    ToolHelper.compareField(diffs, "补空架阈值", s1.getReplenishThreshold(), s2.getReplenishThreshold());
                    ToolHelper.compareField(diffs, "补空架间隔(s)", s1.getReplenishIntervalSec(), s2.getReplenishIntervalSec());
                    ToolHelper.compareField(diffs, "巷道优先", s1.isAislePriorityEnabled(), s2.isAislePriorityEnabled());
                    ToolHelper.compareField(diffs, "巷道优先最大等待(ms)", s1.getAislePriorityMaxWaitMs(), s2.getAislePriorityMaxWaitMs());
                    ToolHelper.compareField(diffs, "热力巷道", s1.isHotAisleEnabled(), s2.isHotAisleEnabled());
                    ToolHelper.compareField(diffs, "热力巷道白名单", s1.getHighPriorityAisles(), s2.getHighPriorityAisles());
                    ToolHelper.compareField(diffs, "入库策略链", String.join(",", s1.getInboundStrategyChain()),
                            String.join(",", s2.getInboundStrategyChain()));
                    ToolHelper.compareField(diffs, "出库策略链", String.join(",", s1.getOutboundStrategyChain()),
                            String.join(",", s2.getOutboundStrategyChain()));
                    ToolHelper.compareField(diffs, "补空架策略链", String.join(",", s1.getReplenishStrategyChain()),
                            String.join(",", s2.getReplenishStrategyChain()));
                    ToolHelper.compareField(diffs, "移库策略链", String.join(",", s1.getMoveStrategyChain()),
                            String.join(",", s2.getMoveStrategyChain()));

                    result.set("differences", diffs);
                    result.set("diffCount", diffs.size());

                    // 摘要建议
                    JSONArray suggestions = new JSONArray();
                    if (diffs.isEmpty()) {
                        suggestions.add("两个场景配置完全相同，无需切换");
                    } else {
                        suggestions.add("共发现 " + diffs.size() + " 处差异");

                        // 策略链差异建议
                        boolean chainDiff = false;
                        for (int i = 0; i < diffs.size(); i++) {
                            if (diffs.getJSONObject(i).getStr("field").contains("策略链")) {
                                chainDiff = true;
                                break;
                            }
                        }
                        if (chainDiff) {
                            suggestions.add("策略链不同 → 执行逻辑和降级策略有差异，切换后任务行为会变化");
                        }

                        // AGV 配置差异
                        if (!s1.isLatentEnabled() && s2.isLatentEnabled()) {
                            suggestions.add("切换后潜伏AGV将从" + (s1.isLatentEnabled() ? "启用" : "禁用")
                                    + "变为" + (s2.isLatentEnabled() ? "启用" : "禁用"));
                        }
                        if (!s1.isCarryEnabled() && s2.isCarryEnabled()) {
                            suggestions.add("切换后搬运AGV将从" + (s1.isCarryEnabled() ? "启用" : "禁用")
                                    + "变为" + (s2.isCarryEnabled() ? "启用" : "禁用"));
                        }
                    }
                    result.set("suggestions", suggestions);

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[compare_scenes] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
