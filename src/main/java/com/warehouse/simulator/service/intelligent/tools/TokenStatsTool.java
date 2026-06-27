package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONObject;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.TokenTracker;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * token_stats 工具 — 查询 AI Token 消耗统计和成本
 */
@Component
public class TokenStatsTool implements AiTool {
    private static final Logger log = LoggerFactory.getLogger(TokenStatsTool.class);
    private final TokenTracker tokenTracker;
    private final ToolRegistry toolRegistry;

    public TokenStatsTool(TokenTracker tokenTracker, ToolRegistry toolRegistry) {
        this.tokenTracker = tokenTracker;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("token_stats", this::execute);
        log.info("[TokenStatsTool] 已注册");
    }

    @Override
    public String getName() { return "token_stats"; }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("token_stats");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("token_stats");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            JSONObject stats = tokenTracker.getStats();
            stats.set("summary", tokenTracker.getSummary());
            stats.set("modelPrices", "qwen-plus: 输入¥0.002/k, 输出¥0.008/k; qwen-max: 输入¥0.02/k, 输出¥0.06/k");
            return stats.toString();
        } catch (Exception e) {
            log.error("[token_stats] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
