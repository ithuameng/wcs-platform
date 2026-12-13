package com.warehouse.wcs.plc.core;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 连接退避策略单测（P4-1）。
 *
 * <p>现场语义：设备离线后不能在每次轮询（500ms）都发起 TCP 连接，
 * 但也不能退避太久导致网络恢复后迟迟连不上。故前 2 次保持 200ms 快速重试，之后指数拉长到 1s 封顶。
 */
class ConnectionBackoffTest {

    private static final String DEV = "plc-01";

    @Test
    @DisplayName("前两次失败按首次延迟退避（200ms），保证网络抖动后秒级恢复")
    void firstTwoFailuresUseFirstDelay() {
        ConnectionBackoff backoff = new ConnectionBackoff(200, 1000);

        assertThat(backoff.onFailure(DEV, "connect timeout", 1000L)).isEqualTo(200);
        assertThat(backoff.failStreak(DEV)).isEqualTo(1);
        assertThat(backoff.nextConnectAt(DEV)).isEqualTo(1200L);

        assertThat(backoff.onFailure(DEV, "connect timeout", 2000L)).isEqualTo(200);
        assertThat(backoff.failStreak(DEV)).isEqualTo(2);
        assertThat(backoff.nextConnectAt(DEV)).isEqualTo(2200L);
    }

    @Test
    @DisplayName("第三次起指数拉长，并在 maxDelayMs 封顶")
    void exponentialBackoffCappedAtMax() {
        ConnectionBackoff backoff = new ConnectionBackoff(200, 1000);

        backoff.onFailure(DEV, "e", 0L);
        backoff.onFailure(DEV, "e", 0L);
        assertThat(backoff.onFailure(DEV, "e", 0L)).isEqualTo(400);   // 第 3 次
        assertThat(backoff.onFailure(DEV, "e", 0L)).isEqualTo(800);   // 第 4 次
        assertThat(backoff.onFailure(DEV, "e", 0L)).isEqualTo(1000);  // 第 5 次：1600 封顶到 1000
        assertThat(backoff.onFailure(DEV, "e", 0L)).isEqualTo(1000);  // 之后恒定封顶
    }

    @Test
    @DisplayName("退避窗口内 isBlocked=true，窗口外=false")
    void blockedOnlyWithinWindow() {
        ConnectionBackoff backoff = new ConnectionBackoff(200, 1000);
        backoff.onFailure(DEV, "e", 10_000L); // 下次允许 10_200

        assertThat(backoff.isBlocked(DEV, 10_000L)).isTrue();
        assertThat(backoff.isBlocked(DEV, 10_199L)).isTrue();
        assertThat(backoff.remainingMs(DEV, 10_000L)).isEqualTo(200);
        assertThat(backoff.remainingMs(DEV, 10_150L)).isEqualTo(50);
        assertThat(backoff.isBlocked(DEV, 10_200L)).isFalse();
        assertThat(backoff.remainingMs(DEV, 10_500L)).isZero();
    }

    @Test
    @DisplayName("连接成功清空全部退避状态，下次可立即连接")
    void successClearsState() {
        ConnectionBackoff backoff = new ConnectionBackoff(200, 1000);
        backoff.onFailure(DEV, "e", 0L);
        backoff.onFailure(DEV, "e", 0L);
        backoff.onFailure(DEV, "e", 0L);

        backoff.onSuccess(DEV);

        assertThat(backoff.failStreak(DEV)).isZero();
        assertThat(backoff.isBlocked(DEV, 0L)).isFalse();
        assertThat(backoff.nextConnectAt(DEV)).isZero();
        assertThat(backoff.lastError(DEV)).isNull();
    }

    @Test
    @DisplayName("按设备隔离：一台设备连续失败不影响另一台立即重连")
    void isolatedPerDevice() {
        ConnectionBackoff backoff = new ConnectionBackoff(200, 1000);
        for (int i = 0; i < 5; i++) {
            backoff.onFailure(DEV, "e", 0L);
        }

        assertThat(backoff.isBlocked(DEV, 0L)).isTrue();
        assertThat(backoff.isBlocked("plc-02", 0L)).isFalse();
        assertThat(backoff.failStreak("plc-02")).isZero();
    }

    @Test
    @DisplayName("失败原因可查，供报错信息展示")
    void lastErrorExposed() {
        ConnectionBackoff backoff = new ConnectionBackoff(200, 1000);
        backoff.onFailure(DEV, "Connection refused: /192.168.1.10:502", 0L);

        assertThat(backoff.lastError(DEV)).contains("192.168.1.10:502");
    }

    @Test
    @DisplayName("上限配置低于首次延迟时自动抬到首次延迟，避免退避越退越快")
    void maxDelayNotBelowFirstDelay() {
        ConnectionBackoff backoff = new ConnectionBackoff(200, 50);
        backoff.onFailure(DEV, "e", 0L);
        backoff.onFailure(DEV, "e", 0L);
        // maxDelay 被抬到 200，指数拉长后也不会小于 200
        assertThat(backoff.onFailure(DEV, "e", 0L)).isGreaterThanOrEqualTo(200);
        assertThat(backoff.onFailure(DEV, "e", 0L)).isGreaterThanOrEqualTo(200);
    }
}
