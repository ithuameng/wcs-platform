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
 * query_agv_fleet 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class QueryAgvFleetTool implements AiTool {
    private final AgvTaskQueue agvTaskQueue;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(QueryAgvFleetTool.class);

    public QueryAgvFleetTool(AgvTaskQueue agvTaskQueue, ToolRegistry toolRegistry) {
        this.agvTaskQueue = agvTaskQueue;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("query_agv_fleet", this::execute);
        log.info("[QueryAgvFleetTool] 已注册");
    }

    @Override
    public String getName() {
        return "query_agv_fleet";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_agv_fleet");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_agv_fleet");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    List<AgvTaskQueue.AgvStatus> fleet = agvTaskQueue.getFleetStatus();
                    JSONArray result = new JSONArray();

                    for (AgvTaskQueue.AgvStatus agv : fleet) {
                        JSONObject item = new JSONObject();
                        item.set("agvId", agv.agvId);
                        item.set("busy", agv.busy);
                        item.set("queueSize", agv.sharedQueueSize);
                        result.add(item);
                    }

                    JSONObject wrapper = new JSONObject();
                    wrapper.set("fleet", result);
                    wrapper.set("total", fleet.size());
                    long busy = fleet.stream().filter(a -> a.busy).count();
                    wrapper.set("busyCount", busy);
                    wrapper.set("idleCount", fleet.size() - busy);
                    return wrapper.toString();
                }
        } catch (Exception e) {
            log.error("[query_agv_fleet] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
