package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.service.orchestration.TaskPlan;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 编排结果包装类
 *
 * 替代裸 {@link TaskPlan} 作为编排返回值，失败时携带各策略的失败原因。
 */
public class OrchestrationResult {

    private final TaskPlan plan;
    private final List<String> failureReasons;

    private OrchestrationResult(TaskPlan plan, List<String> failureReasons) {
        this.plan = plan;
        this.failureReasons = failureReasons != null
                ? Collections.unmodifiableList(failureReasons)
                : Collections.emptyList();
    }

    public static OrchestrationResult success(TaskPlan plan) {
        return new OrchestrationResult(plan, null);
    }

    public static OrchestrationResult failure(List<String> failureReasons) {
        return new OrchestrationResult(null, failureReasons);
    }

    /** 是否编排成功 */
    public boolean isSuccess() {
        return plan != null;
    }

    /** 获取任务计划（成功时非 null） */
    public TaskPlan getPlan() {
        return plan;
    }

    /** 获取失败原因列表（失败时非空） */
    public List<String> getFailureReasons() {
        return failureReasons;
    }

    /**
     * 获取格式化的失败原因摘要（用于展示）
     */
    public String getFailureSummary() {
        if (failureReasons.isEmpty()) return "未知原因";
        if (failureReasons.size() == 1) return failureReasons.get(0);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < failureReasons.size(); i++) {
            if (i > 0) sb.append("\n");
            sb.append("  ").append(i + 1).append(". ").append(failureReasons.get(i));
        }
        return sb.toString();
    }
}
