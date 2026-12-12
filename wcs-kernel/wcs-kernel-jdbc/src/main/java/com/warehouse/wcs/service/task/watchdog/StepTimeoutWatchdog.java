package com.warehouse.wcs.service.task.watchdog;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.warehouse.wcs.entity.TaskStepEntity;
import com.warehouse.wcs.mapper.TaskStepMapper;
import com.warehouse.wcs.model.ExceptionType;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.exception.ExceptionService;
import com.warehouse.wcs.service.task.TaskPlanStorePort;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 步骤超时看门狗（P1-2）。
 *
 * <h3>为什么需要它</h3>
 * 平台此前没有任何巡检 {@code EXECUTING} 步骤的定时器：RCS 回调丢了、AGV 断网了、
 * 人工误改数据了，步骤都会停在"执行中"直到天荒地老，现场只能靠盯屏发现。
 *
 * <h3>为什么置 SUSPENDED 而不是 FAILED</h3>
 * 超时不等于失败：车可能只是慢、网络可能只是抖、回调可能只是迟到。
 * 判 FAILED 会触发失败链路（释放库位锁、走补偿），反而把一件可能还在正常进行的作业
 * 变成真的物理烂账。所以这里<b>只标记 + 告警 + 落异常单</b>，绝不自动取消：
 * <ul>
 *   <li>标记 {@code SUSPENDED} 让人一眼看到"这条卡住了"；</li>
 *   <li>落 {@code TIMEOUT} 异常单进异常中心，纳入闭环；</li>
 *   <li>不碰 {@code pendingSteps}——RCS 回调若迟到，仍能正常完成（完成的 DONE 会覆盖 SUSPENDED）。</li>
 * </ul>
 *
 * <h3>判定口径</h3>
 * 用 DB 的 {@code update_time} 而不是内存时间戳：重启后内存时间戳全丢，
 * 而 RCS 每推一次中间状态都会刷新 {@code update_time}——所以"长时间没刷新"
 * 等价于"真的没有任何进展"，正是我们要找的悬挂。
 */
@Component
public class StepTimeoutWatchdog {

    private static final Logger log = LoggerFactory.getLogger(StepTimeoutWatchdog.class);

    private final TaskStepMapper stepMapper;
    private final TaskPlanStorePort taskPlanStore;
    private final ExceptionService exceptionService;

    private volatile boolean enabled;
    private volatile int stepTimeoutMinutes;
    private volatile int scanIntervalSec;

    private ScheduledExecutorService scheduler;
    private final AtomicBoolean scanning = new AtomicBoolean(false);

    public StepTimeoutWatchdog(TaskStepMapper stepMapper,
                               TaskPlanStorePort taskPlanStore,
                               ExceptionService exceptionService,
                               @Value("${wcs.watchdog.enabled:true}") boolean enabled,
                               @Value("${wcs.watchdog.step-timeout-minutes:10}") int stepTimeoutMinutes,
                               @Value("${wcs.watchdog.scan-interval-sec:60}") int scanIntervalSec) {
        this.stepMapper = stepMapper;
        this.taskPlanStore = taskPlanStore;
        this.exceptionService = exceptionService;
        this.enabled = enabled;
        this.stepTimeoutMinutes = Math.max(1, stepTimeoutMinutes);
        this.scanIntervalSec = Math.max(10, scanIntervalSec);
    }

    @PostConstruct
    public void init() {
        log.info("步骤超时看门狗配置: enabled={}, 超时阈值={}min, 扫描间隔={}s",
                enabled, stepTimeoutMinutes, scanIntervalSec);
        if (enabled) {
            start();
        }
    }

    @PreDestroy
    public void destroy() {
        stop();
        log.info("StepTimeoutWatchdog 已关闭");
    }

