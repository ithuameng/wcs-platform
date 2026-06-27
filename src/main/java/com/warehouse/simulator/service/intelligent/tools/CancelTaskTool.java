package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.wms.WmsTaskService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * cancel_task 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class CancelTaskTool implements AiTool {
    private final WmsTaskService wmsTaskService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(CancelTaskTool.class);

    public CancelTaskTool(WmsTaskService wmsTaskService, ToolRegistry toolRegistry) {
        this.wmsTaskService = wmsTaskService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("cancel_task", this::execute);
        log.info("[CancelTaskTool] 已注册");
    }

    @Override
    public String getName() {
        return "cancel_task";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("cancel_task");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("cancel_task");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String taskNo = args.getStr("taskNo");
                    if (taskNo == null || taskNo.trim().isEmpty()) {
                        return "{\"error\": \"taskNo 不能为空\"}";
                    }
                    taskNo = taskNo.trim();

                    try {
                        Map<String, Object> result = wmsTaskService.cancelTask(taskNo);
                        boolean success = result.get("success") instanceof Boolean ? (Boolean) result.get("success") : false;

                        JSONObject resp = new JSONObject(result);
                        if (!success) {
                            String reason = (String) result.getOrDefault("reason", "");
                            if ("NOT_CANCELABLE".equals(reason)) {
                                // 任务已取货无法取消，提供额外提示
                                resp.set("suggestion", "任务步骤1已取货且已下发，如需强制停止请通过 GUI 操作面板处理");
                            }
                        }
                        return resp.toString();
                    } catch (Exception e) {
                        log.error("取消任务失败: {}", taskNo, e);
                        return "{\"error\": \"取消任务异常: " + e.getMessage() + "\"}";
                    }
                }
        } catch (Exception e) {
            log.error("[cancel_task] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
