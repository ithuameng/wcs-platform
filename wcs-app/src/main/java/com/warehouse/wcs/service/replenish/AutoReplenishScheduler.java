package com.warehouse.wcs.service.replenish;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.SequenceService;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.orchestration.TaskOrchestrator;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 自动补空架调度器 — 定时检测入库缓存区空架数量，低于阈值自动生成补空架任务。
 *
 * 触发条件：
 *   INBOUND_BUFFER 区域 HAS_RACK 数量 < replenishThreshold
 *
 * 源位选择优先级：
 *   1. OUTBOUND_BUFFER 区域 HAS_RACK（按巷道降序）
 *   2. DOCK（接驳位）区域 HAS_RACK（按巷道降序）
 *
 * 目标位：INBOUND_BUFFER 区域 FREE（按编码升序，优先用最小的空闲位）
 *
 * GUI 通过 setEnabled() 控制启停，也可通过 wcs.replenish-auto-start=true 配置启动时自动开启。
 */
@Component
public class AutoReplenishScheduler {

    private static final Logger log = LoggerFactory.getLogger(AutoReplenishScheduler.class);

    private final PositionService positionService;
    private final TaskOrchestrator taskOrchestrator;
    private final TaskPlanStore taskPlanStore;
    private final AgvTaskQueue agvTaskQueue;
    private final SequenceService sequenceService;

    private volatile int threshold;
    private volatile int intervalSec;
    private final boolean autoStart;

    private ScheduledExecutorService scheduler;
    private final AtomicBoolean enabled = new AtomicBoolean(false);

    public AutoReplenishScheduler(PositionService positionService,
                                  TaskOrchestrator taskOrchestrator,
                                  TaskPlanStore taskPlanStore,
                                  AgvTaskQueue agvTaskQueue,
                                  SequenceService sequenceService,
                                  @Value("${wcs.replenish-threshold:2}") int threshold,
                                  @Value("${wcs.replenish-interval-sec:30}") int intervalSec,
                                  @Value("${wcs.replenish-auto-start:false}") boolean autoStart) {
        this.positionService = positionService;
        this.taskOrchestrator = taskOrchestrator;
        this.taskPlanStore = taskPlanStore;
        this.agvTaskQueue = agvTaskQueue;
        this.sequenceService = sequenceService;
        this.threshold = threshold;
        this.intervalSec = intervalSec;
        this.autoStart = autoStart;
    }

    /**
     * Spring 容器初始化后，仅记录配置信息，不在此处决定启停。
     * 启停由 SceneConfigService 在加载/切换场景时通过 syncReplenishConfig() 统一控制，
     * 以避免 PostConstruct 执行顺序不确定导致的状态覆盖。
     */
    @PostConstruct
    public void init() {
        log.info("自动补空架配置: autoStart(yml)={}, threshold={}, intervalSec={}s",
                autoStart, threshold, intervalSec);
        // 注意：不再在此处调用 setEnabled(autoStart)
        // 场景配置是权威数据源，由 SceneConfigService.syncReplenishConfig() 统一管理启停
    }

    /**
     * 启停自动补空架
     * @param enable true=开启定时检测, false=关闭
     */
    public void setEnabled(boolean enable) {
        boolean wasEnabled = enabled.getAndSet(enable);
        if (enable && !wasEnabled) {
            start();
            log.info("自动补空架已开启 (阈值={}, 检测间隔={}s)", threshold, intervalSec);
        } else if (!enable && wasEnabled) {
            stop();
            log.info("自动补空架已关闭");
        }
    }

    public boolean isEnabled() {
        return enabled.get();
    }

    public int getThreshold() {
        return threshold;
    }

    /**
     * 热更新补空架阈值（由 SceneConfigService 在场景加载/切换/编辑时同步）
     */
    public void setThreshold(int threshold) {
        if (threshold < 0) return;
        int old = this.threshold;
        this.threshold = threshold;
        if (old != threshold) {
            log.info("[自动补空架] 阈值已更新: {} → {}", old, threshold);
        }
    }

    public int getIntervalSec() {
        return intervalSec;
    }

    /**
     * 热更新补空架检测间隔（由 SceneConfigService 在场景加载/切换/编辑时同步）
     */
    public void setIntervalSec(int intervalSec) {
        if (intervalSec <= 0) return;
        int old = this.intervalSec;
        this.intervalSec = intervalSec;
        if (old != intervalSec) {
            // 重启调度器以应用新间隔
            if (enabled.get()) {
                stop();
                start();
            }
            log.info("[自动补空架] 检测间隔已更新: {}s → {}s", old, intervalSec);
        }
    }

    // ==================== 内部实现 ====================

    private synchronized void start() {
        if (scheduler != null && !scheduler.isShutdown()) {
            return; // 已在运行
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "auto-replenish");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleWithFixedDelay(this::checkAndReplenish,
                intervalSec, intervalSec, TimeUnit.SECONDS);
    }

    private synchronized void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    /**
     * Spring 容器关闭时优雅停止定时检测。
     */
    @PreDestroy
    public void destroy() {
        stop();
        log.info("AutoReplenishScheduler 已关闭");
    }

