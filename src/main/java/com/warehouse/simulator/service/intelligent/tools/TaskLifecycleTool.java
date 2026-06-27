package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.TaskPlan;
import com.warehouse.simulator.model.TaskStep;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.intelligent.tools.ToolHelper;
import com.warehouse.simulator.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * task_lifecycle 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class TaskLifecycleTool implements AiTool {
    private final TaskPlanStore taskPlanStore;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(TaskLifecycleTool.class);

    public TaskLifecycleTool(TaskPlanStore taskPlanStore, ToolRegistry toolRegistry) {
        this.taskPlanStore = taskPlanStore;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("task_lifecycle", this::execute);
        log.info("[TaskLifecycleTool] 已注册");
    }

    @Override
    public String getName() {
        return "task_lifecycle";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("task_lifecycle");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("task_lifecycle");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String taskNo = args.getStr("taskNo");
                    if (taskNo == null || taskNo.trim().isEmpty()) {
                        return "{\"error\": \"请提供 taskNo 参数\"}";
                    }
                    taskNo = taskNo.trim();

                    TaskPlan plan = taskPlanStore.getPlan(taskNo);
                    if (plan == null) {
                        // 内存中没有，可能已完成/失败被移出，尝试查历史
                        return "{\"error\": \"任务 " + taskNo + " 不在内存中（可能已完成或失败并移出内存），"
                                + "请使用 task_history 工具按时间范围查询历史记录\"}";
                    }

                    JSONObject result = new JSONObject();
                    result.set("taskNo", plan.getTaskNo());
                    result.set("taskType", plan.getTaskType());
                    result.set("createTime", plan.getCreateTime() != null ? plan.getCreateTime().toString() : "");
                    result.set("fromCode", plan.getFromCode());
                    result.set("toCode", plan.getToCode());
                    result.set("totalSteps", plan.getTotalSteps());
                    result.set("currentStepIndex", plan.getCurrentStepIndex());
                    result.set("overallStatus", ToolHelper.inferPlanStatus(plan));

                    // 逐步骤详情
                    JSONArray steps = new JSONArray();
                    List<TaskStep> stepList = plan.getAllSteps();
                    if (stepList == null) {
                        return "{\"error\": \"任务 " + taskNo + " 步骤数据为空\"}";
                    }
                    int stepNo = 0;

                    for (TaskStep s : stepList) {
                        stepNo++;
                        JSONObject step = new JSONObject();
                        step.set("stepNo", stepNo);
                        step.set("stepType", s.getStepType().name());
                        step.set("stepTypeLabel", s.getStepType().getDesc());
                        step.set("fromPosition", s.getFromPosition() != null ? s.getFromPosition() : "");
                        step.set("toPosition", s.getToPosition() != null ? s.getToPosition() : "");
                        step.set("status", s.getStatus().name());

                        if (s.getAssignedAgvId() != null && !s.getAssignedAgvId().isEmpty()) {
                            step.set("agvId", s.getAssignedAgvId());
                        }

                        // 入队时间戳（用于计算排队等待时长）
                        if (s.getEnqueuedAt() > 0) {
                            long waitMs = System.currentTimeMillis() - s.getEnqueuedAt();
                            step.set("enqueuedAt", s.getEnqueuedAt());
                            if (s.getStatus() == com.warehouse.simulator.model.StepStatus.PENDING) {
                                step.set("waitingMs", waitMs);
                                step.set("waitingSec", Math.round(waitMs / 1000.0 * 10) / 10.0);
                            }
                        }

                        // 失败原因
                        if (s.getFailReason() != null && !s.getFailReason().isEmpty()) {
                            step.set("failReason", s.getFailReason());
                        }

                        // 托盘码（如有）
                        if (s.getPalletCode() != null && !s.getPalletCode().isEmpty()) {
                            step.set("palletCode", s.getPalletCode());
                        }

                        steps.add(step);
                    }
                    result.set("steps", steps);

                    // 总耗时（基于入队时间戳估算）
                    long earliestEnqueue = Long.MAX_VALUE;
                    for (TaskStep s : plan.getAllSteps()) {
                        if (s.getEnqueuedAt() > 0 && s.getEnqueuedAt() < earliestEnqueue) {
                            earliestEnqueue = s.getEnqueuedAt();
                        }
                    }
                    if (earliestEnqueue < Long.MAX_VALUE) {
                        long estimatedMs = System.currentTimeMillis() - earliestEnqueue;
                        result.set("estimatedTotalDurationMs", estimatedMs);
                        result.set("estimatedTotalDurationSec", Math.round(estimatedMs / 1000.0 * 10) / 10.0);
                    }

                    // 分析：哪步状态异常
                    JSONArray analysis = new JSONArray();
                    long now = System.currentTimeMillis();
                    for (int i = 0; i < steps.size(); i++) {
                        JSONObject s = steps.getJSONObject(i);
                        if ("EXECUTING".equals(s.getStr("status"))) {
                            if (s.containsKey("enqueuedAt")) {
                                long sinceEnqueue = now - s.getLong("enqueuedAt");
                                if (sinceEnqueue > 120000) {
                                    analysis.add("步骤" + s.getInt("stepNo") + " (" + s.getStr("stepTypeLabel")
                                            + ") 已执行超过" + Math.round(sinceEnqueue / 1000.0) + "秒未完成，可能卡滞");
                                }
                            }
                        } else if ("PENDING".equals(s.getStr("status")) && s.containsKey("waitingSec")) {
                            double waitSec = s.getDouble("waitingSec");
                            if (waitSec > 300) {
                                analysis.add("步骤" + s.getInt("stepNo") + " 已排队等待" + Math.round(waitSec)
                                        + "秒未分配AGV，可能调度饥饿或AGV不足");
                            }
                        } else if ("FAILED".equals(s.getStr("status"))) {
                            analysis.add("步骤" + s.getInt("stepNo") + " 失败: "
                                    + s.getStr("failReason", "无原因记录"));
                        }
                    }
                    if (steps.isEmpty()) {
                        analysis.add("任务无步骤信息，可能正在构建中");
                    }
                    result.set("analysis", analysis);

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[task_lifecycle] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
