package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.position.PositionService;
import com.warehouse.simulator.service.task.TaskPlanStore;
import com.warehouse.simulator.service.wms.WmsTaskService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * create_task 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class CreateTaskTool implements AiTool {
    private final PositionService positionService;
    private final TaskPlanStore taskPlanStore;
    private final WmsTaskService wmsTaskService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(CreateTaskTool.class);

    public CreateTaskTool(PositionService positionService, TaskPlanStore taskPlanStore, WmsTaskService wmsTaskService, ToolRegistry toolRegistry) {
        this.positionService = positionService;
        this.taskPlanStore = taskPlanStore;
        this.wmsTaskService = wmsTaskService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("create_task", this::execute);
        log.info("[CreateTaskTool] 已注册");
    }

    @Override
    public String getName() {
        return "create_task";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("create_task");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("create_task");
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

                    String taskType = args.getStr("taskType", "INBOUND");
                    String fromCode = args.getStr("fromCode", "");
                    String toCode = args.getStr("toCode", "");

                    try {
                        // ---- 前置校验：编码是否在数据库中存在 ----
                        if (!fromCode.isEmpty() && positionService.getPosition(fromCode) == null) {
                            return "{\"error\": \"源位置编码 " + fromCode + " 在数据库中不存在！请先用 query_locations(zone_type=对应区域, detail=true) 拿到真实编码\"}";
                        }
                        if (!toCode.isEmpty() && positionService.getPosition(toCode) == null) {
                            return "{\"error\": \"目标位置编码 " + toCode + " 在数据库中不存在！请先用 query_locations(zone_type=对应区域, detail=true) 拿到真实编码\"}";
                        }

                        // ---- 任务号去重：自动追加递增后缀，避免 AI 盲猜 ----
                        String originalTaskNo = taskNo;
                        if (taskPlanStore.exists(taskNo)) {
                            int suffix = 2;
                            while (taskPlanStore.exists(taskNo + "-V" + suffix) && suffix < 100) {
                                suffix++;
                            }
                            taskNo = taskNo + "-V" + suffix;
                            log.info("任务号去重: {} -> {} (原编号已存在)", originalTaskNo, taskNo);
                        }

                        Map<String, Object> result;
                        switch (taskType) {
                            case "INBOUND":
                                if (fromCode.isEmpty() || toCode.isEmpty()) {
                                    return "{\"error\": \"入库任务需要 fromCode(缓存区位) 和 toCode(存储区位)\"}";
                                }
                                result = wmsTaskService.processInbound(taskNo, fromCode, toCode);
                                break;
                            case "OUTBOUND":
                                if (fromCode.isEmpty()) {
                                    return "{\"error\": \"出库任务需要 fromCode(存储区位)\"}";
                                }
                                result = wmsTaskService.processOutbound(taskNo, fromCode);
                                break;
                            case "MOVE":
                                if (fromCode.isEmpty() || toCode.isEmpty()) {
                                    return "{\"error\": \"移库任务需要 fromCode(源存储区位) 和 toCode(目标存储区位)\"}";
                                }
                                result = wmsTaskService.processMove(taskNo, fromCode, toCode);
                                break;
                            default:
                                return "{\"error\": \"不支持的任务类型: " + taskType + "，可选: INBOUND/OUTBOUND/MOVE\"}";
                        }

                        boolean success = result.get("success") instanceof Boolean ? (Boolean) result.get("success") : false;
                        if (!success) {
                            return "{\"error\": \"任务创建失败: " + result.getOrDefault("message", "未知错误") + "\"}";
                        }

                        JSONObject resp = new JSONObject(result);
                        // 如果任务号被去重修改过，在响应中注明
                        if (!taskNo.equals(originalTaskNo)) {
                            resp.put("originalTaskNo", originalTaskNo);
                            resp.put("dedupNote", "任务号 " + originalTaskNo + " 已存在，自动分配为 " + taskNo);
                        }
                        return resp.toString();
                    } catch (RuntimeException e) {
                        log.error("创建任务失败: {}", taskNo, e);
                        return "{\"error\": \"任务创建失败: " + e.getMessage() + "\"}";
                    }
                }
        } catch (Exception e) {
            log.error("[create_task] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