    /**
     * 核心检测逻辑：每次定时触发执行一次
     */
    private void checkAndReplenish() {
        try {
            if (!enabled.get()) return;

            // 1. 统计入库缓存区空架数量（HAS_RACK + 未锁定）
            int hasRackCount = positionService.countByZoneAndState(ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK);
            log.debug("[自动补空架] 入库缓存区空架数={}, 阈值={}", hasRackCount, threshold);

            if (hasRackCount >= threshold) {
                return; // 足够，无需补架
            }

            // 2. 防止重复下发：已有补空架任务执行中，且覆盖了当前缺口
            int inFlight = taskPlanStore.countReplenishInFlight();
            int shortage = threshold - hasRackCount;
            if (inFlight >= shortage) {
                log.debug("[自动补空架] 跳过——已有{}个补空架任务执行中，缺口{}，预计到达后即满足阈值",
                        inFlight, shortage);
                return;
            }

            // 3. 生成任务单号: AUTO-REPLEN-yyMMdd + DB自增序号(6位)
            int seq = (int) sequenceService.nextSeqAutoNum();
            String dateStr = new SimpleDateFormat("yyMMdd").format(new Date());
            String taskNo = "AUTO-" + dateStr + StringUtils.leftPad(String.valueOf(seq), 6, '0');

            // 3. 找源位：优先 OUTBOUND_BUFFER HAS_RACK（巷道降序），其次 DOCK HAS_RACK（巷道降序）
            Position source = positionService.findAndLockByCodeDescending(
                    ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK, taskNo, Collections.emptySet());
            String sourceType = "出库缓存区";

            if (source == null) {
                source = positionService.findAndLockByCodeDescending(
                        ZoneType.DOCK, PositionState.HAS_RACK, taskNo, Collections.emptySet());
                sourceType = "接驳位";
            }

            if (source == null) {
                // 统计源区空架总数和被任务锁定的数量，便于排查
                int obTotal = positionService.countByZoneAndState(ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK);
                int dockTotal = positionService.countByZoneAndState(ZoneType.DOCK, PositionState.HAS_RACK);

                int obLocked = positionService.countLockedByZoneAndState(ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK);
                int dockLocked = positionService.countLockedByZoneAndState(ZoneType.DOCK, PositionState.HAS_RACK);

                // 统计正在执行的任务数
                int activePlanCount = taskPlanStore.countActivePlans();

                log.warn("[自动补空架] 无可用空架来源! "
                                + "入库缓存区缺 {} 个空架 (当前{}HAS_RACK, 阈值{}) "
                                + "| 出库缓存区: 共{}个HAS_RACK, 被任务锁定{}个, 可用{}个 "
                                + "| 接驳位: 共{}个HAS_RACK, 被任务锁定{}个, 可用{}个 "
                                + "| 当前执行中任务: {}个",
                        threshold - hasRackCount, hasRackCount, threshold,
                        obTotal, obLocked, Math.max(0, obTotal - obLocked),
                        dockTotal, dockLocked, Math.max(0, dockTotal - dockLocked),
                        activePlanCount);
                return;
            }

            // 4. 找目标位：INBOUND_BUFFER FREE（编码升序，最小空闲位先填）
            Position target = positionService.findAndLockByCodeAscending(
                    ZoneType.INBOUND_BUFFER, PositionState.FREE, taskNo, Collections.emptySet());

            if (target == null) {
                // 回滚源位锁
                positionService.unlockPosition(source.getPositionCode(), PositionState.HAS_RACK, taskNo);
                log.warn("[自动补空架] 入库缓存区无 FREE 位置可用，已回滚源位锁: {}", source.getPositionCode());
                return;
            }

            log.info("[自动补空架] 来源={}({}), 目标={}(入库缓存区), taskNo={}",
                    source.getPositionCode(), sourceType, target.getPositionCode(), taskNo);

            // 5. 编排任务
            // 注意：buildReplenishPlan 内部会再次尝试锁定源位/目标位（可重入），
            // 但我们在上面已经通过 CAS 锁定了，此时状态为 LOCKED。
            // buildWithStrategies 的 tryLockSourceTarget 调用 lockPosition，
            // lockPosition 调用 pos.casLock(expectedState, taskId)，
            // 但此时 pos.getState() 已经是 LOCKED（我们刚锁的），不是 expectedState。
            // 需要先回滚外层锁，让 buildReplenishPlan 内部自己去锁。
            // 或者直接构造步骤不经过 buildReplenishPlan。
            //
            // 方案：先解锁，再走正常的 buildReplenishPlan 流程。
            // buildReplenishPlan 会自己做 CAS 锁定。
            String sourceCode = source.getPositionCode();
            String targetCode = target.getPositionCode();

            positionService.unlockPosition(sourceCode, PositionState.HAS_RACK, taskNo);
            positionService.unlockPosition(targetCode, PositionState.FREE, taskNo);

            TaskPlan plan = taskOrchestrator.buildReplenishPlan(taskNo, sourceCode, targetCode);

            if (plan == null) {
                log.warn("[自动补空架] 任务编排失败: {} ({} → {})", taskNo, sourceCode, targetCode);
                return;
            }

            plan.setSource(TaskSource.SYSTEM);
            if (!taskPlanStore.savePlan(plan)) {
                // 持久化失败：buildReplenishPlan 内部已通过 CAS 锁定源/目标位，
                // 必须回滚仓位锁，避免库位长期被本任务占用（与下方 submit 异常分支保持一致）。
                log.warn("[自动补空架] 任务持久化失败，已回滚仓位锁: {}", taskNo);
                positionService.rollbackPositionsByTaskNo(taskNo);
                return;
            }

            // 6. 提交第一步到 AGV 队列
            try {
                TaskStep firstStep = plan.getAllSteps().get(0);
                agvTaskQueue.submit(firstStep.getStepType(), firstStep);
            } catch (Exception e) {
                log.error("[自动补空架] 提交AGV队列失败，回滚任务: {}", taskNo, e);
                taskPlanStore.cancelPlan(taskNo);
                positionService.rollbackPositionsByTaskNo(taskNo);
                return;
            }

            System.out.println("[自动补空架] 已下发: " + taskNo + " (" + sourceType
                    + " " + sourceCode + " → 入库缓存区 " + targetCode + ")");

        } catch (Exception e) {
            log.error("[自动补空架] 检测异常", e);
        }
    }
}
