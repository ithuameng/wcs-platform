package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.StepStatus;
import com.warehouse.simulator.model.TaskPlan;
import com.warehouse.simulator.model.TaskStep;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * stuck_tasks 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class StuckTasksTool implements AiTool {
    private final TaskPlanStore taskPlanStore;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(StuckTasksTool.class);

    public StuckTasksTool(TaskPlanStore taskPlanStore, ToolRegistry toolRegistry) {
        this.taskPlanStore = taskPlanStore;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("stuck_tasks", this::execute);
        log.info("[StuckTasksTool] 已注册");
    }

    @Override
    public String getName() {
        return "stuck_tasks";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("stuck_tasks");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("stuck_tasks");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    int timeoutSec = args.getInt("timeoutSeconds", 120);
                    int limit = args.getInt("limit", 20);
                    long now = System.currentTimeMillis();
                    long execTimeoutMs = timeoutSec * 1000L;
                    long pendingTimeoutMs = timeoutSec * 2L * 1000L; // PENDING 给两倍阈值

                    JSONArray stuckList = new JSONArray();
                    Map<String, Integer> aisleStuckCount = new LinkedHashMap<>();

                    for (TaskPlan plan : taskPlanStore.getAllPlans()) {
                        if (stuckList.size() >= limit) break;
                        List<TaskStep> steps = plan.getAllSteps();
                        if (steps == null) continue;

                        for (TaskStep step : steps) {
                            if (stuckList.size() >= limit) break;
                            StepStatus st = step.getStatus();
                            long elapsed = now - step.getEnqueuedAt();

                            boolean isStuck = false;
                            String stuckType = null;

                            if (st == StepStatus.EXECUTING && elapsed > execTimeoutMs) {
                                isStuck = true;
                                stuckType = "EXECUTING_TIMEOUT";
                            } else if (st == StepStatus.PENDING && elapsed > pendingTimeoutMs) {
                                isStuck = true;
                                stuckType = "PENDING_STARVATION";
                            }

                            if (isStuck) {
                                JSONObject item = new JSONObject();
                                item.set("taskNo", plan.getTaskNo());
                                item.set("taskType", plan.getTaskType());
                                item.set("stuckType", stuckType);
                                item.set("stepNo", step.getStepNo());
                                item.set("stepType", step.getStepType().name());
                                item.set("stepStatus", st.name());
                                item.set("fromPosition", step.getFromPosition());
                                item.set("toPosition", step.getToPosition());
                                item.set("assignedAgvId", step.getAssignedAgvId());
                                item.set("elapsedSeconds", elapsed / 1000);
                                item.set("failReason", step.getFailReason());
                                if (step.getStorageAisleCode() != null) {
                                    item.set("aisleCode", step.getStorageAisleCode());
                                    aisleStuckCount.merge(step.getStorageAisleCode(), 1, Integer::sum);
                                }
                                stuckList.add(item);
                            }
                        }
                    }

                    JSONObject result = new JSONObject();
                    result.set("stuckCount", stuckList.size());
                    result.set("timeoutThresholdSec", timeoutSec);
                    result.set("checkTime", LocalDateTime.now().format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")));

                    // 瓶颈巷道
                    if (!aisleStuckCount.isEmpty()) {
                        JSONArray bottleneckAisles = new JSONArray();
                        aisleStuckCount.entrySet().stream()
                                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                                .limit(5)
                                .forEach(e -> {
                                    JSONObject ba = new JSONObject();
                                    ba.set("aisleCode", e.getKey());
                                    ba.set("stuckCount", e.getValue());
                                    bottleneckAisles.add(ba);
                                });
                        result.set("bottleneckAisles", bottleneckAisles);
                    }

                    result.set("tasks", stuckList);

                    // 诊断建议
                    if (stuckList.isEmpty()) {
                        result.set("message", "未检测到卡滞任务，系统运行顺畅");
                    } else {
                        long execStuck = stuckList.stream().filter(item -> {
                            JSONObject jo = (JSONObject) item;
                            return "EXECUTING_TIMEOUT".equals(jo.getStr("stuckType"));
                        }).count();
                        long pendStuck = stuckList.size() - execStuck;

                        StringBuilder msg = new StringBuilder();
                        msg.append("检测到 ").append(stuckList.size()).append(" 个卡滞任务");
                        if (execStuck > 0) msg.append("（").append(execStuck).append(" 个执行超时，可能AGV僵死/RCS超时）");
                        if (pendStuck > 0) msg.append("（").append(pendStuck).append(" 个排队饥饿，可能AGV不足/调度阻塞）");

                        JSONArray fixAdvice = new JSONArray();
                        if (execStuck > 0) {
                            fixAdvice.add("检查对应AGV是否在线: query_agv_fleet");
                            fixAdvice.add("排查RCS服务是否正常响应");
                            fixAdvice.add("检查库位是否被锁(并发冲突)");
                        }
                        if (pendStuck > 0) {
                            fixAdvice.add("增加AGV数量或调整通道调度策略");
                            fixAdvice.add("检查当前场景的 maxActiveChannels 和 accumulationSeconds");
                            fixAdvice.add("查看蓄单池状态: query_order_pool");
                        }
                        result.set("message", msg.toString());
                        result.set("fixAdvice", fixAdvice);
                    }

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[stuck_tasks] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
