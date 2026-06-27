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
 * cancel_tasks_batch 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class CancelTasksBatchTool implements AiTool {
    private final WmsTaskService wmsTaskService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(CancelTasksBatchTool.class);

    public CancelTasksBatchTool(WmsTaskService wmsTaskService, ToolRegistry toolRegistry) {
        this.wmsTaskService = wmsTaskService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("cancel_tasks_batch", this::execute);
        log.info("[CancelTasksBatchTool] 已注册");
    }

    @Override
    public String getName() {
        return "cancel_tasks_batch";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("cancel_tasks_batch");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("cancel_tasks_batch");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    JSONArray taskNos = args.get("taskNos") instanceof JSONArray
                            ? (JSONArray) args.get("taskNos")
                            : null;

                    if (taskNos == null || taskNos.isEmpty()) {
                        return "{\"error\": \"taskNos 数组不能为空\"}";
                    }

                    JSONObject resp = new JSONObject();
                    JSONArray successList = new JSONArray();
                    JSONArray failList = new JSONArray();

                    for (int i = 0; i < taskNos.size(); i++) {
                        String taskNo = taskNos.getStr(i);
                        if (taskNo == null || taskNo.trim().isEmpty()) continue;
                        taskNo = taskNo.trim();

                        try {
                            Map<String, Object> result = wmsTaskService.cancelTask(taskNo);
                            boolean ok = result.get("success") instanceof Boolean
                                    ? (Boolean) result.get("success") : false;
                            if (ok) {
                                successList.add(taskNo);
                            } else {
                                JSONObject fail = new JSONObject();
                                fail.set("taskNo", taskNo);
                                fail.set("reason", result.getOrDefault("reason", result.getOrDefault("message", "未知错误")));
                                failList.add(fail);
                            }
                        } catch (Exception e) {
                            JSONObject fail = new JSONObject();
                            fail.set("taskNo", taskNo);
                            fail.set("reason", e.getMessage());
                            failList.add(fail);
                        }
                    }

                    resp.set("success", failList.isEmpty());
                    resp.set("total", taskNos.size());
                    resp.set("successCount", successList.size());
                    resp.set("failCount", failList.size());
                    resp.set("successList", successList);
                    resp.set("failList", failList);
                    return resp.toString();
                }
        } catch (Exception e) {
            log.error("[cancel_tasks_batch] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
