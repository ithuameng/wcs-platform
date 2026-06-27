package com.warehouse.simulator.service.intelligent;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.queue.AgvTaskQueue;
import com.warehouse.simulator.service.orchestration.OrderPoolOrchestrator;
import com.warehouse.simulator.service.pool.ActiveChannelManager;
import com.warehouse.simulator.service.pool.OrderPoolService;
import com.warehouse.simulator.service.position.PositionService;
import com.warehouse.simulator.service.task.TaskPlanStore;
import com.warehouse.simulator.service.intelligent.tools.ToolHelper;
import com.warehouse.simulator.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * 定时健康巡检调度器（v4.3）
 * <p>
 * 每分钟自动执行一次系统健康检查（与 system_health 工具相同逻辑），
 * 存储最近 500 条巡检结果，支持查询历史趋势。
 * 当检测到 RED 状态时，通过日志输出告警。
 */
@Component
@EnableScheduling
public class HealthCheckScheduler {
    private static final Logger log = LoggerFactory.getLogger(HealthCheckScheduler.class);

    private final AgvTaskQueue agvTaskQueue;
    private final ActiveChannelManager activeChannelManager;
    private final OrderPoolOrchestrator orderPoolOrchestrator;
    private final OrderPoolService orderPoolService;
    private final PositionService positionService;
    private final TaskPlanStore taskPlanStore;

    /** 巡检历史（最近500条） */
    private final Deque<JSONObject> history = new ConcurrentLinkedDeque<>();
    private static final int MAX_HISTORY = 500;

    /** 上次 RED 告警时间，避免重复告警 */
    private String lastRedAlertTime = "";
    private int consecutiveReds = 0;

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private volatile boolean enabled = true;

    public HealthCheckScheduler(AgvTaskQueue agvTaskQueue, ActiveChannelManager activeChannelManager,
                                OrderPoolOrchestrator orderPoolOrchestrator, OrderPoolService orderPoolService,
                                PositionService positionService, TaskPlanStore taskPlanStore) {
        this.agvTaskQueue = agvTaskQueue;
        this.activeChannelManager = activeChannelManager;
        this.orderPoolOrchestrator = orderPoolOrchestrator;
        this.orderPoolService = orderPoolService;
        this.positionService = positionService;
        this.taskPlanStore = taskPlanStore;
    }

    @PostConstruct
    public void init() {
        log.info("[HealthCheckScheduler] 定时巡检已启动（每分钟一次）");
    }

    /** 每分钟执行一次 */
    @Scheduled(fixedRate = 60_000)
    public void checkHealth() {
        if (!enabled) return;

        try {
            JSONObject report = doHealthCheck();
            String now = LocalDateTime.now().format(TS_FMT);
            report.set("checkTime", now);

            String level = report.getStr("level", "GREEN");

            // 存储
            JSONObject record = new JSONObject();
            record.set("time", now);
            record.set("level", level);
            if (report.containsKey("warnings")) record.set("warningsSize", report.getJSONArray("warnings").size());
            if (report.containsKey("criticals")) record.set("criticalsSize", report.getJSONArray("criticals").size());
            history.addLast(record);
            while (history.size() > MAX_HISTORY) {
                history.pollFirst();
            }

            // 健康统计
            int totalTasks = report.getJSONObject("summary") != null ?
                    report.getJSONObject("summary").getInt("totalTasks", 0) : 0;
            int failed = report.getJSONObject("summary") != null ?
                    report.getJSONObject("summary").getInt("failed", 0) : 0;

            log.info("[HealthCheck] {} | 级别={} | 任务{}/失败{} | 历史存储{}条",
                    now, level, totalTasks, failed, history.size());

            // RED 告警
            if ("RED".equals(level)) {
                consecutiveReds++;
                // 连续 3 次 RED 或每 5 分钟告警一次
                if (consecutiveReds >= 3 || !now.substring(0, 16).equals(lastRedAlertTime.substring(0, 16))) {
                    lastRedAlertTime = now;
                    JSONArray criticals = report.getJSONArray("criticals");
                    log.warn("========================================");
                    log.warn("🚨 [HealthCheck] 系统 RED 告警！连续{}次", consecutiveReds);
                    if (criticals != null) {
                        for (int i = 0; i < criticals.size(); i++) {
                            log.warn("  ⚠  {}", criticals.getStr(i));
                        }
                    }
                    log.warn("========================================");
                }
            } else {
                consecutiveReds = 0;
            }

        } catch (Exception e) {
            log.error("[HealthCheckScheduler] 巡检异常", e);
        }
    }

