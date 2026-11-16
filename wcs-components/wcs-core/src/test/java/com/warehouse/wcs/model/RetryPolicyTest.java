package com.warehouse.wcs.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 自动重试策略单测（P1-3）。
 *
 * <p>这里的每一条断言对应现场一条真实教训：
 * 重试放错类型比不重试更危险，所以"不可重试"的用例比"可重试"更重要。
 */
class RetryPolicyTest {

    private RetryPolicy policy(int maxAttempts) {
        return RetryPolicy.of(true, maxAttempts, 30_000, 2.0, 300_000, RetryPolicy.DEFAULT_RETRYABLE);
    }

    @Test
    @DisplayName("下发失败/超时/设备离线可重试（物理状态未改变）")
    void retryableTypes() {
        RetryPolicy p = policy(3);
        assertThat(p.canRetry(ExceptionType.DISPATCH_FAIL, 0)).isTrue();
        assertThat(p.canRetry(ExceptionType.TIMEOUT, 0)).isTrue();
        assertThat(p.canRetry(ExceptionType.DEVICE_OFFLINE, 0)).isTrue();
    }

    @Test
    @DisplayName("取货失败/放货失败/锁冲突不重试（物理事实已发生）")
    void nonRetryablePhysicalTypes() {
        RetryPolicy p = policy(3);
        assertThat(p.canRetry(ExceptionType.PICK_FAIL, 0)).isFalse();
        assertThat(p.canRetry(ExceptionType.DROP_FAIL, 0)).isFalse();
        assertThat(p.canRetry(ExceptionType.LOCK_CONFLICT, 0)).isFalse();
    }

    @Test
    @DisplayName("未知失败类型不重试：宁可按失败走人工，也不要自动制造二次事故")
    void unknownTypeNotRetried() {
        RetryPolicy p = policy(3);
        assertThat(p.canRetry(ExceptionType.STEP_FAIL, 0)).isFalse();
        assertThat(p.canRetry(null, 0)).isFalse();
    }

    @Test
    @DisplayName("达上限后不再重试")
    void stopsAtMaxAttempts() {
        RetryPolicy p = policy(3);
        assertThat(p.canRetry(ExceptionType.DISPATCH_FAIL, 2)).isTrue();
        assertThat(p.canRetry(ExceptionType.DISPATCH_FAIL, 3)).isFalse();
        assertThat(p.canRetry(ExceptionType.DISPATCH_FAIL, 4)).isFalse();
    }

    @Test
    @DisplayName("max-attempts=0 等价于关闭重试")
    void zeroAttemptsMeansDisabled() {
        assertThat(policy(0).canRetry(ExceptionType.DISPATCH_FAIL, 0)).isFalse();
    }

    @Test
    @DisplayName("全局开关关闭时任何类型都不重试")
    void disabledPolicy() {
        RetryPolicy p = RetryPolicy.of(false, 3, 30_000, 2.0, 300_000, RetryPolicy.DEFAULT_RETRYABLE);
        assertThat(p.isEnabled()).isFalse();
        assertThat(p.canRetry(ExceptionType.DISPATCH_FAIL, 0)).isFalse();
    }

    @Test
    @DisplayName("退避按 2 倍指数增长并封顶：30s → 60s → 120s → 240s → 300s")
    void backoffGrowsAndCaps() {
        RetryPolicy p = policy(10);
        assertThat(p.backoffMs(1)).isEqualTo(30_000);
        assertThat(p.backoffMs(2)).isEqualTo(60_000);
        assertThat(p.backoffMs(3)).isEqualTo(120_000);
        assertThat(p.backoffMs(4)).isEqualTo(240_000);
        assertThat(p.backoffMs(5)).isEqualTo(300_000);
        assertThat(p.backoffMs(6)).isEqualTo(300_000);
    }

    @Test
    @DisplayName("白名单可配置：清空后全部不重试")
    void emptyRetryableSet() {
        RetryPolicy p = RetryPolicy.of(true, 3, 1000, 2.0, 5000, Collections.emptySet());
        assertThat(p.canRetry(ExceptionType.DISPATCH_FAIL, 0)).isFalse();
    }

    @Test
    @DisplayName("空白名单字符串不崩溃，等价于不重试")
    void blankTypesString() {
        RetryPolicy p = new RetryPolicy(true, 3, 1000, 2.0, 5000, "  ");
        assertThat(p.getRetryable()).isEmpty();
        assertThat(p.canRetry(ExceptionType.DISPATCH_FAIL, 0)).isFalse();
    }

    @Test
    @DisplayName("非法类型名被忽略，合法项仍然生效")
    void ignoresIllegalTypeNames() {
        RetryPolicy p = new RetryPolicy(true, 3, 1000, 2.0, 5000, "NOT_A_TYPE,dispatch_fail");
        assertThat(p.getRetryable()).containsExactly(ExceptionType.DISPATCH_FAIL);
        assertThat(p.canRetry(ExceptionType.DISPATCH_FAIL, 0)).isTrue();
    }

    @Test
    @DisplayName("乘数配成非法值（<=1）时退化成等间隔，不会算出更短退避")
    void invalidMultiplierFallsBack() {
        RetryPolicy p = RetryPolicy.of(true, 3, 30_000, 0.5, 300_000, RetryPolicy.DEFAULT_RETRYABLE);
        assertThat(p.backoffMs(1)).isEqualTo(30_000);
        assertThat(p.backoffMs(3)).isEqualTo(30_000);
    }
}
