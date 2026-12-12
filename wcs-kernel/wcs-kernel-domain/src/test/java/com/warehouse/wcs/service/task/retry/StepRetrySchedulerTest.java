package com.warehouse.wcs.service.task.retry;

import com.warehouse.wcs.model.RetryPolicy;
import com.warehouse.wcs.model.TaskStep;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 重试调度器单测（P1-3）。
 *
 * <p>核心风险有三个：阻塞调用线程、同一步骤被重复重试、人工介入后被自动重试覆盖。
 *
 * <p>注意：调度器有两个重载——{@code schedule(step, long delayMs, action)} 与
 * {@code schedule(step, int attempt, action)}。这里的毫秒延迟一律写 {@code 10L}：
 * 若写裸 {@code 10}（int）会命中 attempt 重载，退避按策略算到分钟级，用例就永远等不到执行。
 */
class StepRetrySchedulerTest {

    private StepRetryScheduler scheduler;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        // 生产类是 Spring 构造器注入；单测直接给一个空注册表 provider + 测试用策略
        scheduler = new StepRetryScheduler(mock(ObjectProvider.class),
                RetryPolicy.of(true, 3, 30_000L, 2.0, 300_000, RetryPolicy.DEFAULT_RETRYABLE));
        scheduler.init();
    }

    @AfterEach
    void tearDown() {
        scheduler.destroy();
    }

    private TaskStep step(int stepNo) {
        return new TaskStep("T-001", stepNo, null, null, null,
                null, null, null, null, null, null);
    }

    @Test
    @DisplayName("到期执行一次")
    void executesAfterDelay() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        scheduler.schedule(step(1), 10L, latch::countDown);

        assertThat(latch.await(2, TimeUnit.SECONDS)).isTrue();
        assertThat(scheduler.getExecutedTotal()).isEqualTo(1);
    }

    @Test
    @DisplayName("登记不阻塞调用线程：30s 退避立即返回")
    void scheduleDoesNotBlock() {
        long start = System.currentTimeMillis();
        scheduler.schedule(step(1), 30_000L, () -> { });
        long cost = System.currentTimeMillis() - start;

        assertThat(cost).isLessThan(500);
        assertThat(scheduler.pendingCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("同一逻辑步骤重复登记只执行一次（旧登记被取消）")
    void dedupByTaskAndStepNo() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        // 旧登记延迟更长，新登记更短：若旧登记未被取消，runs 会变成 2
        scheduler.schedule(step(1), 150L, runs::incrementAndGet);
        scheduler.schedule(step(1), 50L, runs::incrementAndGet);

        long deadline = System.currentTimeMillis() + 2000;
        while (runs.get() == 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        assertThat(runs.get()).isEqualTo(1);
        Thread.sleep(300);
        assertThat(runs.get()).isEqualTo(1);
        assertThat(scheduler.getSkippedTotal()).isEqualTo(1);
    }

    @Test
    @DisplayName("不同步骤互不影响，各自执行")
    void differentStepsIndependent() throws Exception {
        CountDownLatch latch = new CountDownLatch(2);
        scheduler.schedule(step(1), 10L, latch::countDown);
        scheduler.schedule(step(2), 10L, latch::countDown);

        assertThat(latch.await(2, TimeUnit.SECONDS)).isTrue();
        assertThat(scheduler.getExecutedTotal()).isEqualTo(2);
    }

    @Test
    @DisplayName("人工介入取消后不再执行")
    void cancelPreventsExecution() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        TaskStep s = step(1);
        scheduler.schedule(s, 100L, runs::incrementAndGet);

        assertThat(scheduler.cancel(s)).isTrue();
        Thread.sleep(300);

        assertThat(runs.get()).isZero();
        assertThat(scheduler.pendingCount()).isZero();
    }

    @Test
    @DisplayName("取消失败（没有待执行的登记）返回 false，不抛异常")
    void cancelWithoutPendingReturnsFalse() {
        assertThat(scheduler.cancel(step(9))).isFalse();
        assertThat(scheduler.cancel(null)).isFalse();
    }

    @Test
    @DisplayName("重试动作抛异常不会打死调度线程，后续任务照常执行")
    void actionExceptionDoesNotKillScheduler() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        scheduler.schedule(step(1), 10L, () -> {
            throw new RuntimeException("boom");
        });
        scheduler.schedule(step(2), 30L, latch::countDown);

        assertThat(latch.await(2, TimeUnit.SECONDS)).isTrue();
        assertThat(scheduler.getExecutedTotal()).isEqualTo(2);
    }

    @Test
    @DisplayName("调度器已关闭时登记被安全忽略")
    void scheduleAfterShutdownIsSafe() {
        scheduler.destroy();
        scheduler.schedule(step(1), 10L, () -> { });
        assertThat(scheduler.pendingCount()).isZero();
    }
}
