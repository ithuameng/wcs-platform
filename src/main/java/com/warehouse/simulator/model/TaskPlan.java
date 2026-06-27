package com.warehouse.simulator.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 任务计划（聚合根）
 * 一个任务单（taskNo）对应一个 TaskPlan，内含多个有序的 TaskStep
 *
 * currentStepIndex 指向下一个待执行的步骤（-1=未开始，0=第1步待执行）
 *
 * 示例：入库任务 Z202605070277646
 *   steps[0] = 潜伏：BUFFER_01(HAS_RACK_GOODS) → DOCK_01(FREE)
 *   steps[1] = 搬运：DOCK_01(HAS_RACK_GOODS) → STORE_03(FREE)
 */
public class TaskPlan {
    private final String taskNo;
    private String taskType;                   // 入库 / 出库 / 入库(含腾位) / 出库(含补空架) / 跨区补空架
    private LocalDateTime createTime;          // 任务创建时间（用于排序展示）
    private final List<TaskStep> steps = new ArrayList<>();
    private final AtomicInteger currentStepIndex = new AtomicInteger(-1);  // 下一个待执行步骤的索引，线程安全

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
     * 获取当前待执行步骤，首次调用时初始化指针到 0
     */
    public TaskStep getCurrentStep() {
        // CAS 保证首次初始化原子性
        currentStepIndex.compareAndSet(-1, 0);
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
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    public List<TaskStep> getAllSteps() { return steps; }
    public int getTotalSteps() { return steps.size(); }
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
