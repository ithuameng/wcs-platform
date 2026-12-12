package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 *
 * 并行汇聚（PARALLEL_FORK/PARALLEL_JOIN）：
 *   同一并行组内的步骤共享 parallelGroup、按 branchNo 划分分支，组内步骤在 steps 中连续排列。
 *   currentStepIndex 在组内保持不变（指向组起始步），组内全部分支完成后一次性跨过整个组。
 *   串行计划的行为与旧版逐字段一致（parallelGroup 恒为 null）。
 */
public class TaskPlan {
    private final String taskNo;
    /** 任务链编号；LIFO 倒库链使用 */
    private String chainNo;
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

    // ==================== 运行期分支跳过（S5） ====================

    /**
     * 把一段 stepNo 区间内的步骤标记为跳过（调用方负责持久化）。
     *
     * @return 实际标记的步骤数
     */
    public int markSkipped(int fromStepNo, int toStepNo) {
        int count = 0;
        for (TaskStep s : steps) {
            if (s.getStepNo() < fromStepNo || s.getStepNo() > toStepNo) {
                continue;
            }
            if (s.getStatus() != StepStatus.PENDING) {
                continue;
            }
            s.setStatus(StepStatus.SKIPPED);
            s.setFailReason("运行期分支未选中，已跳过");
            count++;
        }
        return count;
    }

    // ==================== 并行汇聚支持 ====================

    /** 步骤状态是否已达终态（DONE/FAILED/CANCELLED/COMPENSATED，均不再自行流转） */
    public static boolean isTerminal(StepStatus status) {
        return status != null && status.isTerminal();
    }

    /**
     * 步骤是否"妥善落定"（DONE/CANCELLED/COMPENSATED）。
     * 与终态的区别：FAILED 属于终态但不算妥善落定——并行组只要有任一分支失败，
     * 汇聚就不应放行后续步骤（由失败处理链路接管补偿）。
     */
    public static boolean isSettled(StepStatus status) {
        return status == StepStatus.DONE
                || status == StepStatus.CANCELLED
                || status == StepStatus.COMPENSATED
                || status == StepStatus.SKIPPED; // 运行期分支跳过的步骤同样视为妥善落定（S5）
    }

    /** 并行组内是否全部成员已妥善落定（组不存在时返回 true） */
    public boolean isParallelGroupComplete(String group) {
        if (group == null) return true;
        boolean any = false;
        for (TaskStep s : steps) {
            if (!group.equals(s.getParallelGroup())) continue;
            any = true;
            if (!isSettled(s.getStatus())) return false;
        }
        return any;
    }

    /** 并行组内最大 stepNo（用于跨过整个组；stepNo 为 1-based，恰好等于组后一步的 0-based 索引） */
    public int maxStepNoOfGroup(String group) {
        int max = 0;
        for (TaskStep s : steps) {
            if (group.equals(s.getParallelGroup()) && s.getStepNo() > max) {
                max = s.getStepNo();
            }
        }
        return max;
    }

    /**
     * 当前应执行的步骤集合（并行组感知）。
     * <ul>
     *   <li>串行：至多一个（等价于旧版 getCurrentStep）。</li>
     *   <li>并行组：每个分支取其"首个未终态"步骤，一分支至多一个。</li>
     * </ul>
     */
    public List<TaskStep> getReadySteps() {
        int idx = currentStepIndex.get();
        // 运行期分支跳过的步骤不再投递；指针连续跨过 SKIPPED 段（S5）
        while (idx < steps.size() && steps.get(idx).getStatus() == StepStatus.SKIPPED) {
            idx++;
        }
        if (idx < steps.size()) {
            currentStepIndex.set(idx);
        }
        if (idx >= steps.size()) {
            return Collections.emptyList();
        }
        TaskStep head = steps.get(idx);
        String group = head.getParallelGroup();
        if (group == null) {
            return Collections.singletonList(head);
        }
        // 按分支取首个未终态步骤（steps 已按 stepNo 升序）
        Map<Integer, TaskStep> firstPerBranch = new LinkedHashMap<>();
        for (TaskStep s : steps) {
            if (!group.equals(s.getParallelGroup())) continue;
            if (isTerminal(s.getStatus())) continue;
            firstPerBranch.putIfAbsent(s.getBranchNo(), s);
        }
        return new ArrayList<>(firstPerBranch.values());
    }

    /**
     * 步骤完成后的指针推进（并行组感知，替代旧版直接 advancePastStep）。
     * <ul>
     *   <li>串行步骤：index = stepNo（与旧版 advancePastStep 等价）。</li>
     *   <li>并行成员：组内全部完成时 index = 组内最大 stepNo（跨过整组）；否则指针不动，继续等待其它分支。</li>
     * </ul>
     */
    public void onStepCompleted(TaskStep completed) {
        if (completed == null) return;
        String group = completed.getParallelGroup();
        if (group == null) {
            currentStepIndex.set(completed.getStepNo());
            return;
        }
        if (isParallelGroupComplete(group)) {
            currentStepIndex.set(maxStepNoOfGroup(group));
        }
    }

    /** 计划是否已全部完成（所有步骤均妥善落定，无失败/未完成步骤） */
    public boolean isCompleted() {
        if (steps.isEmpty()) return true;
        for (TaskStep s : steps) {
            if (!isSettled(s.getStatus())) return false;
        }
        return true;
    }

    // ---------- Getter / Setter ----------

    public String getTaskNo() { return taskNo; }
    public String getChainNo() { return chainNo; }
    public void setChainNo(String chainNo) { this.chainNo = chainNo; }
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
    public void setMaxHeightOnLastStep(Integer maxHeight, StepBuilder stepBuilder) {
        if (maxHeight == null) return;
        TaskStep last = null;
        for (TaskStep s : steps) {
            if (last == null || s.getStepNo() > last.getStepNo()) last = s;
        }
        if (last != null) {
            last.setMaxHeight(maxHeight);
            // 同步刷新该步 RCS 请求体，写入货架高度上限 shelfHeightUpperLimit
            last.setRequestData(stepBuilder.buildRequestData(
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
