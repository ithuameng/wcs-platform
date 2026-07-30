package com.warehouse.wcs.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 编排各阶段耗时统计（纳秒精度）
 */
public class PhaseTiming {

    /** 区间校验耗时（纳秒） */
    private long validationNanos;

    /** CAS预锁耗时（纳秒） */
    private long preLockNanos;

    /** 构建上下文耗时（纳秒） */
    private long contextBuildNanos;

    /** 各策略构建耗时列表（纳秒） */
    private List<Long> strategyBuildNanos;

    /** 失败回滚耗时（纳秒） */
    private long rollbackNanos;

    /** 总耗时（纳秒） */
    private long totalNanos;

    public PhaseTiming() {
        this.strategyBuildNanos = new ArrayList<>();
    }

    // ==================== Getter / Setter ====================

    public long getValidationNanos() { return validationNanos; }
    public void setValidationNanos(long validationNanos) { this.validationNanos = validationNanos; }

    public long getPreLockNanos() { return preLockNanos; }
    public void setPreLockNanos(long preLockNanos) { this.preLockNanos = preLockNanos; }

    public long getContextBuildNanos() { return contextBuildNanos; }
    public void setContextBuildNanos(long contextBuildNanos) { this.contextBuildNanos = contextBuildNanos; }

    public List<Long> getStrategyBuildNanos() { return strategyBuildNanos; }
    public void setStrategyBuildNanos(List<Long> strategyBuildNanos) { this.strategyBuildNanos = strategyBuildNanos; }

    public long getRollbackNanos() { return rollbackNanos; }
    public void setRollbackNanos(long rollbackNanos) { this.rollbackNanos = rollbackNanos; }

    public long getTotalNanos() { return totalNanos; }
    public void setTotalNanos(long totalNanos) { this.totalNanos = totalNanos; }

    public void addStrategyBuildNanos(long nanos) {
        this.strategyBuildNanos.add(nanos);
    }

    /**
     * 转为微秒级别（更适合前端展示）
     */
    public OrchestrationTraceRecord.PhaseTimingMs toMilliseconds() {
        OrchestrationTraceRecord.PhaseTimingMs ms = new OrchestrationTraceRecord.PhaseTimingMs();
        ms.validationUs = validationNanos / 1000;
        ms.preLockUs = preLockNanos / 1000;
        ms.contextBuildUs = contextBuildNanos / 1000;
        long strategyTotal = 0;
        for (long ns : strategyBuildNanos) {
            strategyTotal += ns;
        }
        ms.strategiesTotalUs = strategyTotal / 1000;
        ms.totalUs = totalNanos / 1000;
        return ms;
    }
}
