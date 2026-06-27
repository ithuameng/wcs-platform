package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.StepStatus;
import com.warehouse.simulator.model.TaskPlan;
import com.warehouse.simulator.model.TaskStep;
import com.warehouse.simulator.queue.AgvTaskQueue;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.intelligent.tools.ToolHelper;
import com.warehouse.simulator.service.position.PositionService;
import com.warehouse.simulator.service.task.StepExecutor;
import com.warehouse.simulator.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * modify_tasks_batch 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class ModifyTasksBatchTool implements AiTool {
    private final AgvTaskQueue agvTaskQueue;
    private final PositionService positionService;
    private final StepExecutor stepExecutor;
    private final TaskPlanStore taskPlanStore;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(ModifyTasksBatchTool.class);

    public ModifyTasksBatchTool(AgvTaskQueue agvTaskQueue, PositionService positionService, StepExecutor stepExecutor, TaskPlanStore taskPlanStore, ToolRegistry toolRegistry) {
        this.agvTaskQueue = agvTaskQueue;
        this.positionService = positionService;
        this.stepExecutor = stepExecutor;
        this.taskPlanStore = taskPlanStore;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("modify_tasks_batch", this::execute);
        log.info("[ModifyTasksBatchTool] 已注册");
    }

    @Override
    public String getName() {
        return "modify_tasks_batch";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("modify_tasks_batch");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("modify_tasks_batch");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    JSONArray taskNos = args.get("taskNos") instanceof JSONArray
                            ? (JSONArray) args.get("taskNos")
                            : null;

                    if (taskNos == null || taskNos.isEmpty()) {
                        return "{\"error\": \"taskNos 数组不能为空\"}";
                    }
                    String action = args.getStr("action", "retry_step").trim();

                    JSONObject resp = new JSONObject();
                    JSONArray successList = new JSONArray();
                    JSONArray failList = new JSONArray();

                    for (int i = 0; i < taskNos.size(); i++) {
                        String taskNo = taskNos.getStr(i);
                        if (taskNo == null || taskNo.trim().isEmpty()) continue;
                        taskNo = taskNo.trim();

                        try {
                            TaskPlan plan = taskPlanStore.getPlan(taskNo);
                            if (plan == null) {
                                JSONObject fail = new JSONObject();
                                fail.set("taskNo", taskNo);
                                fail.set("reason", "任务不存在");
                                failList.add(fail);
                                continue;
                            }

                            switch (action) {
                                case "retry_step": {
                                    TaskStep failedStep = null;
                                    for (TaskStep step : plan.getAllSteps()) {
                                        if (step.getStatus() == StepStatus.FAILED) {
                                            failedStep = step;
                                            break;
                                        }
                                    }
                                    if (failedStep == null) {
                                        TaskStep cs = plan.getCurrentStep();
                                        if (cs != null && cs.getStatus() == StepStatus.PENDING) {
                                            failedStep = cs;
                                        }
                                    }
                                    if (failedStep == null) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("taskNo", taskNo);
                                        fail.set("reason", "没有失败或待重试的步骤");
                                        failList.add(fail);
                                        continue;
                                    }
                                    failedStep.setStatus(StepStatus.PENDING);
                                    failedStep.setFailReason(null);
                                    failedStep.setAgvCommandId(null);
                                    taskPlanStore.onStepResetToPending(failedStep);
                                    agvTaskQueue.submit(failedStep.getStepType(), failedStep);
                                    successList.add(taskNo);
                                    break;
                                }
                                case "force_done": {
                                    positionService.rollbackPositionsByTaskNo(taskNo);
                                    agvTaskQueue.removeByTaskNo(taskNo);
                                    for (TaskStep step : plan.getAllSteps()) {
                                        if (step.getStatus() != StepStatus.DONE) {
                                            step.setStatus(StepStatus.DONE);
                                        }
                                    }
                                    taskPlanStore.onStepDone(plan.getAllSteps().get(plan.getAllSteps().size() - 1));
                                    taskPlanStore.cancelPlan(taskNo);
                                    successList.add(taskNo);
                                    break;
                                }
                                case "force_pickup_done": {
                                    TaskStep executingStep = ToolHelper.findExecutingStep(plan);
                                    if (executingStep == null) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("taskNo", taskNo);
                                        fail.set("reason", "没有正在执行的步骤");
                                        failList.add(fail);
                                        continue;
                                    }
                                    stepExecutor.forcePickupDone(executingStep);
                                    successList.add(taskNo);
                                    break;
                                }
                                case "force_step_done": {
                                    TaskStep executingStep = ToolHelper.findExecutingStep(plan);
                                    if (executingStep == null) {
                                        JSONObject fail = new JSONObject();
                                        fail.set("taskNo", taskNo);
                                        fail.set("reason", "没有正在执行的步骤");
                                        failList.add(fail);
                                        continue;
                                    }
                                    stepExecutor.forceStepDone(executingStep);
                                    successList.add(taskNo);
                                    break;
                                }
                                default: {
                                    return "{\"error\": \"未知 action: " + action + "\"}";
                                }
                            }
                        } catch (Exception e) {
                            JSONObject fail = new JSONObject();
                            fail.set("taskNo", taskNo);
                            fail.set("reason", e.getMessage());
                            failList.add(fail);
                        }
                    }

                    resp.set("success", failList.isEmpty());
                    resp.set("action", action);
                    resp.set("total", taskNos.size());
                    resp.set("successCount", successList.size());
                    resp.set("failCount", failList.size());
                    resp.set("successList", successList);
                    resp.set("failList", failList);
                    return resp.toString();
                }
        } catch (Exception e) {
            log.error("[modify_tasks_batch] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
