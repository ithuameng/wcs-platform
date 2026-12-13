package com.warehouse.wcs.service.task.retry;

import com.warehouse.wcs.kernel.concurrent.WcsThreadFactory;
import com.warehouse.wcs.kernel.metrics.WcsKernelMetrics;
import com.warehouse.wcs.model.ExceptionType;
import com.warehouse.wcs.model.RetryPolicy;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.task.step.StepKindDescriptor;
import com.warehouse.wcs.service.task.step.StepKindRegistry;
import com.warehouse.wcs.service.task.step.StepRetrySpec;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 步骤自动重试调度器（P1-3）。
 *
 * <h3>为什么要独立调度器而不是 sleep</h3>
 * 退避动辄 30s，失败处理发生在 RCS 回调线程/轮询线程里，
 * 任何 {@code Thread.sleep} 都会把回调线程钉死——一条任务的重试会拖停整个回调入口。
 * 这里用单独调度线程池，失败处理只做"登记"，立即返回。
 *
 * <h3>为什么按 taskNo#stepNo 去重</h3>
 * 同一逻辑步骤重试时会换新的 {@code stepId}（{@code retryFailedStep} 里生成），
 * 用 stepId 做 key 会让旧 key 残留、新 key 重复登记。按"任务+步序"去重才是逻辑身份。
 * 重复登记时取消旧的，保证一个步骤同时只有一个待触发的重试。
 *
 * <h3>重启后会怎样</h3>
 * 待重试任务只在内存，重启即丢；但此时步骤已落库为 {@code FAILED}，
 * 异常单仍在，人工可在异常中心处置——不会出现"任务凭空消失"。
 */
@Component
public class StepRetryScheduler {

    private static final Logger log = LoggerFactory.getLogger(StepRetryScheduler.class);

    private final Map<String, ScheduledFuture<?>> pending = new ConcurrentHashMap<>();
    private final AtomicInteger scheduledTotal = new AtomicInteger(0);
    private final AtomicInteger executedTotal = new AtomicInteger(0);
    private final AtomicInteger skippedTotal = new AtomicInteger(0);

    /** 步骤种类注册表（声明式重试策略来源）；惰性获取避免启动期潜在环依赖 */
    private final ObjectProvider<StepKindRegistry> registryProvider;
    /** 全局重试策略：步骤种类未声明的字段以此兜底 */
    private final RetryPolicy retryPolicy;

    private ScheduledExecutorService scheduler;

    /** 指标门面：宿主未引入 micrometer 时为空实现 */
    private WcsKernelMetrics metrics = WcsKernelMetrics.noop();

    @Autowired(required = false)
    void setMetrics(WcsKernelMetrics metrics) {
        if (metrics != null) {
            this.metrics = metrics;
        }
    }

    public StepRetryScheduler(ObjectProvider<StepKindRegistry> registryProvider, RetryPolicy retryPolicy) {
        this.registryProvider = registryProvider;
        this.retryPolicy = retryPolicy;
    }

    @PostConstruct
    public void init() {
        scheduler = Executors.newScheduledThreadPool(2, WcsThreadFactory.named("step-retry-scheduler"));
        log.info("[自动重试] 调度器已启动（2 线程）");
    }

