package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.queue.AgvTaskQueue;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * manage_agv 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class ManageAgvTool implements AiTool {
    private final AgvTaskQueue agvTaskQueue;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(ManageAgvTool.class);

    public ManageAgvTool(AgvTaskQueue agvTaskQueue, ToolRegistry toolRegistry) {
        this.agvTaskQueue = agvTaskQueue;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("manage_agv", this::execute);
        log.info("[ManageAgvTool] 已注册");
    }

    @Override
    public String getName() {
        return "manage_agv";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("manage_agv");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("manage_agv");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String action = args.getStr("action");
                    if (action == null || action.trim().isEmpty()) {
                        return "{\"error\": \"action 不能为空，可选: force_idle/force_idle_all/status\"}";
                    }
                    action = action.trim();

                    try {
                        switch (action) {
                            case "force_idle": {
                                String agvId = args.getStr("agvId");
                                if (agvId == null || agvId.trim().isEmpty()) {
                                    return "{\"error\": \"action=force_idle 时 agvId 参数必填\"}";
                                }
                                boolean ok = agvTaskQueue.forceIdle(agvId.trim());
                                JSONObject resp = new JSONObject();
                                resp.set("success", ok);
                                resp.set("message", ok ? "AGV " + agvId + " 已强制空闲" : "AGV " + agvId + " 不存在");
                                return resp.toString();
                            }
                            case "force_idle_all": {
                                int count = agvTaskQueue.forceIdleAll();
                                JSONObject resp = new JSONObject();
                                resp.set("success", true);
                                resp.set("message", "已强制空闲 " + count + " 台 AGV");
                                resp.set("count", count);
                                return resp.toString();
                            }
                            case "status": {
                                JSONArray arr = new JSONArray();
                                for (AgvTaskQueue.AgvStatus s : agvTaskQueue.getFleetStatus()) {
                                    JSONObject item = new JSONObject();
                                    item.set("agvId", s.agvId);
                                    item.set("type", s.getTypeLabel());
                                    item.set("busy", s.busy);
                                    item.set("sharedQueueSize", s.sharedQueueSize);
                                    arr.add(item);
                                }
                                JSONObject resp = new JSONObject();
                                resp.set("agvs", arr);
                                resp.set("total", arr.size());
                                resp.set("busyCount", arr.stream().filter(o -> ((JSONObject) o).getBool("busy", false)).count());
                                return resp.toString();
                            }
                            default:
                                return "{\"error\": \"未知 action: " + action + "\"}";
                        }
                    } catch (Exception e) {
                        log.error("AGV管理操作失败: action={}", action, e);
                        return "{\"error\": \"操作异常: " + e.getMessage() + "\"}";
                    }
                }
        } catch (Exception e) {
            log.error("[manage_agv] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
