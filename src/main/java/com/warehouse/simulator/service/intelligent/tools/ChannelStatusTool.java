package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.pool.ActiveChannelManager;
import com.warehouse.simulator.service.pool.OrderPoolService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * channel_status 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class ChannelStatusTool implements AiTool {
    private final ActiveChannelManager activeChannelManager;
    private final OrderPoolService orderPoolService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(ChannelStatusTool.class);

    public ChannelStatusTool(ActiveChannelManager activeChannelManager, OrderPoolService orderPoolService, ToolRegistry toolRegistry) {
        this.activeChannelManager = activeChannelManager;
        this.orderPoolService = orderPoolService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("channel_status", this::execute);
        log.info("[ChannelStatusTool] 已注册");
    }

    @Override
    public String getName() {
        return "channel_status";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("channel_status");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("channel_status");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    boolean verbose = args.getBool("verbose", false);

                    List<String> activeChs = activeChannelManager.getActiveChannels();
                    List<String> silentChs = activeChannelManager.getSilentChannels();
                    int maxActive = activeChannelManager.getMaxActiveChannels();

                    JSONObject result = new JSONObject();
                    result.set("maxActiveChannels", maxActive);
                    result.set("activeCount", activeChs.size());
                    result.set("silentCount", silentChs.size());
                    result.set("totalChannels", activeChs.size() + silentChs.size());
                    result.set("activeUtilization", maxActive > 0
                            ? Math.round((double) activeChs.size() / maxActive * 100) : 0);
                    result.set("checkedAt", LocalDateTime.now().format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")));

                    result.set("activeChannels", activeChs);
                    result.set("silentChannels", silentChs);

                    // verbose: 每个通道的订单数
                    if (verbose) {
                        Map<String, Integer> aisleCounts = new LinkedHashMap<>();
                        for (Map.Entry<String, Integer> e : orderPoolService.getAisleOrderCounts()) {
                            aisleCounts.put(e.getKey(), e.getValue());
                        }
                        JSONArray activeDetail = new JSONArray();
                        for (String aisle : activeChs) {
                            JSONObject ad = new JSONObject();
                            ad.set("aisleCode", aisle);
                            ad.set("orderCount", aisleCounts.getOrDefault(aisle, 0));
                            activeDetail.add(ad);
                        }
                        result.set("activeDetail", activeDetail);

                        JSONArray silentDetail = new JSONArray();
                        for (String aisle : silentChs) {
                            JSONObject sd = new JSONObject();
                            sd.set("aisleCode", aisle);
                            sd.set("orderCount", aisleCounts.getOrDefault(aisle, 0));
                            silentDetail.add(sd);
                        }
                        result.set("silentDetail", silentDetail);
                    }

                    // 分析
                    JSONArray analysis = new JSONArray();
                    if (activeChs.isEmpty() && silentChs.isEmpty()) {
                        analysis.add("无活跃通道——可能蓄单池为空，无订单调度");
                    } else if (activeChs.isEmpty()) {
                        analysis.add("无活跃通道但静默通道不为空——调度可能未启动，检查场景配置");
                    }
                    if (maxActive > activeChs.size() && !silentChs.isEmpty()) {
                        analysis.add("活跃通道数(" + activeChs.size() + ")未达上限(" + maxActive
                                + ")，可将更多静默通道转为活跃以加速处理");
                    }
                    if (!silentChs.isEmpty() && activeChs.size() == maxActive) {
                        analysis.add("活跃通道已满(" + maxActive + ")，" + silentChs.size()
                                + " 个静默通道等待下轮调度");
                    }
                    result.set("analysis", analysis);

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[channel_status] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
