package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONObject;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.HealthCheckScheduler;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * health_history 工具 — 查看定时健康巡检历史趋势（v4.3）
 */
@Component
public class HealthHistoryTool implements AiTool {
    private static final Logger log = LoggerFactory.getLogger(HealthHistoryTool.class);
    private final HealthCheckScheduler scheduler;
    private final ToolRegistry toolRegistry;

    public HealthHistoryTool(HealthCheckScheduler scheduler, ToolRegistry toolRegistry) {
        this.scheduler = scheduler;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("health_history", this::execute);
        log.info("[HealthHistoryTool] 已注册");
    }

    @Override
    public String getName() { return "health_history"; }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("health_history");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("health_history");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            String action = args.getStr("action", "recent");
            int limit = args.getInt("limit", 30);

            JSONObject result = new JSONObject();
            result.set("currentStatus", scheduler.getCurrentStatus());

            switch (action) {
                case "recent":
                    result.set("recent", scheduler.getHistory(limit));
                    break;
                case "alerts":
                    result.set("alerts", scheduler.getAlerts(limit));
                    break;
                case "status":
                    // 只返回当前状态
                    break;
                default:
                    return "{\"error\": \"未知 action: " + action + "，可选: recent/alerts/status\"}";
            }

            return result.toString();
        } catch (Exception e) {
            log.error("[health_history] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
