package com.warehouse.wcs.model;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * 步骤自动重试策略（P1-3）。
 *
 * <h3>为什么必须区分失败类型</h3>
 * "重试"对两类失败的意义完全不同：
 * <ul>
 *   <li><b>可重试</b>：下发失败、超时、设备离线——车没动、货没动，重发一次指令大概率就能过去，
 *       这类失败现场 90% 是网络抖动或 RCS 瞬时 500；</li>
 *   <li><b>不可重试</b>：取货失败、放货失败、锁冲突、补偿失败——物理世界已经发生了事实，
 *       盲目重发会让车再跑一趟、把货挪错位，甚至覆盖别人刚写进去的状态。</li>
 * </ul>
 * 所以默认白名单只放 {@code DISPATCH_FAIL / TIMEOUT / DEVICE_OFFLINE}，
 * 未知类型（{@code STEP_FAIL}）一律不重试——宁可按失败处理走人工，也不要自动制造二次事故。
 *
 * <h3>为什么退避而不是立即重试</h3>
 * 下发失败常伴随 RCS 短暂不可用，立刻重试只会连续撞同一个墙；
 * 按 {@code base × multiplier^(n-1)} 退避（默认 30s → 60s → 120s，封顶 5min），
 * 给对端留出恢复窗口，同时不让任务无限期挂着。
 */
@Component
public class RetryPolicy {

    private static final Logger log = LoggerFactory.getLogger(RetryPolicy.class);

    /** 默认可重试类型：只放"物理状态未改变"的失败 */
    public static final Set<ExceptionType> DEFAULT_RETRYABLE = Collections.unmodifiableSet(
            EnumSet.of(ExceptionType.DISPATCH_FAIL, ExceptionType.TIMEOUT, ExceptionType.DEVICE_OFFLINE));

    private final boolean enabled;
    private final int maxAttempts;
    private final long backoffBaseMs;
    private final double multiplier;
    private final long maxBackoffMs;
    private final Set<ExceptionType> retryable;

    public RetryPolicy(@Value("${wcs.retry.enabled:true}") boolean enabled,
                       @Value("${wcs.retry.max-attempts:3}") int maxAttempts,
                       @Value("${wcs.retry.backoff-base-ms:30000}") long backoffBaseMs,
                       @Value("${wcs.retry.multiplier:2.0}") double multiplier,
                       @Value("${wcs.retry.max-backoff-ms:300000}") long maxBackoffMs,
                       @Value("${wcs.retry.retryable-types:DISPATCH_FAIL,TIMEOUT,DEVICE_OFFLINE}")
                       String retryableTypes) {
        this.enabled = enabled;
        // 0 是合法配置（= 关闭自动重试），负数按 0 处理
        this.maxAttempts = Math.max(0, maxAttempts);
        this.backoffBaseMs = Math.max(0, backoffBaseMs);
        this.multiplier = multiplier <= 1.0 ? 1.0 : multiplier;
        this.maxBackoffMs = Math.max(this.backoffBaseMs, maxBackoffMs);
        this.retryable = parseTypes(retryableTypes);
        log.info("[自动重试] 配置: enabled={}, 最大重试={}次, 退避={}ms×{}, 上限={}ms, 可重试类型={}",
                enabled, this.maxAttempts, this.backoffBaseMs, this.multiplier, this.maxBackoffMs, this.retryable);
    }

    /** 测试/嵌入式场景直接给定参数 */
    public static RetryPolicy of(boolean enabled, int maxAttempts, long baseMs,
                                 double multiplier, long maxMs, Set<ExceptionType> types) {
        return new RetryPolicy(enabled, maxAttempts, baseMs, multiplier, maxMs, join(types));
    }

    private static String join(Set<ExceptionType> types) {
        if (types == null || types.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (ExceptionType t : types) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(t.name());
        }
        return sb.toString();
    }

    private static Set<ExceptionType> parseTypes(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return Collections.emptySet();
        }
        Set<ExceptionType> set = EnumSet.noneOf(ExceptionType.class);
        for (String part : raw.split(",")) {
            String name = part.trim();
            if (name.isEmpty()) {
                continue;
            }
            try {
                set.add(ExceptionType.valueOf(name.toUpperCase()));
            } catch (IllegalArgumentException e) {
                log.warn("[自动重试] 忽略非法可重试类型: {}", name);
            }
        }
        return Collections.unmodifiableSet(set);
    }

    /**
     * 是否应自动重试。
     *
     * @param type           失败类型
     * @param alreadyRetried 已重试次数（首次失败为 0）
     */
    public boolean canRetry(ExceptionType type, int alreadyRetried) {
        if (!enabled || type == null || alreadyRetried >= maxAttempts) {
            return false;
        }
        if (type.isManualOnly() || type.isCompensationRelated()) {
            return false;
        }
        return retryable.contains(type);
    }

    /**
     * 第 {@code attempt} 次重试（从 1 开始）的退避时长。
     * 30s → 60s → 120s → 240s → 封顶 300s（默认配置）。
     */
    public long backoffMs(int attempt) {
        if (attempt <= 1) {
            return Math.min(backoffBaseMs, maxBackoffMs);
        }
        double factor = Math.pow(multiplier, attempt - 1);
        long delay = (long) (backoffBaseMs * factor);
        if (delay <= 0) {
            delay = backoffBaseMs;
        }
        return Math.min(delay, maxBackoffMs);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public long getBackoffBaseMs() {
        return backoffBaseMs;
    }

    public long getMaxBackoffMs() {
        return maxBackoffMs;
    }

    /** 退避倍数（声明式重试策略未覆盖时的兜底默认值） */
    public double getMultiplier() {
        return multiplier;
    }

    /** 可重试类型（只读视图，便于运维接口展示） */
    public Set<ExceptionType> getRetryable() {
        return retryable;
    }

    @Override
    public String toString() {
        return String.format("RetryPolicy{enabled=%s, maxAttempts=%d, base=%dms, x%.1f, cap=%dms, types=%s}",
                enabled, maxAttempts, backoffBaseMs, multiplier, maxBackoffMs, retryable);
    }
}