    @PreDestroy
    public void destroy() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
        pending.clear();
        log.info("[自动重试] 调度器已关闭，未执行的重试已取消 {} 个", pending.size());
    }

    /**
     * 登记一次延迟重试。
     *
     * @param step    待重试步骤（调用时状态应为 FAILED）
     * @param delayMs 延迟毫秒
     * @param action  到期后执行的动作（通常为 {@code retryFailedStep(step)}）
     */
    public void schedule(TaskStep step, long delayMs, Runnable action) {
        if (step == null || action == null) {
            return;
        }
        if (scheduler == null || scheduler.isShutdown()) {
            log.warn("[自动重试] 调度器未启动，放弃登记: taskNo={}, stepNo=#{}", step.getTaskNo(), step.getStepNo());
            return;
        }
        String key = key(step);
        // 取消同一逻辑步骤的旧登记，避免重复重试
        ScheduledFuture<?> old = pending.remove(key);
        if (old != null && !old.isDone()) {
            old.cancel(false);
            // 被新登记取代的旧登记同样计入"跳过"，便于运维判断去重是否在生效
            skippedTotal.incrementAndGet();
            log.warn("[自动重试] 已取消同步骤的旧重试登记: {}", key);
        }
        long safeDelay = Math.max(0, delayMs);
        ScheduledFuture<?> future = scheduler.schedule(() -> {
            pending.remove(key);
            try {
                executedTotal.incrementAndGet();
                metrics.count("wcs.retry.executed");
                action.run();
            } catch (Exception e) {
                // 重试动作本身异常不能弄死调度线程
                log.error("[自动重试] 执行失败: {}", key, e);
            }
        }, safeDelay, TimeUnit.MILLISECONDS);

        pending.put(key, future);
        scheduledTotal.incrementAndGet();
        metrics.count("wcs.retry.scheduled");
        log.warn("[自动重试] 已登记: taskNo={}, stepNo=#{}, {}ms 后执行（第 {} 次）",
                step.getTaskNo(), step.getStepNo(), safeDelay, step.getRetryCount());
    }

    /** 取消某步骤待触发的重试（人工介入后应取消，避免自动重跑覆盖人工处置） */
    public boolean cancel(TaskStep step) {
        if (step == null) {
            return false;
        }
        ScheduledFuture<?> future = pending.remove(key(step));
        if (future != null && !future.isDone()) {
            future.cancel(false);
            skippedTotal.incrementAndGet();
            log.info("[自动重试] 已取消: {}", key(step));
            return true;
        }
        return false;
    }

    // ==================== 声明式重试策略（StepKindDescriptor.retrySpec） ====================

    /** 取步骤所属种类的声明式重试策略；未注册/未声明时返回 {@link StepRetrySpec#INHERIT} */
    public StepRetrySpec specOf(TaskStep step) {
        if (step == null || step.getKind() == null) {
            return StepRetrySpec.INHERIT;
        }
        StepKindRegistry registry = registryProvider.getIfAvailable();
        if (registry == null) {
            return StepRetrySpec.INHERIT;
        }
        StepKindDescriptor descriptor = registry.descriptor(step.getKind());
        StepRetrySpec spec = descriptor == null ? null : descriptor.retrySpec();
        return spec == null ? StepRetrySpec.INHERIT : spec;
    }

    /** 该步骤此次失败是否允许自动重试（全局总开关 + 种类声明 + 类型白名单） */
    public boolean retryable(TaskStep step, ExceptionType type) {
        if (!retryPolicy.isEnabled() || type == null) {
            return false;
        }
        if (type.isManualOnly() || type.isCompensationRelated()) {
            return false;
        }
        StepRetrySpec spec = specOf(step);
        if (Boolean.FALSE.equals(spec.getEnabled())) {
            return false;
        }
        Set<ExceptionType> allowed = spec.getRetryableTypes() != null
                ? spec.getRetryableTypes() : retryPolicy.getRetryable();
        return allowed.contains(type);
    }

    /** 该步骤允许的最大重试次数（种类声明优先，缺省继承全局） */
    public int maxAttempts(TaskStep step) {
        Integer declared = specOf(step).getMaxAttempts();
        return declared != null ? Math.max(0, declared) : retryPolicy.getMaxAttempts();
    }

    /**
     * 第 {@code attempt} 次重试（从 1 开始）的退避时长。
     * 退避基准/倍数/上限逐项取"种类声明优先、全局兜底"。
     */
    public long delayMs(TaskStep step, int attempt) {
        StepRetrySpec spec = specOf(step);
        long base = spec.getBackoffBaseMs() != null
                ? Math.max(0, spec.getBackoffBaseMs()) : retryPolicy.getBackoffBaseMs();
        double multiplier = spec.getMultiplier() != null
                ? Math.max(1.0, spec.getMultiplier()) : retryPolicy.getMultiplier();
        long cap = spec.getMaxBackoffMs() != null ? spec.getMaxBackoffMs() : retryPolicy.getMaxBackoffMs();
        cap = Math.max(base, cap);
        if (attempt <= 1) {
            return Math.min(base, cap);
        }
        long delay = (long) (base * Math.pow(multiplier, attempt - 1));
        if (delay <= 0) {
            delay = base;
        }
        return Math.min(delay, cap);
    }

    /** 声明式登记：延迟按步骤种类的重试策略计算后登记 */
    public void schedule(TaskStep step, int attempt, Runnable action) {
        schedule(step, delayMs(step, attempt), action);
    }

    /** 当前待触发的重试数（运维展示） */
    public int pendingCount() {
        return pending.size();
    }

    public int getScheduledTotal() {
        return scheduledTotal.get();
    }

    public int getExecutedTotal() {
        return executedTotal.get();
    }

    public int getSkippedTotal() {
        return skippedTotal.get();
    }

    private String key(TaskStep step) {
        return step.getTaskNo() + "#" + step.getStepNo();
    }
}
