package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.StepStatus;
import com.warehouse.simulator.model.TaskPlan;
import com.warehouse.simulator.model.TaskStep;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.intelligent.tools.ToolHelper;
import com.warehouse.simulator.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * throughput_stats 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class ThroughputStatsTool implements AiTool {
    private final TaskPlanStore taskPlanStore;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(ThroughputStatsTool.class);

    public ThroughputStatsTool(TaskPlanStore taskPlanStore, ToolRegistry toolRegistry) {
        this.taskPlanStore = taskPlanStore;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("throughput_stats", this::execute);
        log.info("[ThroughputStatsTool] 已注册");
    }

    @Override
    public String getName() {
        return "throughput_stats";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("throughput_stats");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("throughput_stats");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    int windowMinutes = args.getInt("windowMinutes", 0);
                    LocalDateTime windowStart = windowMinutes > 0
                            ? LocalDateTime.now().minusMinutes(windowMinutes)
                            : null;

                    // 按任务类型统计
                    Map<String, int[]> typeCounts = new LinkedHashMap<>(); // type -> [total, done, failed, active, pending]
                    int grandTotal = 0, grandDone = 0, grandFailed = 0, grandActive = 0, grandPending = 0;
                    int totalSteps = 0, doneSteps = 0, failedSteps = 0;

                    for (TaskPlan plan : taskPlanStore.getAllPlans()) {
                        // 时间窗口过滤
                        if (windowStart != null && plan.getCreateTime() != null
                                && plan.getCreateTime().isBefore(windowStart)) {
                            continue;
                        }

                        String t = plan.getTaskType() != null ? plan.getTaskType() : "未知";
                        typeCounts.computeIfAbsent(t, k -> new int[5]);

                        String status = ToolHelper.inferPlanStatus(plan);
                        typeCounts.get(t)[0]++; // total
                        grandTotal++;
                        switch (status) {
                            case "DONE":
                                typeCounts.get(t)[1]++;
                                grandDone++;
                                break;
                            case "FAILED":
                                typeCounts.get(t)[2]++;
                                grandFailed++;
                                break;
                            case "EXECUTING":
                                typeCounts.get(t)[3]++;
                                grandActive++;
                                break;
                            default:
                                typeCounts.get(t)[4]++;
                                grandPending++;
                                break;
                        }

                        List<TaskStep> steps = plan.getAllSteps();
                        if (steps != null) {
                            totalSteps += steps.size();
                            for (TaskStep step : steps) {
                                if (step.getStatus() == StepStatus.DONE) doneSteps++;
                                else if (step.getStatus() == StepStatus.FAILED) failedSteps++;
                            }
                        }
                    }

                    JSONObject result = new JSONObject();
                    result.set("windowMinutes", windowMinutes);
                    result.set("checkedAt", LocalDateTime.now().format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")));

                    // 总览
                    JSONObject overview = new JSONObject();
                    overview.set("totalTasks", grandTotal);
                    overview.set("done", grandDone);
                    overview.set("failed", grandFailed);
                    overview.set("active", grandActive);
                    overview.set("pending", grandPending);
                    overview.set("successRate", grandTotal > 0
                            ? Math.round((double) grandDone / grandTotal * 1000) / 10.0 : 0);
                    overview.set("totalSteps", totalSteps);
                    overview.set("doneSteps", doneSteps);
                    overview.set("failedSteps", failedSteps);
                    overview.set("avgStepsPerTask", grandTotal > 0
                            ? Math.round((double) totalSteps / grandTotal * 10) / 10.0 : 0);
                    result.set("overview", overview);

                    // 按类型明细
                    JSONObject byType = new JSONObject();
                    for (Map.Entry<String, int[]> e : typeCounts.entrySet()) {
                        int[] counts = e.getValue();
                        JSONObject tb = new JSONObject();
                        tb.set("total", counts[0]);
                        tb.set("done", counts[1]);
                        tb.set("failed", counts[2]);
                        tb.set("active", counts[3]);
                        tb.set("pending", counts[4]);
                        tb.set("successRate", counts[0] > 0
                                ? Math.round((double) counts[1] / counts[0] * 1000) / 10.0 : 0);
                        byType.set(e.getKey(), tb);
                    }
                    result.set("byTaskType", byType);

                    // 简要分析
                    JSONArray analysis = new JSONArray();
                    if (grandTotal == 0) {
                        analysis.add("当前无任务数据");
                    } else {
                        if (grandFailed > 0) {
                            analysis.add("存在 " + grandFailed + " 个失败任务，建议调用 diagnose_failures 排查根因");
                        }
                        if (grandPending > 10) {
                            analysis.add("待处理任务 " + grandPending + " 个，可能存在调度瓶颈");
                        }
                        if (grandActive == 0 && grandPending > 0) {
                            analysis.add("有排队但无进行中任务，调度可能已停止，检查场景配置");
                        }
                        // 类型均衡性
                        if (typeCounts.size() > 1) {
                            int maxDone = typeCounts.values().stream().mapToInt(a -> a[1]).max().orElse(0);
                            int minDone = typeCounts.values().stream().mapToInt(a -> a[1]).filter(v -> v > 0).min().orElse(0);
                            if (maxDone > minDone * 3) {
                                analysis.add("各任务类型吞吐量不均衡，某些类型可能未启用或通道阻塞");
                            }
                        }
                    }
                    result.set("analysis", analysis);

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[throughput_stats] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
