package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.PooledOrder;
import com.warehouse.wcs.model.PooledOrder.OrderStatus;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.pool.OrderPoolService;
import com.warehouse.wcs.service.pool.AccumulationTimer;
import com.warehouse.wcs.service.pool.ActiveChannelManager;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.spi.AisleTaskCompletionCallback;
import com.warehouse.wcs.spi.OrderAddedListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 蓄单池编排调度器（Spring Bean）—— 事件驱动状态机
 *
 * <h3>调度策略</h3>
 * <ol>
 *   <li>蓄单倒计时结束后，选订单数最多的巷道（热力巷道优先）作为 currentAisle</li>
 *   <li>编排 currentAisle 内所有订单：成功 → 加入活跃任务集合；失败 → 回滚重试</li>
 *   <li>编排失败不切换巷道，持续重试同巷道的其他订单或该订单本身</li>
 *   <li>currentAisle 所有订单编排成功后进入等待，直到所有任务执行完成（DONE/CANCELLED）</li>
 *   <li>等待期间若 currentAisle 有新订单入池，继续编排；其他巷道订单仅入池等待</li>
 *   <li>currentAisle 所有任务完成后，选下一个订单数最多的巷道</li>
 *   <li>超时保护：currentAisle 等待超过 maxWaitMinutes 则强制切换</li>
 * </ol>
 *
 * <h3>线程模型</h3>
 * <ul>
 *   <li>倒计时回调 / 订单入池回调 / 任务完成回调 → 都提交到单线程编排池执行</li>
 *   <li>通过 CAS 标志位防止并发触发</li>
 * </ul>
 */
@Component
public class OrderPoolOrchestrator implements AisleTaskCompletionCallback, OrderAddedListener {

    private static final Logger log = LoggerFactory.getLogger(OrderPoolOrchestrator.class);

    private final OrderPoolService orderPoolService;
    private final AccumulationTimer accumulationTimer;
    private final ActiveChannelManager activeChannelManager;
    private final TaskOrchestrator taskOrchestrator;
    private final TaskPlanStore taskPlanStore;
    private final AgvTaskQueue agvTaskQueue;
    private final PositionService positionService;
    private final SceneRouter sceneRouter;

    /** 蓄单池功能开关 */
    private final AtomicBoolean enabled;

    /** 单巷道最大等待时间（分钟），超时强制切换 —— 由场景配置动态同步 */
    private volatile long maxWaitMinutes;

    /** 编排失败重试间隔（毫秒） —— 由场景配置动态同步 */
    private volatile long retryIntervalMs;

    /** 超时检查间隔（毫秒） —— 由场景配置动态同步 */
    private volatile long timeoutCheckIntervalMs;

    /** 编排执行线程池（单线程保证状态机串行） */
    private final ExecutorService orchestrateExecutor;

    /** 是否正在编排中（防止倒计时重复触发） */
    private final AtomicBoolean orchestrating = new AtomicBoolean(false);

    /** 本轮编排统计 */
    private volatile OrchestrateStats lastStats = new OrchestrateStats();

    // ==================== 状态机字段 ====================

    /** 当前锁定的处理巷道 */
    private volatile String currentAisle;

    /** 当前巷道的开始处理时间（用于超时判断） */
    private volatile long currentAisleStartTime;

    /** 每个巷道的活跃任务集合：key=aisleCode, value=Map<taskNo, 加入时间戳> */
    private final Map<String, Map<String, Long>> activeTasksByAisle = new ConcurrentHashMap<>();

    /** 超时检查定时器 */
    private ScheduledExecutorService timeoutChecker;

