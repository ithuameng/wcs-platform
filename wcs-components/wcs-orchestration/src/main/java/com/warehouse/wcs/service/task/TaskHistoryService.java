package com.warehouse.wcs.service.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.TaskPlanEntity;
import com.warehouse.wcs.entity.TaskStepEntity;
import com.warehouse.wcs.mapper.TaskPlanMapper;
import com.warehouse.wcs.mapper.TaskStepMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 任务历史查询服务
 *
 * 从 DB 查询已完成/已取消/失败的历史任务，提供按时间范围、任务类型、状态筛选的能力。
 */
@Service
public class TaskHistoryService {

    private final TaskPlanMapper taskPlanMapper;
    private final TaskStepMapper taskStepMapper;

    public TaskHistoryService(TaskPlanMapper taskPlanMapper, TaskStepMapper taskStepMapper) {
        this.taskPlanMapper = taskPlanMapper;
        this.taskStepMapper = taskStepMapper;
    }

    /**
     * 历史任务摘要 DTO
     */
    public static class HistorySummary {
        public TaskPlanEntity plan;
        public List<TaskStepEntity> steps = Collections.emptyList();
        /** 第一步创建到最后一步更新的耗时（秒），终态任务才有意义 */
        public Long durationSeconds;
        /** 完成步骤数 */
        public int doneSteps;

        public String getTaskNo()     { return plan.getTaskNo(); }
        public String getTaskType()   { return plan.getTaskType(); }
        public String getStatus()     { return plan.getStatus(); }
        public int    getTotalSteps() { return plan.getTotalSteps() != null ? plan.getTotalSteps() : 0; }
        public LocalDateTime getCreateTime() { return plan.getCreateTime(); }
        public LocalDateTime getUpdateTime() { return plan.getUpdateTime(); }
        public String getFromCode() { return plan.getFromCode(); }
        public String getToCode()   { return plan.getToCode(); }
    }

    /**
     * 查询历史任务（终态：DONE / FAILED / CANCELLED）
     *
     * @param startTime 开始时间（含），null 表示不限
     * @param endTime   结束时间（含），null 表示不限
     * @param taskType  任务类型关键字（如 "入库"），null 表示不限
     * @param status    DB 状态字符串，null 表示不限
     * @param taskNo    任务号关键字（模糊匹配），null 表示不限
     * @param limit     最大返回条数
     */
    public List<HistorySummary> queryHistory(LocalDateTime startTime, LocalDateTime endTime,
                                              String taskType, String status, String taskNo, int limit) {
        return queryHistory(startTime, endTime, taskType, status, taskNo, null, null, limit, false);
    }

