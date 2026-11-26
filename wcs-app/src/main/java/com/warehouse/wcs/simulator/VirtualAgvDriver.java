package com.warehouse.wcs.simulator;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.spi.AgvDriver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 虚拟 AGV 驱动：仿真环境中替代真实 RCS/AGV，在内存中模拟 AGV 全生命周期。
 *
 * <h3>状态机</h3>
 * <pre>
 *   dispatchTask() → status=0(init)
 *     → delay 200ms → status=1(已分解)
 *     → delay 200ms → status=2(已派发)
 *     → delay 300ms → status=3(任务中) + loadCompleted=3 (模拟取货完成)
 *     → delay = travelTime → status=4(已完成) → 回调完成清理
 * </pre>
 *
 * <h3>倍速控制</h3>
 * 通过 speedMultiplier 统一缩放所有延迟时间。1x=正常速度，64x=极速。
 *
 * <h3>架构说明</h3>
 * 使用 @Lazy 注入 StepExecutor 打破循环依赖（StepExecutor → AgvDriver → VirtualAgvDriver → StepExecutor）。
 *
 * <p>本类不再标 {@code @Primary}——由 {@code RcsDriverDispatcher} 按实例 adapter 分发；
 * {@link #adapter()} 沿用 {@code legacy}，仿真即"透明替换" legacy 协议，
 * 因此仿真环境无需改动「RCS 配置」页里存量实例的 adapter 值。</p>
 */
@Component
@ConditionalOnProperty(prefix = "wcs.simulation", name = "enabled", havingValue = "true")
public class VirtualAgvDriver implements AgvDriver {

    private static final Logger log = LoggerFactory.getLogger(VirtualAgvDriver.class);

    private final StepExecutor stepExecutor;
    private final SimulationConfig config;
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(4,
            r -> new Thread(r, "virtual-agv-" + new AtomicInteger().incrementAndGet()));

    /** 倍速因子：1.0 = 正常速度，64.0 = 64倍速 */
    private volatile double speedMultiplier = 1.0;
    private final Object speedLock = new Object();

    /** 虚拟 AGV 任务状态（key=batchNumber） */
    private final ConcurrentHashMap<String, VirtualTask> tasks = new ConcurrentHashMap<>();

    /** 活跃 AGV 数量 */
    private final AtomicInteger activeAgvCount = new AtomicInteger(0);

    /** 已完成的虚拟任务数量 */
    private final AtomicInteger completedCount = new AtomicInteger(0);

    /** 是否启用故障注入 */
    private volatile boolean faultInjectEnabled = false;

    public VirtualAgvDriver(@Lazy StepExecutor stepExecutor, SimulationConfig config) {
        this.stepExecutor = stepExecutor;
        this.config = config;
        // 使用 application-simulator.yml 中的 wcs.simulation.speed-multiplier / fault-inject 作为初始值，
        // 页面上的倍速控制随后可通过接口覆盖
        double initSpeed = config.getSpeedMultiplier();
        this.speedMultiplier = initSpeed > 0 ? initSpeed : 1.0;
        this.faultInjectEnabled = config.isFaultInject();
        log.info("[VirtualAgvDriver] 虚拟AGV驱动已初始化: speedMultiplier={}x, faultInject={}",
                this.speedMultiplier, this.faultInjectEnabled);
    }

    /** 仿真驱动沿用 legacy 协议标识，透明接替真实 RCS 实例的 adapter 值。 */
    @Override
    public String adapter() {
        return com.warehouse.wcs.agv.RcsDriverDispatcher.DEFAULT_ADAPTER;
    }

    @Override
    public String dispatchTask(String requestData) {
        try {
            JSONObject req = JSONUtil.parseObj(requestData);
            String batchNumber = req.getStr("batchNumber");
            String sourceCode = req.getStr("sourceCode", "UNKNOWN");
            String targetCode = req.getStr("targetCode", "UNKNOWN");
            String robotId = req.getStr("robotId", "VIRTUAL-AGV");

            VirtualTask task = new VirtualTask(batchNumber, sourceCode, targetCode, robotId);
            tasks.put(batchNumber, task);
            activeAgvCount.incrementAndGet();

            log.info("[VirtualAgvDriver] 接收虚拟任务: batchNumber={}, {}→{}, robot={}", batchNumber, sourceCode, targetCode, robotId);

            scheduleStateAdvance(task, 0);

            return "{\"code\":0,\"msg\":\"virtual dispatch success\"}";
        } catch (Exception e) {
            log.error("[VirtualAgvDriver] 解析任务请求失败: {}", e.getMessage(), e);
            throw new RuntimeException("虚拟AGV下发失败: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean cancelTask(String batchNumber) {
        VirtualTask task = tasks.remove(batchNumber);
        if (task != null) {
            if (task.future != null) {
                task.future.cancel(false);
            }
            activeAgvCount.decrementAndGet();
            log.info("[VirtualAgvDriver] 取消虚拟任务: batchNumber={}", batchNumber);

            stepExecutor.handleRcsCallback(batchNumber, 5, null);
            return true;
        }
        return false;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    // ========== 倍速控制 ==========

    public double getSpeedMultiplier() {
        return speedMultiplier;
    }

    public void setSpeedMultiplier(double factor) {
        if (factor <= 0) factor = 1.0;
        synchronized (speedLock) {
            speedMultiplier = factor;
        }
        log.info("[VirtualAgvDriver] 倍速设置为: {}x", factor);
    }

    // ========== 故障注入 ==========

    public void setFaultInjectEnabled(boolean enabled) {
        this.faultInjectEnabled = enabled;
        log.info("[VirtualAgvDriver] 故障注入: {}", enabled ? "启用" : "禁用");
    }

    public boolean isFaultInjectEnabled() {
        return faultInjectEnabled;
    }

    // ========== 统计 ==========

    public int getActiveAgvCount() {
        return activeAgvCount.get();
    }

    public int getCompletedCount() {
        return completedCount.get();
    }

    public int getPendingTaskCount() {
        return tasks.size();
    }

    // ========== 内部状态机 ==========

    /**
     * 计算模拟移动时间（毫秒）。
     * 基于巷道距离：不同巷道间 3000-5000ms，同巷道 1000-2000ms。
     */
    private long computeTravelTime(String sourceCode, String targetCode) {
        String srcAisle = extractAisle(sourceCode);
        String tgtAisle = extractAisle(targetCode);

        long baseMs;
        if (srcAisle != null && tgtAisle != null) {
            if (srcAisle.equals(tgtAisle)) {
                baseMs = 1500 + ThreadLocalRandom.current().nextInt(500);
            } else {
                int dist = Math.abs(srcAisle.charAt(0) - tgtAisle.charAt(0));
                baseMs = 2000 + dist * 500L + ThreadLocalRandom.current().nextInt(1000);
            }
        } else {
            baseMs = 3000 + ThreadLocalRandom.current().nextInt(2000);
        }
        return baseMs;
    }

    private String extractAisle(String code) {
        if (code == null || code.isEmpty()) return null;
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            if (c >= 'A' && c <= 'Z') return String.valueOf(c);
        }
        return null;
    }

    private long applySpeed(long baseMs) {
        double speed;
        synchronized (speedLock) {
            speed = speedMultiplier;
        }
        return Math.max(10, (long) (baseMs / speed));
    }

    private void scheduleStateAdvance(VirtualTask task, int currentStatus) {
        long delay;
        int nextStatus;

        switch (currentStatus) {
            case 0: delay = applySpeed(200);  nextStatus = 1; break;
            case 1: delay = applySpeed(200);  nextStatus = 2; break;
            case 2: delay = applySpeed(300);  nextStatus = 3; break;
            case 3: delay = applySpeed(computeTravelTime(task.sourceCode, task.targetCode)); nextStatus = 4; break;
            case 4: onTaskCompleted(task); return;
            default: return;
        }

        // 故障注入：随机延迟（20% 概率，额外延迟 3-8s）
        if (faultInjectEnabled && ThreadLocalRandom.current().nextDouble() < 0.2) {
            long extraDelay = applySpeed(3000 + ThreadLocalRandom.current().nextInt(5000));
            log.warn("[VirtualAgvDriver] 故障注入: 延迟 +{}ms, batchNumber={}", extraDelay, task.batchNumber);
            delay += extraDelay;
        }

        ScheduledFuture<?> future = scheduler.schedule(() -> {
            // 故障注入：随机模拟 AGV 异常（80% 概率，任务推进到完成态时触发）。
            // 异常分两类，与 WCS 补偿框架语义对齐：
            //   · 60% 可恢复离线（status=6）：WCS 标记 FAILED 进入恢复队列等待 RCS 自愈，
            //     延迟后 AGV 恢复并发 status=4 继续配送（真实场景中 RCS 会自己恢复）；
            //   · 20% 明确失败（status=5）：RCS 不会恢复，WCS 补偿框架接管——
            //     AUTO 模式自动下发反向搬运 / MANUAL 模式落异常单等人工。
            if (faultInjectEnabled && nextStatus == 4 && ThreadLocalRandom.current().nextDouble() < 0.8) {
                double r = ThreadLocalRandom.current().nextDouble();
                if (r < config.getFaultRecoverableRatio()) {
                    // 可恢复离线：先报异常，随后"自愈"继续把货送到
                    log.warn("[VirtualAgvDriver] 故障注入: AGV离线(可恢复), batchNumber={} 标记为异常", task.batchNumber);
                    stepExecutor.handleRcsCallback(task.batchNumber, 6, null);
                    long recoverDelay = applySpeed(8000 + ThreadLocalRandom.current().nextInt(8000));
                    scheduler.schedule(() -> {
                        log.warn("[VirtualAgvDriver] 故障注入: AGV恢复, 继续配送 batchNumber={}", task.batchNumber);
                        stepExecutor.handleRcsCallback(task.batchNumber, 4, null);
                        onTaskCompleted(task);
                    }, recoverDelay, TimeUnit.MILLISECONDS);
                } else {
                    // 明确失败：车辆故障不可恢复，任务取消，由 WCS 补偿接管
                    log.warn("[VirtualAgvDriver] 故障注入: AGV故障(不可恢复), batchNumber={} 明确失败", task.batchNumber);
                    stepExecutor.handleRcsCallback(task.batchNumber, 5, null);
                    tasks.remove(task.batchNumber);
                    activeAgvCount.decrementAndGet();
                }
                return;
            }

            task.status = nextStatus;
            log.debug("[VirtualAgvDriver] 虚拟任务状态推进: batchNumber={}, status={}", task.batchNumber, nextStatus);

            if (nextStatus == 3) {
                stepExecutor.handleRcsCallback(task.batchNumber, 3, 3);
            } else if (nextStatus == 4) {
                stepExecutor.handleRcsCallback(task.batchNumber, 4, null);
                onTaskCompleted(task);
                return;
            } else {
                stepExecutor.handleRcsCallback(task.batchNumber, nextStatus, null);
            }

            scheduleStateAdvance(task, nextStatus);
        }, delay, TimeUnit.MILLISECONDS);

        task.future = future;
    }

    private void onTaskCompleted(VirtualTask task) {
        tasks.remove(task.batchNumber);
        activeAgvCount.decrementAndGet();
        completedCount.incrementAndGet();
        log.info("[VirtualAgvDriver] 虚拟任务完成: batchNumber={}, agv={}, 累计完成={}",
                task.batchNumber, task.robotId, completedCount.get());
    }

    @PreDestroy
    public void shutdown() {
        log.info("[VirtualAgvDriver] 关闭虚拟AGV驱动...");
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    // ========== 内部类 ==========

    private static class VirtualTask {
        final String batchNumber;
        final String sourceCode;
        final String targetCode;
        final String robotId;
        volatile int status = 0;
        volatile ScheduledFuture<?> future;

        VirtualTask(String batchNumber, String sourceCode, String targetCode, String robotId) {
            this.batchNumber = batchNumber;
            this.sourceCode = sourceCode;
            this.targetCode = targetCode;
            this.robotId = robotId;
        }
    }
}
