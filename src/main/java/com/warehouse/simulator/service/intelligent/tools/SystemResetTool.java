package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.queue.AgvTaskQueue;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.pool.OrderPoolService;
import com.warehouse.simulator.service.position.PositionService;
import com.warehouse.simulator.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * system_reset 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class SystemResetTool implements AiTool {
    private final AgvTaskQueue agvTaskQueue;
    private final OrderPoolService orderPoolService;
    private final PositionService positionService;
    private final TaskPlanStore taskPlanStore;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(SystemResetTool.class);

    public SystemResetTool(AgvTaskQueue agvTaskQueue, OrderPoolService orderPoolService, PositionService positionService, TaskPlanStore taskPlanStore, ToolRegistry toolRegistry) {
        this.agvTaskQueue = agvTaskQueue;
        this.orderPoolService = orderPoolService;
        this.positionService = positionService;
        this.taskPlanStore = taskPlanStore;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("system_reset", this::execute);
        log.info("[SystemResetTool] 已注册");
    }

    @Override
    public String getName() {
        return "system_reset";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("system_reset");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("system_reset");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String action = args.getStr("action");
                    if (action == null || action.trim().isEmpty()) {
                        return "{\"error\": \"action 不能为空，可选: clear_agv_queue/unlock_all/full_reset\"}";
                    }
                    action = action.trim();
                    if ("full_reset".equals(action)) {
                        String confirm = args.getStr("confirm", "");
                        if (!"YES".equalsIgnoreCase(confirm)) {
                            return "{\"error\": \"full_reset 会清空所有数据（AGV队列+库位锁+蓄单池+任务），请传入 confirm=YES 二次确认\"}";
                        }
                    }

                    try {
                        JSONObject resp = new JSONObject();
                        resp.set("action", action);
                        switch (action) {
                            case "clear_agv_queue": {
                                agvTaskQueue.clearAll();
                                resp.set("success", true);
                                resp.set("message", "AGV队列已清空，所有 AGV 已标记空闲");
                                break;
                            }
                            case "unlock_all": {
                                int count = positionService.forceUnlockAll();
                                resp.set("success", true);
                                resp.set("message", "已解锁 " + count + " 个 LOCKED 库位");
                                resp.set("count", count);
                                break;
                            }
                            case "full_reset": {
                                agvTaskQueue.clearAll();
                                int unlocked = positionService.forceUnlockAll();
                                int poolCount = orderPoolService.clearAll();
                                taskPlanStore.clearAll();
                                resp.set("success", true);
                                resp.set("message", "系统已完全重置");
                                resp.set("unlockedLocations", unlocked);
                                resp.set("clearedPoolOrders", poolCount);
                                resp.set("agvQueueCleared", true);
                                resp.set("tasksCleared", true);
                                break;
                            }
                            default:
                                return "{\"error\": \"未知 action: " + action + "\"}";
                        }
                        return resp.toString();
                    } catch (Exception e) {
                        log.error("系统重置失败: action={}", action, e);
                        return "{\"error\": \"操作异常: " + e.getMessage() + "\"}";
                    }
                }
        } catch (Exception e) {
            log.error("[system_reset] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