    public OrderPoolOrchestrator(
            OrderPoolService orderPoolService,
            AccumulationTimer accumulationTimer,
            ActiveChannelManager activeChannelManager,
            TaskOrchestrator taskOrchestrator,
            TaskPlanStore taskPlanStore,
            AgvTaskQueue agvTaskQueue,
            PositionService positionService,
            SceneRouter sceneRouter,
            @Value("${wcs.order-pool.enabled:false}") boolean enabled,
            @Value("${wcs.order-pool.max-wait-minutes:30}") long maxWaitMinutes,
            @Value("${wcs.order-pool.retry-interval-ms:3000}") long retryIntervalMs,
            @Value("${wcs.order-pool.timeout-check-interval-ms:30000}") long timeoutCheckIntervalMs) {
        this.orderPoolService = orderPoolService;
        this.accumulationTimer = accumulationTimer;
        this.activeChannelManager = activeChannelManager;
        this.taskOrchestrator = taskOrchestrator;
        this.taskPlanStore = taskPlanStore;
        this.agvTaskQueue = agvTaskQueue;
        this.positionService = positionService;
        this.sceneRouter = sceneRouter;
        this.enabled = new AtomicBoolean(enabled);
        this.maxWaitMinutes = maxWaitMinutes;
        this.retryIntervalMs = retryIntervalMs;
        this.timeoutCheckIntervalMs = timeoutCheckIntervalMs;

        this.orchestrateExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "order-pool-orchestrator");
            t.setDaemon(true);
            return t;
        });

        log.info("[蓄单编排器] 初始化完成，开关={}，单巷道最大等待={}分钟，重试间隔={}ms",
                enabled, maxWaitMinutes, retryIntervalMs);
    }

    // ==================== 场景配置动态同步 ====================

    public void setMaxWaitMinutes(int maxWaitMinutes) {
        long old = this.maxWaitMinutes;
        this.maxWaitMinutes = maxWaitMinutes;
        if (old != maxWaitMinutes) {
            log.info("[蓄单编排器] 单巷道最大等待时间: {} → {} 分钟", old, maxWaitMinutes);
        }
    }

    public void setRetryIntervalMs(long retryIntervalMs) {
        long old = this.retryIntervalMs;
        this.retryIntervalMs = retryIntervalMs;
        if (old != retryIntervalMs) {
            log.info("[蓄单编排器] 编排失败重试间隔: {} → {} ms", old, retryIntervalMs);
        }
    }

    public void setTimeoutCheckIntervalMs(long timeoutCheckIntervalMs) {
        long old = this.timeoutCheckIntervalMs;
        this.timeoutCheckIntervalMs = timeoutCheckIntervalMs;
        if (old != timeoutCheckIntervalMs) {
            log.info("[蓄单编排器] 超时检查间隔: {} → {} ms", old, timeoutCheckIntervalMs);
            // 重启超时检查定时器以应用新间隔
            restartTimeoutChecker();
        }
    }

    public long getMaxWaitMinutes() { return maxWaitMinutes; }
    public long getRetryIntervalMs() { return retryIntervalMs; }
    public long getTimeoutCheckIntervalMs() { return timeoutCheckIntervalMs; }

    private void restartTimeoutChecker() {
        if (timeoutChecker != null) {
            timeoutChecker.shutdownNow();
        }
        timeoutChecker = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "aisle-timeout-checker");
            t.setDaemon(true);
            return t;
        });
        timeoutChecker.scheduleAtFixedRate(
                this::checkAisleTimeout, timeoutCheckIntervalMs, timeoutCheckIntervalMs, TimeUnit.MILLISECONDS);
        log.info("[蓄单编排器] 超时检查器已重启，间隔={}ms", timeoutCheckIntervalMs);
    }

    @PostConstruct
    public void init() {
        // 注册倒计时回调
        accumulationTimer.setOnTimeoutCallback(this::onAccumulationTimeout);

        // 启动超时检查定时器
        restartTimeoutChecker();
    }

    @PreDestroy
    public void destroy() {
        if (timeoutChecker != null) {
            timeoutChecker.shutdownNow();
        }
        orchestrateExecutor.shutdownNow();
    }

    // ==================== 事件入口 ====================

    /**
     * 蓄单倒计时结束回调
     */
    private void onAccumulationTimeout() {
        if (!enabled.get()) {
            log.debug("[蓄单编排器] 开关关闭，忽略超时信号");
            return;
        }
        if (orderPoolService.getCurrentSize() == 0) {
            log.debug("[蓄单编排器] 蓄单池为空，跳过编排");
            return;
        }
        if (!orchestrating.compareAndSet(false, true)) {
            log.warn("[蓄单编排器] 上一轮编排尚未完成，跳过本次触发");
            return;
        }

        orchestrateExecutor.submit(() -> {
            try {
                doOrchestrate();
            } finally {
                orchestrating.set(false);
            }
        });
    }

    /**
     * 任务完成回调（由 TaskPlanStore 调用）
     */
    @Override
    public void onTaskFinished(String taskNo, String aisleCode, boolean success) {
        if (aisleCode == null) return;

        Map<String, Long> tasks = activeTasksByAisle.get(aisleCode);
        if (tasks != null) {
            Long removed = tasks.remove(taskNo);
            if (removed != null) {
                log.info("[蓄单编排器] 任务完成回调 taskNo={}, aisle={}, success={}, 剩余活跃任务={}",
                        taskNo, aisleCode, success, tasks.size());
            }
        }

        // 提交到编排线程池检查状态转换
        orchestrateExecutor.submit(this::onTaskFinishedEvent);
    }

    /**
     * 新订单入池回调（由 OrderPoolService 调用）
     */
    @Override
    public void onOrderAdded(PooledOrder order) {
        if (!enabled.get()) return;
        if (currentAisle != null && currentAisle.equals(order.getStorageAisleCode())) {
            log.info("[蓄单编排器] 当前巷道 {} 有新订单入池 taskNo={}，触发继续编排",
                    currentAisle, order.getTaskNo());
            orchestrateExecutor.submit(this::onNewOrderEvent);
        }
    }

    // ==================== 核心编排流程 ====================

    /**
     * 执行一轮编排（倒计时触发或手动触发）
     */
    public void doOrchestrate() {
        long startTime = System.currentTimeMillis();
        int total = orderPoolService.getCurrentSize();
        int successCount = 0;
        int failCount = 0;
        List<Map.Entry<String, String>> failDetails = new ArrayList<>();

        log.info("[蓄单编排器] ========== 开始编排轮次，池内订单={} ==========", total);

        // 选择当前巷道
        String aisle = selectTargetAisle();
        if (aisle == null) {
            log.info("[蓄单编排器] 无可编排巷道，跳过");
            lastStats = new OrchestrateStats(0, 0, 0, 0, System.currentTimeMillis() - startTime);
            return;
        }

        currentAisle = aisle;
        currentAisleStartTime = System.currentTimeMillis();
        log.info("[蓄单编排器] 锁定巷道 {} 作为当前处理巷道", currentAisle);

        // 设置活跃巷道（GUI显示）
        setCurrentAisleAsActive(currentAisle);

        // 编排该巷道所有订单
        int[] counts = orchestrateAisleOrders(currentAisle);
        successCount += counts[0];
        failCount += counts[1];

        long duration = System.currentTimeMillis() - startTime;
        lastStats = new OrchestrateStats(total, successCount, failCount,
                orderPoolService.getCurrentSize(), duration, failDetails);

        log.info("[蓄单编排器] ========== 巷道 {} 编排阶段完成，成功={}，失败={}，耗时={}ms ==========",
                currentAisle, successCount, failCount, duration);

        // 编排完成后进入等待阶段
        enterWaitingOrSwitch();
    }

    /**
     * 任务完成事件处理（在编排线程池中执行）
     */
    private void onTaskFinishedEvent() {
        if (!enabled.get()) return;
        if (currentAisle == null) return;

        log.debug("[蓄单编排器] 任务完成事件触发，检查巷道 {} 状态", currentAisle);
        enterWaitingOrSwitch();
    }

    /**
     * 新订单入池事件处理（在编排线程池中执行）
     */
    private void onNewOrderEvent() {
        if (!enabled.get()) return;
        if (currentAisle == null) return;

        // 检查当前巷道是否还有待编排订单
        List<PooledOrder> orders = orderPoolService.getOrdersByAisle(currentAisle);
        boolean hasPending = orders.stream()
                .anyMatch(o -> o.getStatus() == OrderStatus.POOLING || o.getStatus() == OrderStatus.FAILED);

        if (!hasPending) {
            log.debug("[蓄单编排器] 新订单入池事件，但当前巷道 {} 无待编排订单", currentAisle);
            return;
        }

        log.info("[蓄单编排器] 继续编排当前巷道 {} 的新订单", currentAisle);
        int[] counts = orchestrateAisleOrders(currentAisle);
        log.info("[蓄单编排器] 继续编排完成，成功={}，失败={}", counts[0], counts[1]);

        enterWaitingOrSwitch();
    }

    // ==================== 巷道编排 ====================

    /**
     * 选择目标巷道（订单数最多，热力巷道优先）
     */
    private String selectTargetAisle() {
        List<Map.Entry<String, Integer>> aisleCounts = orderPoolService.getAisleOrderCounts();
        if (aisleCounts.isEmpty()) {
            return null;
        }
        return selectTargetAisleWithHotPriority(aisleCounts);
    }

    /**
     * 编排指定巷道的所有待编排订单
     *
     * @return int[2]: [0]=成功数, [1]=失败数
     */
    private int[] orchestrateAisleOrders(String aisle) {
        int successCount = 0;
        int failCount = 0;
        int consecutiveFailCount = 0;
        final int MAX_CONSECUTIVE_FAIL = 50;  // 连续失败安全阀

        while (true) {
            PooledOrder order = orderPoolService.pollByAisle(aisle);
            if (order == null) {
                // 该巷道没有更多待编排订单
                break;
            }

            OrchestrateResult result = orchestrateSingle(order);

            if (result.success) {
                orderPoolService.confirmOrchestration(order.getTaskNo());
                successCount++;

                // 加入活跃任务集合
                activeTasksByAisle
                        .computeIfAbsent(aisle, k -> new ConcurrentHashMap<>())
                        .put(order.getTaskNo(), System.currentTimeMillis());

                log.info("[蓄单编排器] 巷道 {} 订单 {} 编排成功 (第 {} 个成功)", aisle, order.getTaskNo(), successCount);
                consecutiveFailCount = 0;
            } else {
                failCount++;
                consecutiveFailCount++;
                log.warn("[蓄单编排器] 巷道 {} 订单 {} 编排失败: {}，回滚重试", aisle, order.getTaskNo(), result.failReason);

                // 回滚到蓄单池（追加到列表末尾，不参与重排，让其他订单优先编排）
                orderPoolService.rollbackOrchestration(order.getTaskNo());

                // 安全阀：连续失败次数过多，避免无限循环
                if (consecutiveFailCount >= MAX_CONSECUTIVE_FAIL) {
                    log.error("[蓄单编排器] 巷道 {} 连续编排失败 {} 次，暂停本轮编排等待资源释放",
                            aisle, consecutiveFailCount);
                    break;
                }

                // 失败后等待一段时间再重试（不切换巷道）
                sleep(retryIntervalMs);
            }
        }

        return new int[]{successCount, failCount};
    }

    /**
     * 进入等待阶段或切换到下一个巷道
     */
    private void enterWaitingOrSwitch() {
        if (currentAisle == null) return;

        // 检查当前巷道是否还有待编排订单（POOLING 或 FAILED 都算）
        // 失败订单回滚时追加到列表末尾，不会饿死其他 POOLING 订单
        List<PooledOrder> remainingOrders = orderPoolService.getOrdersByAisle(currentAisle);
        boolean hasPending = remainingOrders.stream()
                .anyMatch(o -> o.getStatus() == OrderStatus.POOLING || o.getStatus() == OrderStatus.FAILED);

        if (hasPending) {
            // 还有待编排订单，继续编排（可能是新入池的，也可能是之前失败回滚的）
            log.info("[蓄单编排器] 巷道 {} 仍有待编排订单，继续编排", currentAisle);
            int[] counts = orchestrateAisleOrders(currentAisle);
            log.info("[蓄单编排器] 继续编排完成，成功={}，失败={}", counts[0], counts[1]);
            // 递归调用自身，直到没有待编排订单
            enterWaitingOrSwitch();
            return;
        }

        // 当前巷道无待编排订单，检查活跃任务
        Map<String, Long> activeTasks = activeTasksByAisle.get(currentAisle);
        int activeCount = activeTasks != null ? activeTasks.size() : 0;

        if (activeCount > 0) {
            // 有活跃任务未完成，进入等待
            log.info("[蓄单编排器] 巷道 {} 编排完毕，等待 {} 个任务执行完成", currentAisle, activeCount);
            return;
        }

        // 当前巷道所有任务已完成，切换到下一个巷道
        log.info("[蓄单编排器] 巷道 {} 所有任务已完成，切换到下一个巷道", currentAisle);
        switchToNextAisle();
    }

    /**
     * 切换到下一个巷道
     */
    private void switchToNextAisle() {
        // 清理当前巷道的活跃任务集合
        if (currentAisle != null) {
            activeTasksByAisle.remove(currentAisle);
        }

        // 清除活跃巷道状态
        activeChannelManager.reset();

        // 检查蓄单池是否还有订单
        if (orderPoolService.getCurrentSize() == 0) {
            log.info("[蓄单编排器] 蓄单池已空，重置计时器，等待新订单");
            currentAisle = null;
            accumulationTimer.clear();
            return;
        }

        // 选择下一个订单数最多的巷道
        String nextAisle = selectTargetAisle();
        if (nextAisle == null) {
            log.info("[蓄单编排器] 无可切换巷道，重置计时器");
            currentAisle = null;
            accumulationTimer.clear();
            return;
        }

        currentAisle = nextAisle;
        currentAisleStartTime = System.currentTimeMillis();
        log.info("[蓄单编排器] ★ 切换到巷道 {}（订单数最多）", currentAisle);
        setCurrentAisleAsActive(currentAisle);

        // 编排新巷道的订单
        int[] counts = orchestrateAisleOrders(currentAisle);
        log.info("[蓄单编排器] 巷道 {} 编排完成，成功={}，失败={}", currentAisle, counts[0], counts[1]);

        // 继续检查状态
        enterWaitingOrSwitch();
    }

    // ==================== 超时检查 ====================

    /**
     * 定时检查当前巷道是否超时
     */
    private void checkAisleTimeout() {
        if (!enabled.get()) return;
        if (currentAisle == null) return;

        long elapsed = System.currentTimeMillis() - currentAisleStartTime;
        long maxWaitMs = maxWaitMinutes * 60 * 1000L;

        if (elapsed > maxWaitMs) {
            log.warn("[蓄单编排器] ⚠ 巷道 {} 等待超过 {} 分钟，强制切换", currentAisle, maxWaitMinutes);

            // 清理僵尸任务记录（超过 maxWaitMinutes 的）
            Map<String, Long> tasks = activeTasksByAisle.get(currentAisle);
            if (tasks != null) {
                long now = System.currentTimeMillis();
                Iterator<Map.Entry<String, Long>> it = tasks.entrySet().iterator();
                while (it.hasNext()) {
                    Map.Entry<String, Long> entry = it.next();
                    if (now - entry.getValue() > maxWaitMs) {
                        log.warn("[蓄单编排器] 清理僵尸任务记录: taskNo={}, age={}ms",
                                entry.getKey(), now - entry.getValue());
                        it.remove();
                    }
                }
            }
            activeTasksByAisle.remove(currentAisle);

            // 提交到编排线程池执行切换
            orchestrateExecutor.submit(this::forceSwitchAisle);
        }
    }

    /**
     * 强制切换巷道（超时触发）
     */
    private void forceSwitchAisle() {
        if (currentAisle == null) return;
        log.warn("[蓄单编排器] 强制切换巷道：{} → 下一个", currentAisle);
        currentAisle = null;
        switchToNextAisle();
    }

    // ==================== 编排单个订单 ====================

    /**
     * 编排单个订单
     */
    private OrchestrateResult orchestrateSingle(PooledOrder order) {
        String taskNo = order.getTaskNo();
        try {
            TaskPlan plan;
            if (order.isInbound()) {
                plan = taskOrchestrator.buildInboundPlan(taskNo, order.getFromCode(), order.getToCode());
            } else if (order.isOutbound()) {
                plan = taskOrchestrator.buildOutboundPlan(taskNo, order.getFromCode(), order.getToCode());
            } else if (order.isMove()) {
                plan = taskOrchestrator.buildMovePlan(taskNo, order.getFromCode(), order.getToCode());
            } else {
                String reason = "未知任务类型: " + order.getTaskType();
                log.error("[蓄单编排器] {}", reason);
                order.setFailReason(reason);
                order.setStatus(OrderStatus.FAILED);
                return OrchestrateResult.fail(reason);
            }

            if (plan != null) {
                plan.setMaxHeightOnLastStep(order.getMaxHeight());
            }

            if (plan == null) {
                String reason = taskOrchestrator.getLastFailureSummary();
                if (reason == null || reason.isEmpty() || "未知原因".equals(reason)) {
                    reason = "编排失败，无可用的 AGV / 接驳位 / 存储位资源";
                }
                log.warn("[蓄单编排器] 编排失败: {} → {}", taskNo, reason);
                order.setFailReason(reason);
                order.setStatus(OrderStatus.FAILED);
                return OrchestrateResult.fail(reason);
            }

            plan.setSource(order.getSource());
            if (!taskPlanStore.savePlan(plan)) {
                String reason = "任务计划持久化失败";
                log.error("[蓄单编排器] {}: {}", reason, taskNo);
                positionService.rollbackPositionsByTaskNo(taskNo);
                order.setFailReason(reason);
                order.setStatus(OrderStatus.FAILED);
                return OrchestrateResult.fail(reason);
            }

            TaskStep firstStep = plan.getAllSteps().get(0);
            agvTaskQueue.submit(firstStep.getStepType(), firstStep);

            order.setStatus(OrderStatus.ORCHESTRATED);
            log.info("[蓄单编排器] 编排成功 ✓ taskNo={}, type={}, steps={}",
                    taskNo, plan.getTaskType(), plan.getTotalSteps());
            return OrchestrateResult.success();

        } catch (Exception e) {
            String reason = "编排异常: " + e.getMessage();
            log.error("[蓄单编排器] 编排异常: {}", taskNo, e);
            try {
                positionService.rollbackPositionsByTaskNo(taskNo);
            } catch (Exception ex) {
                log.warn("[蓄单编排器] 回滚异常: {}", taskNo, ex);
            }
            order.setFailReason(reason);
            order.setStatus(OrderStatus.FAILED);
            return OrchestrateResult.fail(reason);
        }
    }

    // ==================== 手动触发 / 控制 ====================

    /**
     * 手动强制触发一轮编排
     */
    public void forceOrchestrate() {
        log.info("[蓄单编排器] 收到手动触发编排请求");
        if (accumulationTimer != null) {
            accumulationTimer.clear();
        }
        if (!orchestrating.compareAndSet(false, true)) {
            log.warn("[蓄单编排器] 上一轮编排尚未完成，手动触发被忽略");
            return;
        }
        orchestrateExecutor.submit(() -> {
            try {
                doOrchestrate();
            } finally {
                orchestrating.set(false);
            }
        });
    }

    public void setEnabled(boolean enabled) {
        boolean old = this.enabled.get();
        this.enabled.set(enabled);
        log.info("[蓄单编排器] 开关状态: {} → {}", old, enabled);

        // 关闭时清理当前巷道状态，避免残留
        if (old && !enabled) {
            currentAisle = null;
            activeTasksByAisle.clear();
            activeChannelManager.reset();
            if (accumulationTimer != null) {
                accumulationTimer.clear();
            }
            log.info("[蓄单编排器] 蓄单池已关闭，当前巷道状态已清理");
        }
    }

    public boolean isEnabled() {
        return enabled.get();
    }

    public boolean isOrchestrating() {
        return orchestrating.get();
    }

    public OrchestrateStats getLastStats() {
        return lastStats;
    }

    /** 获取当前处理巷道 */
    public String getCurrentAisle() {
        return currentAisle;
    }

    /** 获取指定巷道的活跃任务数 */
    public int getActiveTaskCount(String aisleCode) {
        Map<String, Long> tasks = activeTasksByAisle.get(aisleCode);
        return tasks != null ? tasks.size() : 0;
    }

    // ==================== 内部工具 ====================

    /**
     * 将当前巷道设置为活跃巷道（GUI显示）
     */
    private void setCurrentAisleAsActive(String aisle) {
        try {
            List<Map.Entry<String, Integer>> aisleCounts = orderPoolService.getAisleOrderCounts();
            if (aisleCounts.isEmpty()) {
                List<Map.Entry<String, Integer>> single = new ArrayList<>();
                single.add(new AbstractMap.SimpleEntry<>(aisle, 1));
                aisleCounts = single;
            }
            List<String> activeAisles = activeChannelManager.recalculate(aisleCounts);
            log.info("[蓄单编排器] 设置巷道 {} 为活跃巷道，活跃列表: {}", aisle, activeAisles);
        } catch (Exception e) {
            log.warn("[蓄单编排器] 设置活跃巷道失败: {}", aisle, e);
        }
    }

    /**
     * 选择目标巷道，考虑热力巷道优先
     */
    private String selectTargetAisleWithHotPriority(List<Map.Entry<String, Integer>> aisleCounts) {
        if (sceneRouter == null || !sceneRouter.isHotAisleEnabled()) {
            return aisleCounts.get(0).getKey();
        }

        List<Map.Entry<String, Integer>> hotAisles = new ArrayList<>();
        List<Map.Entry<String, Integer>> normalAisles = new ArrayList<>();

        for (Map.Entry<String, Integer> entry : aisleCounts) {
            if (sceneRouter.isHotAisle(entry.getKey())) {
                hotAisles.add(entry);
            } else {
                normalAisles.add(entry);
            }
        }

        if (!hotAisles.isEmpty()) {
            log.debug("[蓄单编排器] 热力巷道优先，候选: {}",
                    hotAisles.stream().map(e -> e.getKey() + "(" + e.getValue() + ")")
                            .reduce((a, b) -> a + ", " + b).orElse(""));
            return hotAisles.get(0).getKey();
        } else {
            return aisleCounts.get(0).getKey();
        }
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("[蓄单编排器] 睡眠被中断");
        }
    }

    // ==================== 内部类 ====================

    private static class OrchestrateResult {
        final boolean success;
        final String failReason;

        OrchestrateResult(boolean success, String failReason) {
            this.success = success;
            this.failReason = failReason;
        }

        static OrchestrateResult success() {
            return new OrchestrateResult(true, null);
        }

        static OrchestrateResult fail(String reason) {
            return new OrchestrateResult(false, reason);
        }
    }

    public static class OrchestrateStats {
        public final int totalCount;
        public final int successCount;
        public final int failCount;
        public final int remainingCount;
        public final long durationMs;
        public final List<Map.Entry<String, String>> failDetails;

        public OrchestrateStats() {
            this(0, 0, 0, 0, 0, Collections.emptyList());
        }

        public OrchestrateStats(int total, int success, int fail, int remaining, long durationMs) {
            this(total, success, fail, remaining, durationMs, Collections.emptyList());
        }

        public OrchestrateStats(int total, int success, int fail, int remaining, long durationMs,
                                List<Map.Entry<String, String>> failDetails) {
            this.totalCount = total;
            this.successCount = success;
            this.failCount = fail;
            this.remainingCount = remaining;
            this.durationMs = durationMs;
            this.failDetails = failDetails != null ? failDetails : Collections.emptyList();
        }
    }
}
