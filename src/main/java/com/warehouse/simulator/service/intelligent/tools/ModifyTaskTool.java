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
 * modify_task 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class ModifyTaskTool implements AiTool {
    private final AgvTaskQueue agvTaskQueue;
    private final PositionService positionService;
    private final StepExecutor stepExecutor;
    private final TaskPlanStore taskPlanStore;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(ModifyTaskTool.class);

    public ModifyTaskTool(AgvTaskQueue agvTaskQueue, PositionService positionService, StepExecutor stepExecutor, TaskPlanStore taskPlanStore, ToolRegistry toolRegistry) {
        this.agvTaskQueue = agvTaskQueue;
        this.positionService = positionService;
        this.stepExecutor = stepExecutor;
        this.taskPlanStore = taskPlanStore;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("modify_task", this::execute);
        log.info("[ModifyTaskTool] 已注册");
    }

    @Override
    public String getName() {
        return "modify_task";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("modify_task");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("modify_task");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String taskNo = args.getStr("taskNo");
                    if (taskNo == null || taskNo.trim().isEmpty()) {
                        return "{\"error\": \"taskNo 不能为空\"}";
                    }
                    taskNo = taskNo.trim();
                    String action = args.getStr("action", "").trim();

                    TaskPlan plan = taskPlanStore.getPlan(taskNo);
                    if (plan == null) {
                        return "{\"error\": \"任务不存在: " + taskNo + "\"}";
                    }

                    try {
                        switch (action) {
                            case "retry_step": {
                                // 找到第一个 FAILED 步骤
                                TaskStep failedStep = null;
                                for (TaskStep step : plan.getAllSteps()) {
                                    if (step.getStatus() == StepStatus.FAILED) {
                                        failedStep = step;
                                        break;
                                    }
                                }
                                if (failedStep == null) {
                                    // 也尝试 PENDING 步骤（可能是崩溃恢复后被重置）
                                    TaskStep cs = plan.getCurrentStep();
                                    if (cs != null && cs.getStatus() == StepStatus.PENDING) {
                                        failedStep = cs;
                                    }
                                }
                                if (failedStep == null) {
                                    return "{\"error\": \"任务 " + taskNo + " 没有失败或待重试的步骤\"}";
                                }
                                // 重置为 PENDING
                                failedStep.setStatus(StepStatus.PENDING);
                                failedStep.setFailReason(null);
                                failedStep.setAgvCommandId(null);
                                taskPlanStore.onStepResetToPending(failedStep);
                                // 重新提交到 AGV 队列
                                agvTaskQueue.submit(failedStep.getStepType(), failedStep);
                                JSONObject resp = new JSONObject();
                                resp.set("success", true);
                                resp.set("message", "步骤 #" + failedStep.getStepNo() + " 已重置为 PENDING 并重新提交到队列");
                                resp.set("taskNo", taskNo);
                                resp.set("stepNo", failedStep.getStepNo());
                                resp.set("stepType", failedStep.getStepType().getDesc());
                                return resp.toString();
                            }
                            case "force_done": {
                                // 回滚该任务锁定的库位
                                positionService.rollbackPositionsByTaskNo(taskNo);
                                // 清除 AGV 队列中的待执行步骤
                                agvTaskQueue.removeByTaskNo(taskNo);
                                // 标记所有步骤为 DONE
                                for (TaskStep step : plan.getAllSteps()) {
                                    if (step.getStatus() != StepStatus.DONE) {
                                        step.setStatus(StepStatus.DONE);
                                    }
                                }
                                // 持久化 & 通知 WMS
                                taskPlanStore.onStepDone(plan.getAllSteps().get(plan.getAllSteps().size() - 1));
                                // 从内存移除
                                taskPlanStore.cancelPlan(taskNo); // 复用 cancelPlan 的移除逻辑（DB标记会覆盖为CANCELLED）
                                JSONObject resp = new JSONObject();
                                resp.set("success", true);
                                resp.set("message", "任务 " + taskNo + " 已强制完成，资源已释放");
                                resp.set("taskNo", taskNo);
                                return resp.toString();
                            }
                            case "force_pickup_done": {
                                // 找到当前正在执行的步骤（EXECUTING 状态）
                                TaskStep executingStep = ToolHelper.findExecutingStep(plan);
                                if (executingStep == null) {
                                    return "{\"error\": \"任务 " + taskNo + " 没有正在执行的步骤（需要先 retry_step 重试后再模拟取货）\"}";
                                }
                                stepExecutor.forcePickupDone(executingStep);
                                JSONObject resp = new JSONObject();
                                resp.set("success", true);
                                resp.set("message", "步骤 #" + executingStep.getStepNo() + " 取货完成，FROM位 " + executingStep.getFromPosition()
                                        + " → " + (executingStep.getAfterFromState() != null ? executingStep.getAfterFromState().getDesc() : "已释放"));
                                resp.set("taskNo", taskNo);
                                resp.set("stepNo", executingStep.getStepNo());
                                resp.set("stepId", executingStep.getStepId());
                                resp.set("fromPosition", executingStep.getFromPosition());
                                return resp.toString();
                            }
                            case "force_step_done": {
                                // 找到当前正在执行的步骤（EXECUTING 状态）
                                TaskStep executingStep = ToolHelper.findExecutingStep(plan);
                                if (executingStep == null) {
                                    return "{\"error\": \"任务 " + taskNo + " 没有正在执行的步骤（需要先 retry_step 重试后再模拟完成）\"}";
                                }
                                int stepNoBefore = executingStep.getStepNo();
                                stepExecutor.forceStepDone(executingStep);
                                JSONObject resp = new JSONObject();
                                resp.set("success", true);
                                resp.set("message", "步骤 #" + stepNoBefore + " 已模拟完成，FROM位 " + executingStep.getFromPosition()
                                        + " → " + (executingStep.getAfterFromState() != null ? executingStep.getAfterFromState().getDesc() : "N/A")
                                        + ", TO位 " + executingStep.getToPosition()
                                        + " → " + (executingStep.getAfterToState() != null ? executingStep.getAfterToState().getDesc() : "N/A"));
                                resp.set("taskNo", taskNo);
                                resp.set("stepNo", stepNoBefore);
                                resp.set("stepId", executingStep.getStepId());
                                if (plan.hasNextStep()) {
                                    resp.set("hasNextStep", true);
                                    resp.set("hint", "下一步已自动触发，可继续模拟完成下一步");
                                } else {
                                    resp.set("taskCompleted", true);
                                    resp.set("hint", "所有步骤已完成，任务结束");
                                }
                                return resp.toString();
                            }
                            default:
                                return "{\"error\": \"未知 action: " + action + "，可选: retry_step/force_done/force_pickup_done/force_step_done\"}";
                        }
                    } catch (Exception e) {
                        log.error("修改任务失败: {} action={}", taskNo, action, e);
                        return "{\"error\": \"操作异常: " + e.getMessage() + "\"}";
                    }
                }
        } catch (Exception e) {
            log.error("[modify_task] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
