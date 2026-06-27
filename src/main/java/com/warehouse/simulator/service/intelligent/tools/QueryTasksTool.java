package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.model.TaskPlan;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.intelligent.tools.ToolHelper;
import com.warehouse.simulator.service.task.TaskHistoryService;
import com.warehouse.simulator.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * query_tasks 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class QueryTasksTool implements AiTool {
    private final TaskHistoryService taskHistoryService;
    private final TaskPlanStore taskPlanStore;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(QueryTasksTool.class);

    public QueryTasksTool(TaskHistoryService taskHistoryService, TaskPlanStore taskPlanStore, ToolRegistry toolRegistry) {
        this.taskHistoryService = taskHistoryService;
        this.taskPlanStore = taskPlanStore;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("query_tasks", this::execute);
        log.info("[QueryTasksTool] 已注册");
    }

    @Override
    public String getName() {
        return "query_tasks";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_tasks");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("query_tasks");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String taskNoFilter = args.getStr("taskNo", null);
                    // 指定 taskNo → 精确查找（查内存 + DB，不限状态）
                    if (taskNoFilter != null && !taskNoFilter.isEmpty()) {
                        JSONArray result = new JSONArray();

                        // 1. 先查内存
                        TaskPlan plan = taskPlanStore.getPlan(taskNoFilter);
                        if (plan != null) {
                            result.add(ToolHelper.buildTaskJson(plan, ToolHelper.inferPlanStatus(plan)));
                        }
                        // 2. 内存没找到，查 DB（所有状态）
                        if (result.isEmpty()) {
                            TaskHistoryService.HistorySummary hs = taskHistoryService.findByTaskNo(taskNoFilter);
                            if (hs != null) {
                                JSONObject item = new JSONObject();
                                item.set("taskNo", hs.getTaskNo());
                                item.set("taskType", hs.getTaskType());
                                item.set("status", hs.getStatus());
                                item.set("fromCode", hs.getFromCode());
                                item.set("toCode", hs.getToCode());
                                item.set("totalSteps", hs.getTotalSteps());
                                item.set("durationSeconds", hs.durationSeconds);
                                item.set("doneSteps", hs.doneSteps);
                                item.set("createTime", hs.plan.getCreateTime() != null ?
                                        hs.plan.getCreateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) : null);
                                item.set("updateTime", hs.plan.getUpdateTime() != null ?
                                        hs.plan.getUpdateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) : null);
                                if (!hs.steps.isEmpty()) {
                                    JSONArray arr = new JSONArray();
                                    for (com.warehouse.simulator.entity.TaskStepEntity se : hs.steps) {
                                        JSONObject s = new JSONObject();
                                        s.set("stepNo", se.getStepNo());
                                        s.set("stepType", se.getStepType());
                                        s.set("status", se.getStatus());
                                        s.set("fromPosition", se.getFromPosition());
                                        s.set("toPosition", se.getToPosition());
                                        s.set("assignedAgvId", se.getAssignedAgvId());
                                        s.set("failReason", se.getFailReason());
                                        arr.add(s);
                                    }
                                    item.set("steps", arr);
                                }
                                result.add(item);
                            }
                        }

                        JSONObject wrapper = new JSONObject();
                        wrapper.set("matchedCount", result.size());
                        wrapper.set("items", result);
                        if (result.isEmpty()) {
                            wrapper.set("message", "未找到任务 " + taskNoFilter + "，请检查任务号是否正确。");
                        }
                        return wrapper.toString();
                    }

                    // 不指定 taskNo → 按状态批量查询
                    String statusFilter = args.getStr("status", "ALL");
                    int limit = args.getInt("limit", 20);

                    JSONArray result = new JSONArray();
                    int count = 0;

                    // 1. 查内存中的活跃任务（EXECUTING / CREATED）—— 这些不在DB终态
                    if ("ALL".equals(statusFilter) || "EXECUTING".equals(statusFilter)) {
                        for (TaskPlan plan : taskPlanStore.getAllPlans()) {
                            if (count >= limit) break;
                            String st = ToolHelper.inferPlanStatus(plan);
                            if ("ALL".equals(statusFilter) || st.equals(statusFilter)) {
                                result.add(ToolHelper.buildTaskJson(plan, st));
                                count++;
                            }
                        }
                    }

                    // 2. 查数据库中已完成/失败/取消的任务（DONE / FAILED / CANCELLED）
                    boolean needDb = "ALL".equals(statusFilter)
                            || "DONE".equals(statusFilter)
                            || "FAILED".equals(statusFilter);
                    if (needDb && count < limit) {
                        String dbStatus = "ALL".equals(statusFilter) ? null : statusFilter;
                        List<TaskHistoryService.HistorySummary> histories =
                                taskHistoryService.queryHistory(null, null, null, dbStatus, null, limit - count);
                        for (TaskHistoryService.HistorySummary hs : histories) {
                            JSONObject item = new JSONObject();
                            item.set("taskNo", hs.getTaskNo());
                            item.set("taskType", hs.getTaskType());
                            item.set("status", hs.getStatus());
                            item.set("fromCode", hs.getFromCode());
                            item.set("toCode", hs.getToCode());
                            item.set("totalSteps", hs.getTotalSteps());
                            item.set("durationSeconds", hs.durationSeconds);
                            item.set("doneSteps", hs.doneSteps);
                            item.set("createTime", hs.plan.getCreateTime() != null ?
                                    hs.plan.getCreateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) : null);
                            item.set("updateTime", hs.plan.getUpdateTime() != null ?
                                    hs.plan.getUpdateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) : null);
                            if (!hs.steps.isEmpty()) {
                                JSONArray arr = new JSONArray();
                                for (com.warehouse.simulator.entity.TaskStepEntity se : hs.steps) {
                                    JSONObject s = new JSONObject();
                                    s.set("stepNo", se.getStepNo());
                                    s.set("stepType", se.getStepType());
                                    s.set("status", se.getStatus());
                                    s.set("fromPosition", se.getFromPosition());
                                    s.set("toPosition", se.getToPosition());
                                    s.set("assignedAgvId", se.getAssignedAgvId());
                                    s.set("failReason", se.getFailReason());
                                    arr.add(s);
                                }
                                item.set("steps", arr);
                            }
                            result.add(item);
                        }
                    }

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[query_tasks] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
