package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.PooledOrder;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.pool.AccumulationTimer;
import com.warehouse.simulator.service.pool.OrderPoolService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * accumulation_timer 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class AccumulationTimerTool implements AiTool {
    private final AccumulationTimer accumulationTimer;
    private final OrderPoolService orderPoolService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(AccumulationTimerTool.class);

    public AccumulationTimerTool(AccumulationTimer accumulationTimer, OrderPoolService orderPoolService, ToolRegistry toolRegistry) {
        this.accumulationTimer = accumulationTimer;
        this.orderPoolService = orderPoolService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("accumulation_timer", this::execute);
        log.info("[AccumulationTimerTool] 已注册");
    }

    @Override
    public String getName() {
        return "accumulation_timer";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("accumulation_timer");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("accumulation_timer");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    JSONObject result = new JSONObject();

                    result.set("enabled", accumulationTimer.isEnabled());
                    result.set("accumulationSeconds", accumulationTimer.getAccumulationSeconds());

                    if (accumulationTimer.isEnabled()) {
                        boolean counting = accumulationTimer.isCounting();
                        result.set("counting", counting);
                        if (counting) {
                            int remaining = accumulationTimer.getRemainingSeconds();
                            result.set("remainingSeconds", remaining);
                            // 预测编排时间
                            LocalDateTime estimate = LocalDateTime.now().plusSeconds(remaining);
                            result.set("estimatedOrchestrateTime", estimate.format(DateTimeFormatter.ofPattern("HH:mm:ss")));
                            result.set("progressPercent", accumulationTimer.getAccumulationSeconds() > 0
                                    ? Math.round((accumulationTimer.getAccumulationSeconds() - remaining)
                                            * 100.0 / accumulationTimer.getAccumulationSeconds()) : 0);

                            if (remaining <= 10) {
                                result.set("urgent", true);
                                result.set("hint", "倒计时即将归零，编排即将触发");
                            }
                        } else {
                            result.set("remainingSeconds", 0);
                            result.set("hint", "倒计时未启动，等待新订单入池触发重置");
                        }
                    } else {
                        result.set("counting", false);
                        result.set("remainingSeconds", 0);
                    }

                    // 池内订单按巷道分布
                    try {
                        List<com.warehouse.simulator.model.PooledOrder> poolingOrders = orderPoolService.getOrdersByStatus(
                                com.warehouse.simulator.model.PooledOrder.OrderStatus.POOLING);
                        if (poolingOrders != null && !poolingOrders.isEmpty()) {
                            Map<String, Integer> aisleCounts = new LinkedHashMap<>();
                            int totalPooled = 0;
                            for (com.warehouse.simulator.model.PooledOrder o : poolingOrders) {
                                String aisle = o.getStorageAisleCode() != null ? o.getStorageAisleCode() : "unknown";
                                aisleCounts.merge(aisle, 1, Integer::sum);
                                totalPooled++;
                            }

                            result.set("totalPooled", totalPooled);

                            JSONArray aisleDist = new JSONArray();
                            aisleCounts.entrySet().stream()
                                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                                    .forEach(e -> {
                                        JSONObject item = new JSONObject();
                                        item.set("aisleCode", e.getKey());
                                        item.set("count", e.getValue());
                                        aisleDist.add(item);
                                    });
                            result.set("aisleDistribution", aisleDist);
                        } else {
                            result.set("totalPooled", 0);
                        }
                    } catch (Exception e) {
                        result.set("totalPooled", -1);
                        result.set("poolError", "获取池内订单失败: " + e.getMessage());
                    }

                    // 分析
                    JSONArray analysis = new JSONArray();
                    if (accumulationTimer.isEnabled() && accumulationTimer.isCounting()) {
                        int remaining = accumulationTimer.getRemainingSeconds();
                        if (remaining > accumulationTimer.getAccumulationSeconds() * 0.8) {
                            analysis.add("倒计时刚启动，距编排还有较长时间(" + remaining + "秒)");
                        } else if (remaining < 30) {
                            analysis.add("编排窗口即将到来，剩余" + remaining + "秒");
                        }
                    }
                    if (!accumulationTimer.isEnabled()) {
                        analysis.add("蓄单倒计时已禁用，订单可能实时编排（取决于场景配置）");
                    }
                    result.set("analysis", analysis);

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[accumulation_timer] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
