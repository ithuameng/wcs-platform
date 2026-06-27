package com.warehouse.simulator.service.intelligent.tools;

import javax.annotation.PostConstruct;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.simulator.service.intelligent.AiTool;
import com.warehouse.simulator.service.intelligent.ToolRegistry;
import com.warehouse.simulator.service.task.TaskHistoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * task_history 工具实现类（v3.10 自动迁移）
 * <p>
 * 从 AiService 中提取为独立的 @Component 类，实现 AiTool 接口。
 */
@Component
public class TaskHistoryTool implements AiTool {
    private final TaskHistoryService taskHistoryService;
    private final ToolRegistry toolRegistry;
    private static final Logger log = LoggerFactory.getLogger(TaskHistoryTool.class);

    public TaskHistoryTool(TaskHistoryService taskHistoryService, ToolRegistry toolRegistry) {
        this.taskHistoryService = taskHistoryService;
        this.toolRegistry = toolRegistry;
    }

    @PostConstruct
    public void register() {
        toolRegistry.registerExecutor("task_history", this::execute);
        log.info("[TaskHistoryTool] 已注册");
    }

    @Override
    public String getName() {
        return "task_history";
    }

    @Override
    public String getDescription() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("task_history");
        return def != null ? def.description : "";
    }

    @Override
    public JSONObject getParametersSchema() {
        ToolRegistry.ToolDef def = toolRegistry.getToolDef("task_history");
        return def != null ? def.parameters : new JSONObject().set("type", "object").set("properties", new JSONObject());
    }

    @Override
    public String execute(JSONObject args) {
        try {
            {
                    String taskNo = args.getStr("taskNo", null);

                    // 指定 taskNo → 精确查询，不限时间
                    if (taskNo != null && !taskNo.isEmpty()) {
                        TaskHistoryService.HistorySummary hs = taskHistoryService.findByTaskNo(taskNo);
                        JSONObject result = new JSONObject();
                        result.set("queryTaskNo", taskNo);
                        result.set("matchedCount", hs != null ? 1 : 0);
                        result.set("checkedAt", LocalDateTime.now().format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")));
                        if (hs == null) {
                            result.set("message", "未找到任务 " + taskNo + "，请检查任务号是否正确。");
                            return result.toString();
                        }
                        JSONObject item = new JSONObject();
                        item.set("taskNo", hs.getTaskNo());
                        item.set("taskType", hs.getTaskType());
                        item.set("status", hs.getStatus());
                        item.set("fromCode", hs.getFromCode());
                        item.set("toCode", hs.getToCode());
                        item.set("totalSteps", hs.getTotalSteps());
                        item.set("doneSteps", hs.doneSteps);
                        item.set("durationSeconds", hs.durationSeconds);
                        item.set("createTime", hs.plan.getCreateTime() != null ?
                                hs.plan.getCreateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) : null);
                        item.set("updateTime", hs.plan.getUpdateTime() != null ?
                                hs.plan.getUpdateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) : null);
                        JSONArray stepsArr = new JSONArray();
                        for (com.warehouse.simulator.entity.TaskStepEntity se : hs.steps) {
                            JSONObject s = new JSONObject();
                            s.set("stepNo", se.getStepNo());
                            s.set("stepType", se.getStepType());
                            s.set("status", se.getStatus());
                            s.set("fromPosition", se.getFromPosition());
                            s.set("toPosition", se.getToPosition());
                            s.set("assignedAgvId", se.getAssignedAgvId());
                            s.set("failReason", se.getFailReason());
                            stepsArr.add(s);
                        }
                        item.set("steps", stepsArr);
                        result.set("item", item);

                        Long ds = hs.durationSeconds;
                        if (ds != null && ds > 0) {
                            JSONObject dur = new JSONObject();
                            dur.set("seconds", ds);
                            dur.set("formatted", String.format("%d分%.1f秒", ds / 60, ds % 60.0));
                            result.set("duration", dur);
                        }
                        return result.toString();
                    }

                    // 不指定 taskNo → 时间范围统计
                    int minutesBack = args.getInt("minutesBack", 30);
                    String taskType = args.getStr("taskType", null);
                    String status = args.getStr("status", null);
                    int limit = args.getInt("limit", 30);

                    LocalDateTime startTime = LocalDateTime.now().minusMinutes(minutesBack);
                    List<TaskHistoryService.HistorySummary> history = taskHistoryService.queryHistory(
                            startTime, null, taskType, status, null, Math.min(limit, 200));

                    JSONObject result = new JSONObject();
                    result.set("minutesBack", minutesBack);
                    result.set("matchedCount", history.size());
                    result.set("checkedAt", LocalDateTime.now().format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")));

                    if (history.isEmpty()) {
                        result.set("message", "该时间范围内无符合条件的任务");
                        return result.toString();
                    }

                    // 统计维度
                    Map<String, int[]> typeSummary = new LinkedHashMap<>(); // type -> [total, done, failed, cancelled]
                    long totalDuration = 0;
                    int withDuration = 0;
                    long minDuration = Long.MAX_VALUE, maxDuration = 0;

                    for (TaskHistoryService.HistorySummary h : history) {
                        String t = h.getTaskType() != null ? h.getTaskType() : "未知";
                        typeSummary.computeIfAbsent(t, k -> new int[4])[0]++;
                        String s = h.getStatus();
                        if ("DONE".equals(s)) typeSummary.get(t)[1]++;
                        else if ("FAILED".equals(s)) typeSummary.get(t)[2]++;
                        else if ("CANCELLED".equals(s)) typeSummary.get(t)[3]++;

                        if (h.durationSeconds != null && h.durationSeconds > 0) {
                            totalDuration += h.durationSeconds;
                            withDuration++;
                            if (h.durationSeconds < minDuration) minDuration = h.durationSeconds;
                            if (h.durationSeconds > maxDuration) maxDuration = h.durationSeconds;
                        }
                    }

                    // 耗时汇总
                    JSONObject durationInfo = new JSONObject();
                    durationInfo.set("avgSeconds", withDuration > 0
                            ? Math.round((double) totalDuration / withDuration) : 0);
                    durationInfo.set("minSeconds", withDuration > 0 ? minDuration : 0);
                    durationInfo.set("maxSeconds", withDuration > 0 ? maxDuration : 0);
                    durationInfo.set("samplesWithDuration", withDuration);
                    result.set("durationStats", durationInfo);

                    // 按类型
                    JSONObject byType = new JSONObject();
                    for (Map.Entry<String, int[]> e : typeSummary.entrySet()) {
                        int[] c = e.getValue();
                        JSONObject bt = new JSONObject();
                        bt.set("total", c[0]);
                        bt.set("done", c[1]);
                        bt.set("failed", c[2]);
                        bt.set("cancelled", c[3]);
                        bt.set("successRate", c[0] > 0
                                ? Math.round((double) c[1] / c[0] * 1000) / 10.0 : 0);
                        byType.set(e.getKey(), bt);
                    }
                    result.set("byType", byType);

                    // 最近N条明细
                    JSONArray items = new JSONArray();
                    for (int i = 0; i < Math.min(history.size(), 20); i++) {
                        TaskHistoryService.HistorySummary h = history.get(i);
                        JSONObject item = new JSONObject();
                        item.set("taskNo", h.getTaskNo());
                        item.set("taskType", h.getTaskType());
                        item.set("status", h.getStatus());
                        item.set("fromCode", h.getFromCode());
                        item.set("toCode", h.getToCode());
                        item.set("totalSteps", h.getTotalSteps());
                        item.set("doneSteps", h.doneSteps);
                        item.set("durationSeconds", h.durationSeconds);
                        item.set("createTime", h.getCreateTime() != null
                                ? h.getCreateTime().format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")) : null);
                        items.add(item);
                    }
                    result.set("recentTasks", items);

                    return result.toString();
                }
        } catch (Exception e) {
            log.error("[task_history] 执行失败", e);
            return "{\"error\": \"" + e.getMessage().replace("\"", "\\\"") + "\"}";
        }
    }
}
