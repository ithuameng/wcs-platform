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

import java.util.*;

/**
 * diagnose_failures 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class DiagnoseFailuresTool implements AiTool {
    private final TaskPlanStore taskPlanStore;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(DiagnoseFailuresTool.class);

    public DiagnoseFailuresTool(TaskPlanStore taskPlanStore, ToolRegistry toolRegistry) {
        this.taskPlanStore = taskPlanStore;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("diagnose_failures", this::execute);
        log.info("[DiagnoseFailuresTool] 已注册");
    }

    @Override
    public String getName() {
        return "diagnose_failures";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("diagnose_failures");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("diagnose_failures");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    int limit = args.getInt("limit", 10);
                    JSONArray result = new JSONArray();
                    int count = 0;

                    for (TaskPlan plan : taskPlanStore.getAllPlans()) {
                        if (count >= limit) break;
                        List<TaskStep> steps = plan.getAllSteps();
                        if (steps == null) continue;
                        for (TaskStep step : steps) {
                            if (step.getStatus() == StepStatus.FAILED) {
                                JSONObject item = new JSONObject();
                                item.set("taskNo", plan.getTaskNo());
                                item.set("taskType", plan.getTaskType());
                                item.set("failedStep", step.getStepNo());
                                item.set("stepType", step.getStepType().name());
                                item.set("fromPosition", step.getFromPosition());
                                item.set("toPosition", step.getToPosition());
                                item.set("failReason", step.getFailReason());
                                item.set("assignedAgvId", step.getAssignedAgvId());
                                result.add(item);
                                count++;
                                break;
                            }
                        }
                    }

                    if (result.isEmpty()) {
                        return "{\"message\": \"当前没有失败的任务\", \"failures\": []}";
                    }

                    JSONObject wrapper = new JSONObject();
                    wrapper.set("failures", result);
                    wrapper.set("total", count);
                    wrapper.set("suggestion", "请根据 failReason 字段分析根因。常见原因: AGV不可达、库位状态不匹配、RCS超时、库位编码错误。");
                    return wrapper.toString();
                }
        } catch (Exception e) {
            log.error("[diagnose_failures] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
