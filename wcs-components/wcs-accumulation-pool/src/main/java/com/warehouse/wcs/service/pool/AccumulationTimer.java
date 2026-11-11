package com.warehouse.wcs.service.pool;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 蓄单倒计时管理器（Spring Bean）
 *
 * 职责：
 *   1. 管理蓄单倒计时：新订单入池或动态追加时重置倒计时
 *   2. 倒计时结束后触发编排回调
 *   3. 支持开关控制、动态调整倒计时时长
 *
 * 线程安全：
 *   - 倒计时状态用 Atomic 变量保证并发安全
 *   - 回调通知外部编排器执行编排
 */
@Component
public class AccumulationTimer {

    private static final Logger log = LoggerFactory.getLogger(AccumulationTimer.class);

    /** 蓄单倒计时（秒），默认 60 秒。可通过 {@link #setAccumulationSeconds(int)} 热更新 */
    private volatile int accumulationSeconds;

    /** 倒计时是否启用 */
    private final AtomicBoolean enabled = new AtomicBoolean(true);

    /** 倒计时结束时间点（毫秒时间戳），0 表示未在倒计时 */
    private final AtomicLong deadlineMillis = new AtomicLong(0);

    /** 是否有新订单入池（触发重置的标志） */
    private final AtomicBoolean resetSignal = new AtomicBoolean(false);

    /** 回调：倒计时结束时调用 */
    private volatile Runnable onTimeoutCallback;

    /** 调度线程池 */
    private ScheduledExecutorService scheduler;

    public AccumulationTimer(
            @Value("${wcs.order-pool.accumulation-seconds:60}") int accumulationSeconds) {
        this.accumulationSeconds = accumulationSeconds;
        log.info("[蓄单倒计时] 初始化完成，默认倒计时={}秒", accumulationSeconds);
    }

    @PostConstruct
    public void start() {
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "accumulation-timer");
            t.setDaemon(true);
            return t;
        });
        // 每 1 秒检查一次倒计时
        scheduler.scheduleAtFixedRate(this::tick, 1, 1, TimeUnit.SECONDS);
        log.info("[蓄单倒计时] 调度器已启动");
    }

    @PreDestroy
    public void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            log.info("[蓄单倒计时] 调度器已停止");
        }
    }

    // ==================== 核心 API ====================

    /**
     * 新订单入池或动态追加时调用：重置倒计时
     */
    public void reset() {
        if (!enabled.get()) {
            return;
        }
        resetSignal.set(true);
        // 立即应用重置（避免等待下一次 tick）
        applyReset();
    }

    /**
     * 强制触发倒计时结束（手动编排用）
     */
    public void forceTimeout() {
        deadlineMillis.set(0);
        log.info("[蓄单倒计时] 手动强制触发编排");
        triggerCallback();
    }

    /**
     * 设置倒计时结束回调
     */
    public void setOnTimeoutCallback(Runnable callback) {
        this.onTimeoutCallback = callback;
    }

    /**
     * 清空倒计时，置为就绪状态（蓄单池清空后调用）
     */
    public void clear() {
        deadlineMillis.set(0);
        resetSignal.set(false);
        log.info("[蓄单倒计时] 已清空，进入就绪状态");
    }

    /**
     * 获取当前剩余秒数（向上取整：剩 19.2s 返回 20，与前端倒计时显示保持一致）
     */
    public int getRemainingSeconds() {
        long deadline = deadlineMillis.get();
        if (deadline == 0) {
            return 0;
        }
        long remainingMs = deadline - System.currentTimeMillis();
        if (remainingMs <= 0) {
            return 0;
        }
        return (int) ((remainingMs + 999) / 1000);
    }

    /**
     * 获取当前剩余毫秒数（不做秒级取整，供前端做精确倒计时）
     */
    public long getRemainingMillis() {
        long deadline = deadlineMillis.get();
        if (deadline == 0) {
            return 0;
        }
        return Math.max(0, deadline - System.currentTimeMillis());
    }

    /**
     * 获取倒计时总时长
     */
    public int getAccumulationSeconds() {
        return accumulationSeconds;
    }

    /**
     * 热更新蓄单倒计时秒数（由 SceneConfigService 在场景加载/切换/编辑时同步）
     */
    public void setAccumulationSeconds(int seconds) {
        if (seconds <= 0) return;
        int old = this.accumulationSeconds;
        this.accumulationSeconds = seconds;
        if (old != seconds) {
            log.info("[蓄单倒计时] 倒计时时长已更新: {}秒 → {}秒", old, seconds);
        }
    }

    /**
     * 是否正在倒计时中
     */
    public boolean isCounting() {
        // 用毫秒判断，避免最后不足 1 秒时被秒级取整判成"未倒计时"
        return deadlineMillis.get() > 0 && getRemainingMillis() > 0;
    }

    /**
     * 开关控制
     */
    public void setEnabled(boolean enabled) {
        this.enabled.set(enabled);
        if (!enabled) {
            deadlineMillis.set(0);
            log.info("[蓄单倒计时] 已禁用");
        } else {
            log.info("[蓄单倒计时] 已启用");
        }
    }

    public boolean isEnabled() {
        return enabled.get();
    }

    // ==================== 内部调度 ====================

    private void tick() {
        if (!enabled.get()) {
            return;
        }

        // 处理重置信号
        if (resetSignal.compareAndSet(true, false)) {
            applyReset();
            return;
        }

        // 检查倒计时是否到期
        long deadline = deadlineMillis.get();
        if (deadline == 0) {
            return; // 未在倒计时
        }

        if (System.currentTimeMillis() >= deadline) {
            // 倒计时结束
            deadlineMillis.set(0);
            log.info("[蓄单倒计时] ⏰ 倒计时结束，触发编排");
            triggerCallback();
        }
    }

    private void applyReset() {
        long newDeadline = System.currentTimeMillis() + accumulationSeconds * 1000L;
        long oldDeadline = deadlineMillis.getAndSet(newDeadline);
        if (oldDeadline == 0) {
            log.info("[蓄单倒计时] 启动倒计时，{} 秒后触发编排", accumulationSeconds);
        } else {
            log.info("[蓄单倒计时] 重置倒计时，{} 秒后触发编排", accumulationSeconds);
        }
    }

    private void triggerCallback() {
        Runnable callback = onTimeoutCallback;
        if (callback != null) {
            try {
                callback.run();
            } catch (Exception e) {
                log.error("[蓄单倒计时] 编排回调执行异常", e);
            }
        }
    }
}
