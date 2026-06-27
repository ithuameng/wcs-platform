package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.orchestration.OrderPoolOrchestrator;
import com.warehouse.simulator.service.pool.ActiveChannelManager;
import com.warehouse.simulator.service.pool.OrderPoolService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * query_order_pool 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class QueryOrderPoolTool implements AiTool {
    private final ActiveChannelManager activeChannelManager;
    private final OrderPoolOrchestrator orderPoolOrchestrator;
    private final OrderPoolService orderPoolService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(QueryOrderPoolTool.class);

    public QueryOrderPoolTool(ActiveChannelManager activeChannelManager, OrderPoolOrchestrator orderPoolOrchestrator, OrderPoolService orderPoolService, ToolRegistry toolRegistry) {
        this.activeChannelManager = activeChannelManager;
        this.orderPoolOrchestrator = orderPoolOrchestrator;
        this.orderPoolService = orderPoolService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("query_order_pool", this::execute);
        log.info("[QueryOrderPoolTool] 已注册");
    }

    @Override
    public String getName() {
        return "query_order_pool";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_order_pool");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_order_pool");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    JSONObject result = new JSONObject();

                    // 基本统计
                    int currentSize = orderPoolService.getCurrentSize();
                    long totalPooled = orderPoolService.getTotalPooledCount();
                    int aisleCount = orderPoolService.getAisleCount();
                    result.set("currentSize", currentSize);
                    result.set("totalPooledCount", totalPooled);
                    result.set("aisleCount", aisleCount);

                    // 按巷道分布
                    JSONArray aisleBreakdown = new JSONArray();
                    List<Map.Entry<String, Integer>> aisleCounts = orderPoolService.getAisleOrderCounts();
                    for (Map.Entry<String, Integer> e : aisleCounts) {
                        JSONObject item = new JSONObject();
                        item.set("aisleCode", e.getKey());
                        item.set("orderCount", e.getValue());
                        aisleBreakdown.add(item);
                    }
                    result.set("aisleBreakdown", aisleBreakdown);

                    // 活跃/静默通道
                    List<String> activeAisles = activeChannelManager.getActiveChannels();
                    List<String> silentAisles = activeChannelManager.getSilentChannels();
                    result.set("activeChannels", activeAisles);
                    result.set("silentChannels", silentAisles);
                    result.set("activeChannelCount", activeChannelManager.getActiveCount());
                    result.set("silentChannelCount", activeChannelManager.getSilentCount());
                    result.set("maxActiveChannels", activeChannelManager.getMaxActiveChannels());

                    // 编排开关与状态
                    boolean poolEnabled = orderPoolOrchestrator.isEnabled();
                    boolean isOrchestrating = orderPoolOrchestrator.isOrchestrating();
                    result.set("poolEnabled", poolEnabled);
                    result.set("orchestrating", isOrchestrating);

                    // 上轮编排统计
                    OrderPoolOrchestrator.OrchestrateStats stats = orderPoolOrchestrator.getLastStats();
                    JSONObject lastStats = new JSONObject();
                    lastStats.set("totalCount", stats.totalCount);
                    lastStats.set("successCount", stats.successCount);
                    lastStats.set("failCount", stats.failCount);
                    lastStats.set("remainingCount", stats.remainingCount);
                    lastStats.set("durationMs", stats.durationMs);
                    if (stats.failDetails != null && !stats.failDetails.isEmpty()) {
                        JSONArray failArr = new JSONArray();
                        for (Map.Entry<String, String> fd : stats.failDetails) {
                            JSONObject f = new JSONObject();
                            f.set("taskNo", fd.getKey());
                            f.set("reason", fd.getValue());
                            failArr.add(f);
                        }
                        lastStats.set("failDetails", failArr);
                    }
                    result.set("lastOrchestrateStats", lastStats);

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[query_order_pool] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
