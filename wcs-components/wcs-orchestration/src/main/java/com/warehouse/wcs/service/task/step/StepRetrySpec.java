package com.warehouse.wcs.service.task.step;

import com.warehouse.wcs.model.ExceptionType;

import java.util.Set;

/**
 * 步骤种类声明式重试策略（P1-3 增强）。
 *
 * <p>由 {@link StepKindDescriptor#retrySpec()} 声明，表达"这一类步骤失败后该怎么重试"，
 * 各字段为 {@code null} 表示继承全局 {@code RetryPolicy}（{@code wcs.retry.*}）的对应默认值。
 * 因此现有种类保持 {@link #INHERIT} 即行为零变化，只有需要差异化的种类才覆写。</p>
 *
 * <p>示例：车辆搬运声明"退避 15s、最多 5 次"——把 RCS 抖动的容忍度调高；</p>
 *
 * @see com.warehouse.wcs.service.task.retry.StepRetryScheduler#delayMs
 */
public final class StepRetrySpec {

    /** 完全继承全局策略 */
    public static final StepRetrySpec INHERIT = new StepRetrySpec(null, null, null, null, null, null);

    private final Boolean enabled;
    private final Integer maxAttempts;
    private final Long backoffBaseMs;
    private final Double multiplier;
    private final Long maxBackoffMs;
    private final Set<ExceptionType> retryableTypes;

    private StepRetrySpec(Boolean enabled, Integer maxAttempts, Long backoffBaseMs,
                          Double multiplier, Long maxBackoffMs, Set<ExceptionType> retryableTypes) {
        this.enabled = enabled;
        this.maxAttempts = maxAttempts;
        this.backoffBaseMs = backoffBaseMs;
        this.multiplier = multiplier;
        this.maxBackoffMs = maxBackoffMs;
        this.retryableTypes = retryableTypes;
    }

    /** 覆盖重试次数与首次退避（其余继承全局） */
    public static StepRetrySpec of(Integer maxAttempts, Long backoffBaseMs) {
        return new StepRetrySpec(null, maxAttempts, backoffBaseMs, null, null, null);
    }

    /** 关闭该种类的自动重试 */
    public static StepRetrySpec disabled() {
        return new StepRetrySpec(Boolean.FALSE, null, null, null, null, null);
    }

    /** 覆盖可重试异常类型集合（其余继承全局） */
    public static StepRetrySpec types(Set<ExceptionType> retryableTypes) {
        return new StepRetrySpec(null, null, null, null, null, retryableTypes);
    }

    /** 是否声明了任意覆盖项 */
    public boolean hasOverrides() {
        return enabled != null || maxAttempts != null || backoffBaseMs != null
                || multiplier != null || maxBackoffMs != null || retryableTypes != null;
    }

    public Boolean getEnabled() { return enabled; }
    public Integer getMaxAttempts() { return maxAttempts; }
    public Long getBackoffBaseMs() { return backoffBaseMs; }
    public Double getMultiplier() { return multiplier; }
    public Long getMaxBackoffMs() { return maxBackoffMs; }
    public Set<ExceptionType> getRetryableTypes() { return retryableTypes; }
}