    /**
     * 查询历史任务
     *
     * @param includeRunning true 时包含运行中的任务（用于首页吞吐趋势统计"创建量"），false 只查终态
     */
    public List<HistorySummary> queryHistory(LocalDateTime startTime, LocalDateTime endTime,
                                              String taskType, String status, String taskNo,
                                              String fromCode, String toCode, int limit,
                                              boolean includeRunning) {
        LambdaQueryWrapper<TaskPlanEntity> wrapper = new LambdaQueryWrapper<>();
        // 默认只查终态；includeRunning=true 时不过滤状态（任务创建即计入趋势）
        if (!includeRunning) {
            wrapper.in(TaskPlanEntity::getStatus, Arrays.asList("DONE", "FAILED", "CANCELLED"));
        }

        if (startTime != null) wrapper.ge(TaskPlanEntity::getCreateTime, startTime);
        if (endTime != null)   wrapper.le(TaskPlanEntity::getCreateTime, endTime);
        if (taskType != null && !taskType.isEmpty())
            wrapper.like(TaskPlanEntity::getTaskType, taskType);
        if (status != null && !status.isEmpty())
            wrapper.eq(TaskPlanEntity::getStatus, status);
        if (taskNo != null && !taskNo.trim().isEmpty())
            wrapper.like(TaskPlanEntity::getTaskNo, taskNo.trim());
        if (fromCode != null && !fromCode.trim().isEmpty())
            wrapper.like(TaskPlanEntity::getFromCode, fromCode.trim());
        if (toCode != null && !toCode.trim().isEmpty())
            wrapper.like(TaskPlanEntity::getToCode, toCode.trim());

        wrapper.orderByDesc(TaskPlanEntity::getCreateTime);
        wrapper.last("LIMIT " + Math.max(1, Math.min(limit, 2000)));

        List<TaskPlanEntity> plans = taskPlanMapper.selectList(wrapper);
        if (plans.isEmpty()) return Collections.emptyList();

        // 批量查询步骤
        List<String> taskNos = new ArrayList<>();
        for (TaskPlanEntity p : plans) taskNos.add(p.getTaskNo());
        Map<String, List<TaskStepEntity>> stepMap = batchLoadSteps(taskNos);

        List<HistorySummary> result = new ArrayList<>();
        for (TaskPlanEntity p : plans) {
            HistorySummary s = new HistorySummary();
            s.plan = p;
            List<TaskStepEntity> steps = stepMap.getOrDefault(p.getTaskNo(), Collections.emptyList());
            s.steps = steps;
            s.doneSteps = (int) steps.stream().filter(st -> "DONE".equals(st.getStatus())).count();
            s.durationSeconds = calcDuration(steps);
            result.add(s);
        }
        return result;
    }

    /** 批量加载步骤，按 taskNo 分组 */
    private Map<String, List<TaskStepEntity>> batchLoadSteps(List<String> taskNos) {
        if (taskNos.isEmpty()) return Collections.emptyMap();
        LambdaQueryWrapper<TaskStepEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(TaskStepEntity::getTaskNo, taskNos);
        wrapper.orderByAsc(TaskStepEntity::getStepNo);
        List<TaskStepEntity> allSteps = taskStepMapper.selectList(wrapper);

        Map<String, List<TaskStepEntity>> map = new LinkedHashMap<>();
        for (TaskStepEntity s : allSteps) {
            map.computeIfAbsent(s.getTaskNo(), k -> new ArrayList<>()).add(s);
        }
        return map;
    }

    /**
     * 按任务单号精确查找（不限状态，查找所有状态的任务）
     * @return 找到则返回摘要，找不到返回 null
     */
    public HistorySummary findByTaskNo(String taskNo) {
        if (taskNo == null || taskNo.isEmpty()) return null;
        LambdaQueryWrapper<TaskPlanEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TaskPlanEntity::getTaskNo, taskNo);
        TaskPlanEntity plan = taskPlanMapper.selectOne(wrapper);
        if (plan == null) return null;

        HistorySummary s = new HistorySummary();
        s.plan = plan;

        // 加载步骤
        LambdaQueryWrapper<TaskStepEntity> stepWrapper = new LambdaQueryWrapper<>();
        stepWrapper.eq(TaskStepEntity::getTaskNo, taskNo);
        stepWrapper.orderByAsc(TaskStepEntity::getStepNo);
        List<TaskStepEntity> steps = taskStepMapper.selectList(stepWrapper);
        s.steps = steps != null ? steps : Collections.emptyList();
        s.doneSteps = (int) s.steps.stream().filter(st -> "DONE".equals(st.getStatus())).count();
        s.durationSeconds = calcDuration(s.steps);
        return s;
    }

    /** 计算步骤链耗时：第一步 createTime → 最后一步 updateTime（秒） */
    private static Long calcDuration(List<TaskStepEntity> steps) {
        if (steps.isEmpty()) return null;
        LocalDateTime first = steps.get(0).getCreateTime();
        LocalDateTime last = steps.get(steps.size() - 1).getUpdateTime();
        if (first == null || last == null) return null;
        return java.time.Duration.between(first, last).getSeconds();
    }
}
