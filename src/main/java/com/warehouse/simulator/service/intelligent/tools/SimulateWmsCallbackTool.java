package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.TaskPlan;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.task.TaskPlanStore;
import com.warehouse.simulator.service.wms.WmsCallbackService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * simulate_wms_callback 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class SimulateWmsCallbackTool implements AiTool {
    private final TaskPlanStore taskPlanStore;
    private final WmsCallbackService wmsCallbackService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(SimulateWmsCallbackTool.class);

    public SimulateWmsCallbackTool(TaskPlanStore taskPlanStore, WmsCallbackService wmsCallbackService, ToolRegistry toolRegistry) {
        this.taskPlanStore = taskPlanStore;
        this.wmsCallbackService = wmsCallbackService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("simulate_wms_callback", this::execute);
        log.info("[SimulateWmsCallbackTool] 已注册");
    }

    @Override
    public String getName() {
        return "simulate_wms_callback";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("simulate_wms_callback");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("simulate_wms_callback");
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

                    String status = args.getStr("status", "DONE").trim();
                    TaskPlan plan = taskPlanStore.getPlan(taskNo);
                    if (plan == null) {
                        return "{\"error\": \"任务不存在: " + taskNo + "\"}";
                    }

                    try {
                        wmsCallbackService.notifyStatus(plan, status);
                        JSONObject resp = new JSONObject();
                        resp.set("success", true);
                        resp.set("message", "WMS回调已触发: taskNo=" + taskNo + ", status=" + status);
                        resp.set("taskNo", taskNo);
                        resp.set("status", status);
                        return resp.toString();
                    } catch (Exception e) {
                        log.error("模拟WMS回调失败: {} status={}", taskNo, status, e);
                        return "{\"error\": \"回调异常: " + e.getMessage() + "\"}";
                    }
                }
        } catch (Exception e) {
            log.error("[simulate_wms_callback] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
