package com.warehouse.wcs.service.pool;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 蓄单倒计时管理器测试。
 *
 * 注意：仅测试核心 API，不调用 {@code @PostConstruct start()}，避免启动后台调度线程，
 * 保证测试确定性（触发逻辑通过 forceTimeout 直接验证）。
 */
class AccumulationTimerTest {

    @Test
    @DisplayName("reset 启动倒计时：进入计时中且剩余秒数接近总时长")
    void reset_startsCountdown() {
        AccumulationTimer timer = new AccumulationTimer(60);
        timer.reset();

        assertThat(timer.isCounting()).isTrue();
        assertThat(timer.getRemainingSeconds()).isBetween(58, 60);
    }

    @Test
    @DisplayName("forceTimeout 立即触发编排回调，并结束计时")
    void forceTimeout_triggersCallback() {
        AccumulationTimer timer = new AccumulationTimer(60);
        AtomicInteger fired = new AtomicInteger(0);
        timer.setOnTimeoutCallback(fired::incrementAndGet);

        timer.reset();
        timer.forceTimeout();

        assertThat(fired.get()).isEqualTo(1);
        assertThat(timer.isCounting()).isFalse();
        assertThat(timer.getRemainingSeconds()).isEqualTo(0);
    }

    @Test
    @DisplayName("clear 清空倒计时进入就绪状态")
    void clear_resetsToReady() {
        AccumulationTimer timer = new AccumulationTimer(60);
        timer.reset();
        timer.clear();

        assertThat(timer.isCounting()).isFalse();
        assertThat(timer.getRemainingSeconds()).isEqualTo(0);
    }

    @Test
    @DisplayName("禁用后 reset 不启动倒计时")
    void disabled_resetDoesNothing() {
        AccumulationTimer timer = new AccumulationTimer(60);
        timer.setEnabled(false);
        timer.reset();

        assertThat(timer.isCounting()).isFalse();
    }

    @Test
    @DisplayName("热更新倒计时时长后 reset 生效")
    void setAccumulationSeconds_hotUpdate() {
        AccumulationTimer timer = new AccumulationTimer(60);
        timer.setAccumulationSeconds(10);
        timer.reset();

        assertThat(timer.getAccumulationSeconds()).isEqualTo(10);
        assertThat(timer.getRemainingSeconds()).isBetween(8, 10);
    }

    @Test
    @DisplayName("回调抛异常不影响计时器（吞掉异常）")
    void callbackException_swallowed() {
        AccumulationTimer timer = new AccumulationTimer(60);
        timer.setOnTimeoutCallback(() -> { throw new RuntimeException("boom"); });
        timer.reset();

        // 不应抛出
        timer.forceTimeout();
        assertThat(timer.isCounting()).isFalse();
    }
}
