package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.*;
import com.warehouse.simulator.queue.AgvTaskQueue;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.intelligent.tools.ToolHelper;
import com.warehouse.simulator.service.orchestration.OrderPoolOrchestrator;
import com.warehouse.simulator.service.pool.ActiveChannelManager;
import com.warehouse.simulator.service.pool.OrderPoolService;
import com.warehouse.simulator.service.position.PositionService;
import com.warehouse.simulator.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * system_health 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class SystemHealthTool implements AiTool {
    private final ActiveChannelManager activeChannelManager;
    private final AgvTaskQueue agvTaskQueue;
    private final OrderPoolOrchestrator orderPoolOrchestrator;
    private final OrderPoolService orderPoolService;
    private final PositionService positionService;
    private final TaskPlanStore taskPlanStore;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(SystemHealthTool.class);

    public SystemHealthTool(ActiveChannelManager activeChannelManager, AgvTaskQueue agvTaskQueue, OrderPoolOrchestrator orderPoolOrchestrator, OrderPoolService orderPoolService, PositionService positionService, TaskPlanStore taskPlanStore, ToolRegistry toolRegistry) {
        this.activeChannelManager = activeChannelManager;
        this.agvTaskQueue = agvTaskQueue;
        this.orderPoolOrchestrator = orderPoolOrchestrator;
        this.orderPoolService = orderPoolService;
        this.positionService = positionService;
        this.taskPlanStore = taskPlanStore;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("system_health", this::execute);
        log.info("[SystemHealthTool] 已注册");
    }

    @Override
    public String getName() {
        return "system_health";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("system_health");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("system_health");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    boolean verbose = args.getBool("verbose", false);
                    JSONObject report = new JSONObject();
                    List<String> warnings = new ArrayList<>();
                    List<String> criticals = new ArrayList<>();
                    JSONObject details = new JSONObject();

                    long now = System.currentTimeMillis();

                    // --- 1. AGV 舰队状态 ---
                    List<AgvTaskQueue.AgvStatus> fleet = agvTaskQueue.getFleetStatus();
                    long totalAgv = fleet.size();
                    long busyAgv = fleet.stream().filter(a -> a.busy).count();
                    long idleAgv = totalAgv - busyAgv;
                    double agvUtilization = totalAgv > 0 ? (double) busyAgv / totalAgv * 100 : 0;

                    JSONObject agvInfo = new JSONObject();
                    agvInfo.set("total", totalAgv);
                    agvInfo.set("busy", busyAgv);
                    agvInfo.set("idle", idleAgv);
                    agvInfo.set("utilizationPercent", Math.round(agvUtilization * 10) / 10.0);

                    // 按类型细分
                    long latentTotal = fleet.stream().filter(a -> a.type == StepType.LATENT).count();
                    long latentBusy = fleet.stream().filter(a -> a.type == StepType.LATENT && a.busy).count();
                    long carryTotal = fleet.stream().filter(a -> a.type == StepType.CARRY).count();
                    long carryBusy = fleet.stream().filter(a -> a.type == StepType.CARRY && a.busy).count();
                    agvInfo.set("latentTotal", latentTotal);
                    agvInfo.set("latentBusy", latentBusy);
                    agvInfo.set("carryTotal", carryTotal);
                    agvInfo.set("carryBusy", carryBusy);

                    // 队列积压
                    int latentQueue = agvTaskQueue.getQueueSize(StepType.LATENT);
                    int carryQueue = agvTaskQueue.getQueueSize(StepType.CARRY);
                    agvInfo.set("latentQueueDepth", latentQueue);
                    agvInfo.set("carryQueueDepth", carryQueue);

                    if (agvUtilization > 95) criticals.add("AGV 利用率 " + String.format("%.0f%%", agvUtilization) + " 接近满载");
                    else if (agvUtilization > 80) warnings.add("AGV 利用率 " + String.format("%.0f%%", agvUtilization) + " 偏高");
                    if (latentTotal > 0 && latentBusy == latentTotal) warnings.add("所有潜伏AGV繁忙");
                    if (carryTotal > 0 && carryBusy == carryTotal) warnings.add("所有搬运AGV繁忙");

                    details.set("agvFleet", agvInfo);

                    // --- 2. 任务统计 ---
                    Collection<TaskPlan> plans = taskPlanStore.getAllPlans();
                    int activeCount = 0, doneCount = 0, failedCount = 0, pendingCount = 0;
                    int failedStepCount = 0;
                    // 按类型统计
                    Map<String, int[]> typeStats = new LinkedHashMap<>(); // type -> [total, done, failed, active, pending]

                    for (TaskPlan plan : plans) {
                        String status = ToolHelper.inferPlanStatus(plan);
                        String t = plan.getTaskType() != null ? plan.getTaskType() : "未知";
                        typeStats.computeIfAbsent(t, k -> new int[5])[0]++; // total
                        switch (status) {
                            case "DONE":    doneCount++;    typeStats.get(t)[1]++; break;
                            case "FAILED":  failedCount++;   typeStats.get(t)[2]++; break;
                            case "EXECUTING": activeCount++; typeStats.get(t)[3]++; break;
                            default:        pendingCount++;  typeStats.get(t)[4]++; break;
                        }
                        // 统计失败步骤
                        List<TaskStep> steps = plan.getAllSteps();
                        if (steps != null) {
                            for (TaskStep step : steps) {
                                if (step.getStatus() == StepStatus.FAILED) failedStepCount++;
                            }
                        }
                    }

                    int totalTasks = plans.size();
                    JSONObject taskInfo = new JSONObject();
                    taskInfo.set("total", totalTasks);
                    taskInfo.set("active", activeCount);
                    taskInfo.set("pending", pendingCount);
                    taskInfo.set("done", doneCount);
                    taskInfo.set("failed", failedCount);
                    taskInfo.set("failedStepCount", failedStepCount);
                    taskInfo.set("successRate", totalTasks > 0 ? Math.round((double) doneCount / totalTasks * 1000) / 10.0 : 0);

                    JSONObject typeBreakdown = new JSONObject();
                    for (Map.Entry<String, int[]> e : typeStats.entrySet()) {
                        JSONObject tb = new JSONObject();
                        tb.set("total", e.getValue()[0]);
                        tb.set("done", e.getValue()[1]);
                        tb.set("failed", e.getValue()[2]);
                        tb.set("active", e.getValue()[3]);
                        tb.set("pending", e.getValue()[4]);
                        typeBreakdown.set(e.getKey(), tb);
                    }
                    taskInfo.set("byType", typeBreakdown);
                    details.set("tasks", taskInfo);

                    if (failedCount >= 5) criticals.add("失败任务数 " + failedCount + " ≥ 5，需排查根因");
                    else if (failedCount > 0) warnings.add("有 " + failedCount + " 个失败任务（共 " + failedStepCount + " 个失败步骤）");
                    if (activeCount > 20) warnings.add("进行中任务 " + activeCount + " 偏多，可能存在调度瓶颈");

                    // --- 3. 库位饱和度 ---
                    Map<String, Position> allPos = positionService.getAllPositions();
                    int totalLocations = allPos.size();
                    Map<String, Map<String, Integer>> zoneStates = new LinkedHashMap<>();
                    int storageFree = 0, storageTotal = 0, dockFree = 0, dockTotal = 0;

                    for (Position pos : allPos.values()) {
                        String zone = pos.getZoneType() != null ? pos.getZoneType().name() : "UNKNOWN";
                        String state = pos.getState() != null ? pos.getState().name() : "UNKNOWN";
                        zoneStates.computeIfAbsent(zone, k -> new LinkedHashMap<>())
                                .merge(state, 1, Integer::sum);
                        if ("STORAGE".equals(zone)) {
                            storageTotal++;
                            if ("FREE".equals(state)) storageFree++;
                        }
                        if ("DOCK".equals(zone)) {
                            dockTotal++;
                            if ("FREE".equals(state)) dockFree++;
                        }
                    }

                    JSONObject locationInfo = new JSONObject();
                    locationInfo.set("total", totalLocations);
                    double storageFreePct = storageTotal > 0 ? (double) storageFree / storageTotal * 100 : 0;
                    locationInfo.set("storageFree", storageFree);
                    locationInfo.set("storageTotal", storageTotal);
                    locationInfo.set("storageFreePercent", Math.round(storageFreePct * 10) / 10.0);
                    locationInfo.set("dockFree", dockFree);
                    locationInfo.set("dockTotal", dockTotal);

                    JSONObject zoneBreakdown = new JSONObject();
                    for (Map.Entry<String, Map<String, Integer>> ze : zoneStates.entrySet()) {
                        JSONObject sts = new JSONObject();
                        for (Map.Entry<String, Integer> se : ze.getValue().entrySet()) {
                            sts.set(se.getKey(), se.getValue());
                        }
                        zoneBreakdown.set(ze.getKey(), sts);
                    }
                    locationInfo.set("zoneBreakdown", zoneBreakdown);
                    details.set("locations", locationInfo);

                    if (storageFreePct < 5) criticals.add("存储区空闲位仅 " + String.format("%.0f%%", storageFreePct) + "，即将耗尽");
                    else if (storageFreePct < 20) warnings.add("存储区空闲位 " + String.format("%.0f%%", storageFreePct) + " 偏紧");
                    if (dockTotal > 0 && dockFree == 0) warnings.add("所有接驳位已占满");

                    // --- 4. 蓄单池状态 ---
                    int poolSize = orderPoolService.getCurrentSize();
                    int aisleCount = orderPoolService.getAisleCount();
                    long totalPooled = orderPoolService.getTotalPooledCount();
                    boolean poolEnabled = orderPoolOrchestrator.isEnabled();
                    boolean orchestrating = orderPoolOrchestrator.isOrchestrating();
                    int activeChannelCount = activeChannelManager.getActiveCount();
                    int maxActiveChannels = activeChannelManager.getMaxActiveChannels();

                    JSONObject poolInfo = new JSONObject();
                    poolInfo.set("currentSize", poolSize);
                    poolInfo.set("totalPooled", totalPooled);
                    poolInfo.set("aisleCount", aisleCount);
                    poolInfo.set("enabled", poolEnabled);
                    poolInfo.set("orchestrating", orchestrating);
                    poolInfo.set("activeChannels", activeChannelCount);
                    poolInfo.set("maxActiveChannels", maxActiveChannels);
                    details.set("orderPool", poolInfo);

                    if (poolSize > 100) criticals.add("蓄单池积压 " + poolSize + " 单，远超阈值");
                    else if (poolSize > 50) warnings.add("蓄单池 " + poolSize + " 单，偏多");

                    // --- 5. 数据库同步 ---
                    long dbSyncFails = positionService.getDbSyncFailCount();
                    if (dbSyncFails > 0) warnings.add("DB 同步失败累计 " + dbSyncFails + " 次");

                    // --- 6. 最近编排统计 ---
                    OrderPoolOrchestrator.OrchestrateStats orchStats = orderPoolOrchestrator.getLastStats();
                    if (orchStats != null && orchStats.totalCount > 0) {
                        JSONObject os = new JSONObject();
                        os.set("totalCount", orchStats.totalCount);
                        os.set("successCount", orchStats.successCount);
                        os.set("failCount", orchStats.failCount);
                        os.set("durationMs", orchStats.durationMs);
                        details.set("lastOrchestration", os);
                        if (orchStats.failCount > 0 && orchStats.totalCount > 0) {
                            double failRate = (double) orchStats.failCount / orchStats.totalCount * 100;
                            if (failRate > 20) warnings.add("上轮编排失败率 " + String.format("%.0f%%", failRate) + " 偏高");
                        }
                    }

                    // --- 综合评级 ---
                    String healthLevel;
                    if (!criticals.isEmpty()) {
                        healthLevel = "RED";
                    } else if (!warnings.isEmpty()) {
                        healthLevel = "YELLOW";
                    } else {
                        healthLevel = "GREEN";
                    }

                    report.set("level", healthLevel);
                    report.set("summary",
                            healthLevel.equals("GREEN") ? "系统运行正常，各项指标在健康范围内" :
                            healthLevel.equals("YELLOW") ? "系统有些压力，建议关注预警项" :
                            "系统存在严重问题，需立即排查");
                    report.set("warnings", warnings);
                    report.set("criticals", criticals);

                    // 建议
                    JSONArray suggestions = new JSONArray();
                    if (healthLevel.equals("RED")) {
                        suggestions.add("立即查看卡滞任务: stuck_tasks");
                        suggestions.add("排查失败根因: diagnose_failures");
                        suggestions.add("检查AGV是否有离线: query_agv_fleet");
                    } else if (healthLevel.equals("YELLOW")) {
                        suggestions.add("查看吞吐量详情: throughput_stats");
                        suggestions.add("检查是否有卡滞任务: stuck_tasks");
                    }
                    if (agvUtilization > 80) suggestions.add("AGV利用率偏高，考虑扩容或降低任务频率");
                    if (storageFreePct < 20) suggestions.add("存储区接近饱和，加快出库或减少入库");
                    if (poolSize > 50) suggestions.add("蓄单池积压，可增加 maxActiveChannels 或缩短 accumulationSeconds");
                    report.set("suggestions", suggestions);

                    if (verbose) report.set("details", details);

                    return report.toString();
                }
        } catch (Exception e) {
            log.error("[system_health] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