    /** 执行与 system_health 工具相同的体检逻辑 */
    private JSONObject doHealthCheck() {
        JSONObject report = new JSONObject();
        List<String> warnings = new ArrayList<>();
        List<String> criticals = new ArrayList<>();
        JSONObject summary = new JSONObject();

        // 1. AGV 舰队
        List<AgvTaskQueue.AgvStatus> fleet = agvTaskQueue.getFleetStatus();
        long totalAgv = fleet.size();
        long busyAgv = fleet.stream().filter(a -> a.busy).count();
        double utilization = totalAgv > 0 ? (double) busyAgv / totalAgv * 100 : 0;

        summary.set("totalAgv", totalAgv);
        summary.set("busyAgv", busyAgv);
        summary.set("utilizationPercent", Math.round(utilization * 10) / 10.0);

        if (utilization > 95) criticals.add("AGV利用率 " + String.format("%.0f%%", utilization) + " 接近满载");
        else if (utilization > 80) warnings.add("AGV利用率 " + String.format("%.0f%%", utilization) + " 偏高");

        // 2. 任务统计
        Collection<TaskPlan> plans = taskPlanStore.getAllPlans();
        int doneCount = 0, failedCount = 0, activeCount = 0;
        for (TaskPlan p : plans) {
            String status = ToolHelper.inferPlanStatus(p);
            switch (status) {
                case "DONE": doneCount++; break;
                case "FAILED": failedCount++; break;
                case "EXECUTING": activeCount++; break;
            }
        }

        summary.set("totalTasks", plans.size());
        summary.set("activeTasks", activeCount);
        summary.set("failedTasks", failedCount);
        summary.set("doneTasks", doneCount);

        if (failedCount >= 5) criticals.add("失败任务 " + failedCount + " 个");
        else if (failedCount > 0) warnings.add("有 " + failedCount + " 个失败任务");

        // 3. 库位
        Map<String, Position> allPos = positionService.getAllPositions();
        int storageFree = 0, storageTotal = 0;
        for (Position pos : allPos.values()) {
            if ("STORAGE".equals(pos.getZoneType() != null ? pos.getZoneType().name() : "")) {
                storageTotal++;
                if ("FREE".equals(pos.getState() != null ? pos.getState().name() : "")) storageFree++;
            }
        }
        double storageFreePct = storageTotal > 0 ? (double) storageFree / storageTotal * 100 : 0;
        summary.set("storageFreePercent", Math.round(storageFreePct * 10) / 10.0);

        if (storageFreePct < 5) criticals.add("存储区空闲 " + String.format("%.0f%%", storageFreePct));
        else if (storageFreePct < 20) warnings.add("存储区空闲 " + String.format("%.0f%%", storageFreePct));

        // 4. 蓄单池
        int poolSize = orderPoolService.getCurrentSize();
        summary.set("poolSize", poolSize);
        if (poolSize > 100) criticals.add("蓄单池积压 " + poolSize);
        else if (poolSize > 50) warnings.add("蓄单池 " + poolSize);

        // 综合评级
        String level = !criticals.isEmpty() ? "RED" : (!warnings.isEmpty() ? "YELLOW" : "GREEN");
        report.set("level", level);
        report.set("warnings", warnings);
        report.set("criticals", criticals);
        report.set("summary", summary);

        return report;
    }

    /** 获取巡检历史 */
    public JSONArray getHistory(int limit) {
        JSONArray arr = new JSONArray();
        int count = 0;
        for (JSONObject record : history) {
            if (count++ >= limit) break;
            arr.add(record);
        }
        return arr;
    }

    /** 获取最新N条异常的巡检记录 */
    public JSONArray getAlerts(int limit) {
        JSONArray arr = new JSONArray();
        int count = 0;
        for (JSONObject record : history) {
            String level = record.getStr("level", "GREEN");
            if ("RED".equals(level) || "YELLOW".equals(level)) {
                if (count++ >= limit) break;
                arr.add(record);
            }
        }
        return arr;
    }

    /** 获取当前状态摘要 */
    public JSONObject getCurrentStatus() {
        if (history.isEmpty()) return new JSONObject().set("level", "UNKNOWN");
        JSONObject latest = history.peekLast();
        JSONObject status = new JSONObject();
        status.set("level", latest.getStr("level", "GREEN"));
        status.set("lastCheckTime", latest.getStr("time", ""));
        status.set("totalChecks", history.size());
        status.set("enabled", enabled);
        return status;
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
}
