package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.PooledOrder;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.orchestration.OrderPoolOrchestrator;
import com.warehouse.simulator.service.pool.AccumulationTimer;
import com.warehouse.simulator.service.pool.OrderPoolService;
import com.warehouse.simulator.service.replenish.AutoReplenishScheduler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * pool_details 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class PoolDetailsTool implements AiTool {
    private final AccumulationTimer accumulationTimer;
    private final AutoReplenishScheduler autoReplenishScheduler;
    private final OrderPoolOrchestrator orderPoolOrchestrator;
    private final OrderPoolService orderPoolService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(PoolDetailsTool.class);

    public PoolDetailsTool(AccumulationTimer accumulationTimer, AutoReplenishScheduler autoReplenishScheduler, OrderPoolOrchestrator orderPoolOrchestrator, OrderPoolService orderPoolService, ToolRegistry toolRegistry) {
        this.accumulationTimer = accumulationTimer;
        this.autoReplenishScheduler = autoReplenishScheduler;
        this.orderPoolOrchestrator = orderPoolOrchestrator;
        this.orderPoolService = orderPoolService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("pool_details", this::execute);
        log.info("[PoolDetailsTool] 已注册");
    }

    @Override
    public String getName() {
        return "pool_details";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("pool_details");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("pool_details");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String filterAisle = args.getStr("aisleCode", null);
                    int limit = args.getInt("limit", 50);

                    List<PooledOrder> allOrders = orderPoolService.getAllOrders();
                    int poolSize = orderPoolService.getCurrentSize();

                    JSONObject result = new JSONObject();
                    result.set("currentSize", poolSize);
                    result.set("totalPooled", orderPoolService.getTotalPooledCount());
                    result.set("enabled", orderPoolOrchestrator.isEnabled());
                    result.set("orchestrating", orderPoolOrchestrator.isOrchestrating());
                    result.set("checkedAt", LocalDateTime.now().format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")));

                    // 倒计时
                    if (accumulationTimer != null) {
                        result.set("accumulationSeconds", accumulationTimer.getAccumulationSeconds());
                        result.set("remainingSeconds", accumulationTimer.getRemainingSeconds());
                        result.set("countdownActive", accumulationTimer.isCounting());
                    }

                    // 状态分布
                    Map<PooledOrder.OrderStatus, Integer> statusCounts = orderPoolService.getStatusCounts();
                    JSONObject statusDist = new JSONObject();
                    for (Map.Entry<PooledOrder.OrderStatus, Integer> e : statusCounts.entrySet()) {
                        statusDist.set(e.getKey().name(), e.getValue());
                    }
                    result.set("statusDistribution", statusDist);

                    // 按巷道分布
                    Map<String, int[]> aisleDist = new LinkedHashMap<>(); // aisle -> [total, inbound, outbound, move, failed]
                    for (PooledOrder order : allOrders) {
                        String aisle = order.getStorageAisleCode() != null ? order.getStorageAisleCode() : "未分配";
                        aisleDist.computeIfAbsent(aisle, k -> new int[5])[0]++;
                        if (order.isInbound()) aisleDist.get(aisle)[1]++;
                        else if (order.isOutbound()) aisleDist.get(aisle)[2]++;
                        else if (order.isMove()) aisleDist.get(aisle)[3]++;
                        else aisleDist.get(aisle)[1]++; // default as inbound
                        if (order.getStatus() == PooledOrder.OrderStatus.FAILED) aisleDist.get(aisle)[4]++;
                    }

                    JSONArray aisleBreakdown = new JSONArray();
                    for (Map.Entry<String, int[]> e : aisleDist.entrySet()) {
                        JSONObject ai = new JSONObject();
                        ai.set("aisleCode", e.getKey());
                        ai.set("total", e.getValue()[0]);
                        ai.set("inbound", e.getValue()[1]);
                        ai.set("outbound", e.getValue()[2]);
                        ai.set("move", e.getValue()[3]);
                        ai.set("failed", e.getValue()[4]);
                        aisleBreakdown.add(ai);
                    }
                    result.set("aisleDistribution", aisleBreakdown);

                    // 订单明细（过滤后）
                    JSONArray orderItems = new JSONArray();
                    int shown = 0;
                    for (PooledOrder order : allOrders) {
                        if (filterAisle != null && !filterAisle.equals(order.getStorageAisleCode())) continue;
                        if (shown >= limit) break;

                        JSONObject oi = new JSONObject();
                        oi.set("taskNo", order.getTaskNo());
                        oi.set("taskType", order.getTaskType());
                        oi.set("fromCode", order.getFromCode());
                        oi.set("toCode", order.getToCode());
                        oi.set("aisleCode", order.getStorageAisleCode());
                        oi.set("status", order.getStatus().name());
                        oi.set("priority", order.getPriority());
                        if (order.getFailReason() != null) oi.set("failReason", order.getFailReason());
                        oi.set("poolingSeconds", order.getCreateTime() != null
                                ? java.time.Duration.between(order.getCreateTime(),
                                        LocalDateTime.now()).getSeconds()
                                : 0);
                        orderItems.add(oi);
                        shown++;
                    }
                    result.set("orders", orderItems);

                    // 补空架状态
                    if (autoReplenishScheduler != null) {
                        JSONObject replenish = new JSONObject();
                        replenish.set("enabled", autoReplenishScheduler.isEnabled());
                        replenish.set("threshold", autoReplenishScheduler.getThreshold());
                        replenish.set("intervalSec", autoReplenishScheduler.getIntervalSec());
                        result.set("replenishStatus", replenish);
                    }

                    // 分析
                    JSONArray analysis = new JSONArray();
                    int maxAisleCount = aisleDist.values().stream().mapToInt(a -> a[0]).max().orElse(0);
                    if (maxAisleCount > 20) {
                        aisleDist.entrySet().stream()
                                .filter(e -> e.getValue()[0] == maxAisleCount)
                                .findFirst().ifPresent(e ->
                                        analysis.add("巷道 " + e.getKey() + " 积压最多(" + maxAisleCount + "单)，可能是瓶颈"));
                    }
                    long poolFailed = allOrders.stream().filter(o -> o.getStatus() == PooledOrder.OrderStatus.FAILED).count();
                    if (poolFailed > 0) {
                        analysis.add("池中有 " + poolFailed + " 个编排失败的订单，需关注失败原因");
                    }
                    if (poolSize > 50) analysis.add("蓄单池深度 " + poolSize + " > 50，建议增加 maxActiveChannels");
                    result.set("analysis", analysis);

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[pool_details] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