    // ==================== 开关与热更新 ====================

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enable) {
        boolean was = this.enabled;
        this.enabled = enable;
        if (enable && !was) {
            start();
            log.info("步骤超时看门狗已开启");
        } else if (!enable && was) {
            stop();
            log.info("步骤超时看门狗已关闭");
        }
    }

    public int getStepTimeoutMinutes() {
        return stepTimeoutMinutes;
    }

    /** 热更新超时阈值（清单要求"阈值热加载"，改完下一轮扫描即生效） */
    public void setStepTimeoutMinutes(int minutes) {
        if (minutes <= 0) {
            return;
        }
        int old = this.stepTimeoutMinutes;
        this.stepTimeoutMinutes = minutes;
        if (old != minutes) {
            log.info("步骤超时阈值已更新: {}min → {}min", old, minutes);
        }
    }

    public int getScanIntervalSec() {
        return scanIntervalSec;
    }

    public void setScanIntervalSec(int sec) {
        if (sec <= 0) {
            return;
        }
        int v = Math.max(10, sec);
        int old = this.scanIntervalSec;
        this.scanIntervalSec = v;
        if (old != v && enabled) {
            stop();
            start();
            log.info("步骤超时扫描间隔已更新: {}s → {}s", old, v);
        }
    }

    /** 立即扫一次（运维排查用，不受 enabled 开关限制） */
    public void scanNow() {
        log.info("手动触发步骤超时巡检");
        scan();
    }

    // ==================== 内部实现 ====================

    private synchronized void start() {
        if (scheduler != null && !scheduler.isShutdown()) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "step-timeout-watchdog");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleWithFixedDelay(this::safeScan, scanIntervalSec, scanIntervalSec, TimeUnit.SECONDS);
    }

    private synchronized void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    private void safeScan() {
        try {
            if (!enabled) {
                return;
            }
            scan();
        } catch (Exception e) {
            // 巡检异常绝不能把调度线程弄死，否则看门狗自己就死了
            log.error("步骤超时巡检异常", e);
        }
    }

    private void scan() {
        if (!scanning.compareAndSet(false, true)) {
            log.debug("上一轮巡检尚未结束，跳过本轮");
            return;
        }
        try {
            LocalDateTime threshold = LocalDateTime.now().minusMinutes(stepTimeoutMinutes);
            List<TaskStepEntity> rows;
            try {
                rows = stepMapper.selectList(new LambdaQueryWrapper<TaskStepEntity>()
                        .eq(TaskStepEntity::getStatus, StepStatus.EXECUTING.name())
                        .lt(TaskStepEntity::getUpdateTime, threshold)
                        .orderByAsc(TaskStepEntity::getUpdateTime)
                        .last("LIMIT 200"));
            } catch (Exception e) {
                log.error("步骤超时巡检查询失败", e);
                return;
            }
            if (rows.isEmpty()) {
                return;
            }

            for (TaskStepEntity row : rows) {
                // SIGNAL_WAIT 自带 spec timeout + onTimeout 语义（SUSPEND/FAIL 由
                // SignalWaitManager 决定），全局静默阈值会覆盖业务声明的超时配置——跳过；
                // SIGNAL_WRITE 为同步动作不长期停留 EXECUTING，仍纳入看门狗覆盖
                if (com.warehouse.wcs.model.StepKind.SIGNAL_WAIT.name().equals(row.getStepKind())) {
                    log.debug("[看门狗] 跳过 SIGNAL_WAIT（自带超时管理）: stepId={}", row.getStepId());
                    continue;
                }
                markSuspended(row);
            }
        } finally {
            scanning.set(false);
        }
    }

    private void markSuspended(TaskStepEntity row) {
        String stepId = row.getStepId();
        long idleMinutes = row.getUpdateTime() == null
                ? stepTimeoutMinutes
                : Duration.between(row.getUpdateTime(), LocalDateTime.now()).toMinutes();
        String reason = String.format("执行超时: 已 %d 分钟无状态更新（阈值 %d 分钟），AGV指令=%s",
                Math.max(idleMinutes, stepTimeoutMinutes), stepTimeoutMinutes, row.getAgvCommandId());

        // 条件更新：只有仍是 EXECUTING 才改，天然幂等（多实例/重入都不会重复处理）
        int updated;
        try {
            updated = stepMapper.update(null, new LambdaUpdateWrapper<TaskStepEntity>()
                    .eq(TaskStepEntity::getStepId, stepId)
                    .eq(TaskStepEntity::getStatus, StepStatus.EXECUTING.name())
                    .set(TaskStepEntity::getStatus, StepStatus.SUSPENDED.name())
                    .set(TaskStepEntity::getFailReason, reason));
        } catch (Exception e) {
            log.error("[看门狗] 步骤置 SUSPENDED 失败: stepId={}", stepId, e);
            return;
        }
        if (updated <= 0) {
            return;
        }

        // 同步内存对象，否则前端与回调链路看到的还是"执行中"
        TaskStep mem = taskPlanStore.findStep(stepId);
        if (mem != null) {
            if (mem.getStatus().isExecuting()) {
                mem.setStatus(StepStatus.SUSPENDED);
                mem.setFailReason(reason);
            }
        } else {
            log.warn("[看门狗] 超时步骤不在内存计划中（历史残留，已仅改库）: stepId={}, taskNo={}",
                    stepId, row.getTaskNo());
        }

        exceptionService.report(ExceptionType.TIMEOUT, row.getTaskNo(), row.getStepNo(), stepId,
                row.getToPosition(), row.getFromPosition(), row.getToPosition(), reason);

        log.error("[看门狗] 步骤执行超时 → SUSPENDED（不自动取消，回调迟到仍可正常完成）: "
                        + "task={}, stepNo=#{}, stepId={}, cmdId={}, 静默={}分钟",
                row.getTaskNo(), row.getStepNo(), stepId, row.getAgvCommandId(), idleMinutes);
    }
}
