package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.TaskPlan;
import com.warehouse.simulator.model.TaskStep;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.intelligent.tools.ToolHelper;
import com.warehouse.simulator.service.replenish.AutoReplenishScheduler;
import com.warehouse.simulator.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * replenish_status 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class ReplenishStatusTool implements AiTool {
    private final AutoReplenishScheduler autoReplenishScheduler;
    private final TaskPlanStore taskPlanStore;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(ReplenishStatusTool.class);

    public ReplenishStatusTool(AutoReplenishScheduler autoReplenishScheduler, TaskPlanStore taskPlanStore, ToolRegistry toolRegistry) {
        this.autoReplenishScheduler = autoReplenishScheduler;
        this.taskPlanStore = taskPlanStore;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("replenish_status", this::execute);
        log.info("[ReplenishStatusTool] 已注册");
    }

    @Override
    public String getName() {
        return "replenish_status";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("replenish_status");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("replenish_status");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    JSONObject result = new JSONObject();

                    // 配置
                    result.set("enabled", autoReplenishScheduler.isEnabled());
                    result.set("threshold", autoReplenishScheduler.getThreshold());
                    result.set("intervalSec", autoReplenishScheduler.getIntervalSec());

                    // 在飞的补空架任务
                    int inFlight = taskPlanStore.countReplenishInFlight();
                    result.set("inFlight", inFlight);

                    // 所有补空架任务的详细统计
                    Collection<TaskPlan> plans = taskPlanStore.getAllPlans();
                    int replenishTotal = 0, replenishDone = 0, replenishFailed = 0, replenishExecuting = 0;
                    JSONArray recentReplenish = new JSONArray();

                    for (TaskPlan p : plans) {
                        if (!"REPLENISH".equalsIgnoreCase(p.getTaskType())) continue;
                        replenishTotal++;
                        String status = ToolHelper.inferPlanStatus(p);
                        switch (status) {
                            case "DONE": replenishDone++; break;
                            case "FAILED": replenishFailed++; break;
                            case "EXECUTING": replenishExecuting++; break;
                        }

                        JSONObject task = new JSONObject();
                        task.set("taskNo", p.getTaskNo());
                        task.set("status", status);
                        task.set("fromCode", p.getFromCode());
                        task.set("toCode", p.getToCode());
                        task.set("createTime", p.getCreateTime() != null ? p.getCreateTime().toString() : "");
                        task.set("totalSteps", p.getTotalSteps());

                        TaskStep cs = p.getCurrentStep();
                        if (cs != null) {
                            task.set("currentStep", cs.getStepNo());
                            task.set("currentStatus", cs.getStatus().name());
                            task.set("currentAgvId", cs.getAssignedAgvId() != null ? cs.getAssignedAgvId() : "");
                            if (cs.getFailReason() != null && !cs.getFailReason().isEmpty()) {
                                task.set("failReason", cs.getFailReason());
                            }
                        }
                        recentReplenish.add(task);
                    }

                    JSONObject stats = new JSONObject();
                    stats.set("total", replenishTotal);
                    stats.set("done", replenishDone);
                    stats.set("failed", replenishFailed);
                    stats.set("executing", replenishExecuting);
                    stats.set("successRate", replenishTotal > 0
                            ? Math.round(replenishDone * 100.0 / replenishTotal) : 0);
                    result.set("stats", stats);

                    if (!recentReplenish.isEmpty()) {
                        result.set("recentTasks", recentReplenish);
                    }

                    // 分析
                    JSONArray alerts = new JSONArray();
                    if (!autoReplenishScheduler.isEnabled()) {
                        alerts.add("自动补空架当前已关闭，如入库缓存区空架不足需手动干预");
                    }
                    if (inFlight == 0 && autoReplenishScheduler.isEnabled()) {
                        alerts.add("当前无在飞的补空架任务——可能空架数量已满足阈值("
                                + autoReplenishScheduler.getThreshold() + ")，或无可用的空架来源");
                    }
                    if (replenishFailed > 0) {
                        alerts.add("有 " + replenishFailed + " 个补空架任务失败，需排查失败原因");
                    }
                    if (replenishExecuting > 0 && inFlight == 0) {
                        alerts.add("数据不一致：有EXECUTING状态的补空架任务但inFlight=0");
                    }
                    if (stats.getInt("successRate", 100) < 80 && replenishTotal > 3) {
                        alerts.add("补空架成功率偏低(" + stats.getInt("successRate") + "%)，可能空架来源耗尽或接驳位不足");
                    }
                    result.set("alerts", alerts);

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[replenish_status] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
