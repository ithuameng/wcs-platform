package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.model.TaskStep;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 任务计划（聚合根）
 * 一个任务单（taskNo）对应一个 TaskPlan，内含多个有序的 TaskStep
 *
 * currentStepIndex 指向下一个待执行的步骤（0=第1步待执行，完成后递增）
 *
 * 示例：入库任务 Z202605070277646
 *   steps[0] = 潜伏：BUFFER_01(HAS_RACK_GOODS) → DOCK_01(FREE)
 *   steps[1] = 搬运：DOCK_01(HAS_RACK_GOODS) → STORE_03(FREE)
 */
public class TaskPlan {
    private final String taskNo;
    private String taskType;                   // 入库 / 出库 / 入库(含腾位) / 出库(含补空架) / 跨区补空架
    private TaskSource source;                 // 任务来源：WMS（WMS下发）/ SYSTEM（系统内部）
    private LocalDateTime createTime;          // 任务创建时间（用于排序展示）
    private final List<TaskStep> steps = new ArrayList<>();
    private final AtomicInteger currentStepIndex = new AtomicInteger(0);  // 下一个待执行步骤的索引，线程安全

    /** WMS下发的源位置（编排前记录，中间位置可能变化） */
    private String fromCode;
    /** WMS下发的目标位置（编排前记录，中间位置可能变化） */
    private String toCode;

    public TaskPlan(String taskNo) {
        this.taskNo = taskNo;
    }

    public void addStep(TaskStep step) {
        this.steps.add(step);
    }

    /**
     * 获取当前待执行步骤（初始指向第1步，索引 0）
     */
    public TaskStep getCurrentStep() {
        int idx = currentStepIndex.get();
        if (idx >= steps.size()) {
            return null;
        }
        return steps.get(idx);
    }

    /**
     * 基于已完成步骤的 stepNo 设置指针到下一步
     * stepNo 是 1-based，恰好等于下一个步骤的 0-based index
     */
    public void advancePastStep(int completedStepNo) {
        this.currentStepIndex.set(completedStepNo);
    }

    /** 是否还有后续步骤 */
    public boolean hasNextStep() {
        return currentStepIndex.get() < steps.size();
    }

    // ---------- Getter / Setter ----------

    public String getTaskNo() { return taskNo; }
    public String getTaskType() { return taskType; }
    public void setTaskType(String taskType) { this.taskType = taskType; }
    public TaskSource getSource() { return source; }
    public void setSource(TaskSource source) { this.source = source; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    public List<TaskStep> getAllSteps() { return steps; }
    public int getTotalSteps() { return steps.size(); }

    /**
     * 将入库最大堆高写入序号最大的步骤（入库任务最后一步 = CARRY 搬运到存储位）。
     * maxHeight 为 null 时不做任何处理。
     */
    public void setMaxHeightOnLastStep(Integer maxHeight) {
        if (maxHeight == null) return;
        TaskStep last = null;
        for (TaskStep s : steps) {
            if (last == null || s.getStepNo() > last.getStepNo()) last = s;
        }
        if (last != null) {
            last.setMaxHeight(maxHeight);
            // 同步刷新该步 RCS 请求体，写入货架高度上限 shelfHeightUpperLimit
            last.setRequestData(StepBuilder.buildRequestData(
                    last.getStepId(), last.getVehicleClass(),
                    last.getFromPosition(), last.getToPosition(), maxHeight));
        }
    }
    public int getCurrentStepIndex() { return currentStepIndex.get(); }
    public String getFromCode() { return fromCode; }
    public void setFromCode(String fromCode) { this.fromCode = fromCode; }
    public String getToCode() { return toCode; }
    public void setToCode(String toCode) { this.toCode = toCode; }

    @Override
    public String toString() {
        return String.format("TaskPlan{task=%s, type=%s, steps=%d, nextIdx=%d}",
                taskNo, taskType, steps.size(), currentStepIndex.get());
    }
}
