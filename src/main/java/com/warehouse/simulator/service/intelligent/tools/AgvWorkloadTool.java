package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.TaskPlan;
import com.warehouse.simulator.model.TaskStep;
import com.warehouse.simulator.queue.AgvTaskQueue;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * agv_workload 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class AgvWorkloadTool implements AiTool {
    private final AgvTaskQueue agvTaskQueue;
    private final TaskPlanStore taskPlanStore;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(AgvWorkloadTool.class);

    public AgvWorkloadTool(AgvTaskQueue agvTaskQueue, TaskPlanStore taskPlanStore, ToolRegistry toolRegistry) {
        this.agvTaskQueue = agvTaskQueue;
        this.taskPlanStore = taskPlanStore;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("agv_workload", this::execute);
        log.info("[AgvWorkloadTool] 已注册");
    }

    @Override
    public String getName() {
        return "agv_workload";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("agv_workload");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("agv_workload");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    boolean verbose = args.getBool("verbose", true);

                    List<AgvTaskQueue.AgvStatus> fleet = agvTaskQueue.getFleetStatus();
                    Collection<TaskPlan> plans = taskPlanStore.getAllPlans();

                    // 统计每台AGV当前承担的任务数
                    Map<String, Integer> agvTaskCount = new HashMap<>();
                    Map<String, List<String>> agvTaskNos = new HashMap<>();
                    for (TaskPlan p : plans) {
                        TaskStep cs = p.getCurrentStep();
                        if (cs != null && cs.getAssignedAgvId() != null && !cs.getAssignedAgvId().isEmpty()) {
                            String agvId = cs.getAssignedAgvId();
                            agvTaskCount.merge(agvId, 1, Integer::sum);
                            agvTaskNos.computeIfAbsent(agvId, k -> new ArrayList<>()).add(p.getTaskNo());
                        }
                    }

                    JSONObject result = new JSONObject();
                    result.set("totalAgv", fleet.size());

                    int busyCount = 0, idleCount = 0;
                    int latentCount = 0, carryCount = 0;
                    int latentBusy = 0, carryBusy = 0;
                    int totalQueueSize = 0;

                    JSONArray agvs = new JSONArray();
                    for (AgvTaskQueue.AgvStatus agv : fleet) {
                        JSONObject a = new JSONObject();
                        a.set("agvId", agv.agvId);
                        a.set("type", agv.type.name());
                        a.set("typeLabel", agv.getTypeLabel());
                        a.set("busy", agv.busy);
                        a.set("queueSize", agv.sharedQueueSize);
                        a.set("currentTasks", agvTaskCount.getOrDefault(agv.agvId, 0));

                        if (verbose && agvTaskNos.containsKey(agv.agvId)) {
                            a.set("taskNos", agvTaskNos.get(agv.agvId));
                        }

                        agvs.add(a);

                        if (agv.busy) busyCount++; else idleCount++;
                        totalQueueSize += agv.sharedQueueSize;

                        if (agv.type == com.warehouse.simulator.model.StepType.LATENT) {
                            latentCount++;
                            if (agv.busy) latentBusy++;
                        } else {
                            carryCount++;
                            if (agv.busy) carryBusy++;
                        }
                    }
                    result.set("agvs", agvs);
                    result.set("busyCount", busyCount);
                    result.set("idleCount", idleCount);
                    result.set("totalQueueSize", totalQueueSize);

                    // 按类型分组统计
                    JSONObject typeStats = new JSONObject();
                    JSONObject latentStats = new JSONObject();
                    latentStats.set("total", latentCount);
                    latentStats.set("busy", latentBusy);
                    latentStats.set("idle", latentCount - latentBusy);
                    latentStats.set("utilization", latentCount > 0 ? Math.round(latentBusy * 100.0 / latentCount) : 0);
                    typeStats.set("LATENT", latentStats);

                    JSONObject carryStats2 = new JSONObject();
                    carryStats2.set("total", carryCount);
                    carryStats2.set("busy", carryBusy);
                    carryStats2.set("idle", carryCount - carryBusy);
                    carryStats2.set("utilization", carryCount > 0 ? Math.round(carryBusy * 100.0 / carryCount) : 0);
                    typeStats.set("CARRY", carryStats2);
                    result.set("byType", typeStats);

                    // 整体利用率
                    double overallUtil = fleet.isEmpty() ? 0 : Math.round(busyCount * 100.0 / fleet.size());
                    result.set("overallUtilization", overallUtil);

                    // 分析建议
                    JSONArray alerts = new JSONArray();
                    if (overallUtil > 95) {
                        alerts.add("全局利用率过高(" + overallUtil + "%)，可能需要增加AGV数量或降低任务下发速率");
                    }
                    if (overallUtil < 30 && fleet.size() > 0) {
                        alerts.add("全局利用率偏低(" + overallUtil + "%)，可能存在AGV闲置，可增加任务量");
                    }
                    if (latentCount > 0 && carryCount > 0) {
                        double diff = Math.abs(latentBusy * 100.0 / latentCount - carryBusy * 100.0 / carryCount);
                        if (diff > 30) {
                            alerts.add("潜伏/搬运AGV负载不均衡(差距" + Math.round(diff)
                                    + "%)，检查策略链是否偏向单一AGV类型");
                        }
                    }
                    if (totalQueueSize > fleet.size() * 5) {
                        alerts.add("队列总积压(" + totalQueueSize + ")偏大，AGV处理能力可能不足");
                    }
                    if (idleCount == 0 && !fleet.isEmpty()) {
                        alerts.add("所有AGV均在忙碌，无空闲资源应对突发任务");
                    }

                    // 找出过载和最闲置的AGV
                    if (verbose && !fleet.isEmpty()) {
                        AgvTaskQueue.AgvStatus maxBusy = fleet.stream()
                                .max(Comparator.comparingInt(a -> a.sharedQueueSize)).orElse(null);
                        AgvTaskQueue.AgvStatus maxIdle = fleet.stream()
                                .filter(a -> !a.busy)
                                .findFirst().orElse(null);
                        if (maxBusy != null && maxBusy.sharedQueueSize > 3) {
                            alerts.add("最繁忙AGV: " + maxBusy.agvId + " (队列" + maxBusy.sharedQueueSize + ")");
                        }
                        if (maxIdle != null && busyCount > 0) {
                            alerts.add("有空闲AGV: " + maxIdle.agvId + "，但其他AGV在忙，调度分配可能不均衡");
                        }
                    }
                    result.set("alerts", alerts);

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[agv_workload] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
