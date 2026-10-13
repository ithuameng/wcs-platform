package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.PooledOrder;
import com.warehouse.wcs.model.PooledOrder.OrderStatus;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.model.StepType;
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

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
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
 *   <li>巷道预热：currentAisle 只剩最后一个步骤且互补类型 AGV 空闲时，
 *       提前编排下一巷道（订单数最多）的同类型订单，等待期间空闲车持续干活；
 *       预热成功后锁定 pendingNextAisle，当前巷道新订单仅入池等待，
 *       A 收尾后直接切换到预热的巷道，形成流水线衔接</li>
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

    /** 预热锁定的下一巷道（预热成功后设置，当前巷道收尾后优先切换到该巷道） */
    private volatile String pendingNextAisle;

    /** 巷道预热功能开关（场景配置动态同步） */
    private volatile boolean prewarmEnabled;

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
            @Value("${wcs.order-pool.timeout-check-interval-ms:30000}") long timeoutCheckIntervalMs,
            @Value("${wcs.order-pool.prewarm-enabled:true}") boolean prewarmEnabled) {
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
        this.prewarmEnabled = prewarmEnabled;

        this.orchestrateExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "order-pool-orchestrator");
            t.setDaemon(true);
            return t;
        });

        log.info("[蓄单编排器] 初始化完成，开关={}，单巷道最大等待={}分钟，重试间隔={}ms，预热={}",
                enabled, maxWaitMinutes, retryIntervalMs, prewarmEnabled);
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

    public void setPrewarmEnabled(boolean prewarmEnabled) {
        boolean old = this.prewarmEnabled;
        this.prewarmEnabled = prewarmEnabled;
        if (old != prewarmEnabled) {
            log.info("[蓄单编排器] 巷道预热开关: {} → {}", old, prewarmEnabled);
            if (!prewarmEnabled) {
                pendingNextAisle = null;
            }
        }
    }

    public boolean isPrewarmEnabled() { return prewarmEnabled; }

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

        // 注册 AGV 空闲监听器（用于巷道预热触发）
        agvTaskQueue.setAgvIdleListener(this::onAgvIdleSignal);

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
        // 预热承诺切换期间：当前巷道的新订单仅入池等待，不再触发继续编排（A 已接近尾声，交由下一轮处理）
        if (pendingNextAisle != null) {
            log.info("[蓄单编排器] 预热承诺切换至 {} 中，当前巷道 {} 新订单 {} 仅入池等待",
                    pendingNextAisle, currentAisle, order.getTaskNo());
            return;
        }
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

        // 预热承诺切换期间：不重新锁定巷道，等当前巷道收尾后切到预热的巷道
        if (pendingNextAisle != null) {
            log.info("[蓄单编排器] 已预热承诺切换至巷道 {}，跳过本轮巷道重选（等 {} 收尾后切换）",
                    pendingNextAisle, currentAisle);
            return;
        }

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

        // 兜底触发：任务完成时若当前巷道只剩最后一个步骤，尝试预热下一巷道
        // （补充 AGV 空闲信号之外可能漏掉的触发时机）
        tryPrewarmDerived();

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

                // 安全阀：连续失败次数过多，跳过当前巷道，让 enterWaitingOrSwitch 切换到下一个巷道处理
                if (consecutiveFailCount >= MAX_CONSECUTIVE_FAIL) {
                    log.error("[蓄单编排器] 巷道 {} 连续编排失败 {} 次，跳过该巷道，失败订单留在池中等待后续重试",
                            aisle, consecutiveFailCount);
                    // 用 return 替代 break：break 只跳出 while，enterWaitingOrSwitch 检测到
                    // 还有 FAILED 订单会继续编排当前巷道，导致死循环。
                    // return 后 doOrchestrate → enterWaitingOrSwitch 发现当前巷道无 POOLING 订单
                    // （只有 FAILED），hasPending=false，从而切换到下一个巷道。
                    // 失败订单在超时检查或新人订单入池后有机会被重新编排。
                    return new int[]{successCount, failCount};
                }

                // 失败后等待一段时间再重试（不切换巷道）
                sleep(retryIntervalMs);
            }
        }

        return new int[]{successCount, failCount};
    }

    // ==================== 巷道预热 ====================

    /**
     * AGV 空闲信号（由 AgvTaskQueue 在 AGV 真正空闲时回调）
     */
    private void onAgvIdleSignal(StepType agvType) {
        if (!enabled.get()) return;
        try {
            orchestrateExecutor.submit(() -> tryPrewarm(agvType));
        } catch (RejectedExecutionException e) {
            // 编排器已关闭，忽略
        }
    }

    /**
     * 任务完成事件兜底触发：从当前巷道最后一步类型推导空闲车类型后尝试预热
     */
    private void tryPrewarmDerived() {
        if (!prewarmEnabled || !enabled.get() || currentAisle == null || pendingNextAisle != null) return;

        Map<String, Long> activeTasks = activeTasksByAisle.get(currentAisle);
        if (activeTasks == null || activeTasks.size() != 1) return;
        String taskNo = activeTasks.keySet().iterator().next();
        TaskPlan plan = taskPlanStore.getPlan(taskNo);
        if (plan == null || plan.getCurrentStepIndex() != plan.getTotalSteps() - 1) return;
        TaskStep lastStep = plan.getCurrentStep();
        if (lastStep == null) return;

        // 空闲车 = 最后一步类型的互补类型
        StepType idleType = lastStep.getStepType() == StepType.LATENT ? StepType.CARRY : StepType.LATENT;
        tryPrewarm(idleType);
    }

    /**
     * 尝试预热下一巷道。
     * <p>
     * 条件：
     *   1. 预热开关打开、蓄单编排已启用、当前巷道已锁定、尚未承诺切换
     *   2. 当前巷道无待编排订单
     *   3. 当前巷道活跃任务只剩 1 个，且处于最后一步
     *   4. 最后一步类型与空闲车类型互补（空闲车不是正在收尾的车）
     * <p>
     * 预热目标：订单数最多的巷道（热力优先），按实际计划首步类型匹配空闲车（而非订单类型）：
     *   空闲潜伏车 → 首步为潜伏的任务（标准入库、入库含腾位、纯潜伏入库、出库含补空架、纯潜伏出库）
     *   空闲搬运车 → 首步为搬运的任务（标准出库、直运）
     */
    private void tryPrewarm(StepType idleAgvType) {
        if (!prewarmEnabled) return;
        if (!enabled.get()) return;
        if (currentAisle == null) return;
        if (pendingNextAisle != null) return;

        // 1. 当前巷道必须无待编排订单
        List<PooledOrder> remaining = orderPoolService.getOrdersByAisle(currentAisle);
        boolean hasPending = remaining.stream()
                .anyMatch(o -> o.getStatus() == OrderStatus.POOLING || o.getStatus() == OrderStatus.FAILED);
        if (hasPending) return;

        // 2. 当前巷道活跃任务必须只剩最后一个步骤
        Map<String, Long> activeTasks = activeTasksByAisle.get(currentAisle);
        if (activeTasks == null || activeTasks.size() != 1) return;
        String lastTaskNo = activeTasks.keySet().iterator().next();
        TaskPlan lastPlan = taskPlanStore.getPlan(lastTaskNo);
        if (lastPlan == null) return;
        if (lastPlan.getCurrentStepIndex() != lastPlan.getTotalSteps() - 1) return;
        TaskStep lastStep = lastPlan.getCurrentStep();
        if (lastStep == null) return;
        // 空闲车不能是正在执行最后一步的车
        if (lastStep.getStepType() == idleAgvType) return;

        // 3. 选择要预热的巷道（订单数最多，热力优先）
        String nextAisle = selectTargetAisle();
        if (nextAisle == null || nextAisle.equals(currentAisle)) return;

        log.info("[蓄单编排器] ⚡ 预热条件满足: 当前巷道 {} 只剩最后一步(task={}, type={}), 空闲车={}, 预热目标巷道 {}",
                currentAisle, lastTaskNo, lastStep.getStepType().getDesc(),
                idleAgvType.getDesc(), nextAisle);
        prewarmOrders(nextAisle, idleAgvType);
    }

    /**
     * 预热编排指定巷道中与空闲车匹配的订单。
     * <p>
     * 匹配规则：不按订单类型预筛选，而是以实际编排出的计划首步类型为准 ——
     * 首步类型 == 空闲车类型 才提交执行；不匹配则释放位置预锁、订单回池（保持 POOLING），继续尝试下一个订单。
     * 预热成功后锁定 pendingNextAisle；预热失败（资源不足）则停止，订单回池等待正式切换后重试。
     */
    private void prewarmOrders(String aisle, StepType idleAgvType) {
        // 先承诺切换，保证预热期间当前巷道的新订单不会触发继续编排
        pendingNextAisle = aisle;

        int prewarmed = 0;
        int skippedCount = 0;
        // 记录已跳过（首步类型不匹配）的订单，本轮不再重复取出，
        // 避免"取出→跳过→回池队尾→再次取出"的无限循环；订单留在池中，正式切换时正常编排
        Set<String> skippedTasks = new HashSet<>();
        while (true) {
            PooledOrder order = orderPoolService.pollByAisleMatching(aisle, o -> !skippedTasks.contains(o.getTaskNo()));
            if (order == null) {
                break;
            }

            OrchestrateResult result = orchestrateSingle(order, idleAgvType);
            if (result.success) {
                orderPoolService.confirmOrchestration(order.getTaskNo());
                activeTasksByAisle
                        .computeIfAbsent(aisle, k -> new ConcurrentHashMap<>())
                        .put(order.getTaskNo(), System.currentTimeMillis());
                prewarmed++;
                log.info("[蓄单编排器] 预热成功 ✓ taskNo={}, 累计预热={}", order.getTaskNo(), prewarmed);
            } else if (result.skipped) {
                skippedTasks.add(order.getTaskNo());
                orderPoolService.rollbackOrchestration(order.getTaskNo());
                skippedCount++;
                log.info("[蓄单编排器] 预热跳过（首步类型与空闲车不匹配）: taskNo={}, 空闲车={}, 累计跳过={}",
                        order.getTaskNo(), idleAgvType.getDesc(), skippedCount);
            } else {
                orderPoolService.rollbackOrchestration(order.getTaskNo());
                log.info("[蓄单编排器] 预热失败，停止预热（订单回池，正式切换后重试）: taskNo={}, reason={}",
                        order.getTaskNo(), result.failReason);
                break;
            }
        }

        if (prewarmed == 0) {
            pendingNextAisle = null;
            log.info("[蓄单编排器] 巷道 {} 无匹配的预热订单，取消预热承诺", aisle);
        } else {
            log.info("[蓄单编排器] ⚡ 预热完成: 巷道 {} 预热 {} 个订单，锁定为下一处理巷道", aisle, prewarmed);
        }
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

        if (hasPending && pendingNextAisle == null) {
            // 还有待编排订单，继续编排（可能是新入池的，也可能是之前失败回滚的）。
            // 预热承诺切换期间则不再编排当前巷道，新订单留在池中等待下一轮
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

        String nextAisle = null;
        if (pendingNextAisle != null) {
            // 预热承诺的巷道优先（即使池内已无订单，也要接管其运行中的预热任务）
            nextAisle = pendingNextAisle;
            pendingNextAisle = null;
            log.info("[蓄单编排器] 切换到预热承诺的巷道: {}", nextAisle);
        } else {
            // 检查蓄单池是否还有订单
            if (orderPoolService.getCurrentSize() == 0) {
                log.info("[蓄单编排器] 蓄单池已空，重置计时器，等待新订单");
                currentAisle = null;
                accumulationTimer.clear();
                return;
            }

            // 选择下一个订单数最多的巷道
            nextAisle = selectTargetAisle();
            if (nextAisle == null) {
                log.info("[蓄单编排器] 无可切换巷道，重置计时器");
                currentAisle = null;
                accumulationTimer.clear();
                return;
            }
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
     * 编排单个订单（正常编排，不校验首步类型）
     */
    private OrchestrateResult orchestrateSingle(PooledOrder order) {
        return orchestrateSingle(order, null);
    }

    /**
     * 编排单个订单
     *
     * @param expectedFirstStepType 非 null 表示预热场景：实际计划首步类型必须等于该类型才提交执行，
     *                              否则释放位置预锁并返回 skipped（订单回池，等正式切换再编排）
     */
    private OrchestrateResult orchestrateSingle(PooledOrder order, StepType expectedFirstStepType) {
        String taskNo = order.getTaskNo();
        try {
            TaskPlan plan;
            if (order.isInbound()) {
                plan = taskOrchestrator.buildInboundPlan(taskNo, order.getFromCode(), order.getToCode());
            } else if (order.isOutbound()) {
                // 目标位（toCode）在入池时预分配并已随任务信息返回给 WMS，出池编排必须死守该目标位，
                // 锁定失败则回池等下一轮（等目标位锁释放/冲突消除），绝不私自换位（WMS 端会不一致）。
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
                // 出库任务保留蓄单池预分配的目标位锁（toCode 已返回 WMS，锁需随订单回池继续保留，
                // 否则目标位被其他任务抢占后本订单重试时与 WMS 承诺不一致）。
                // buildWithStrategies 内部已按 targetWasPreLocked 保留目标位锁，此处兜底防御
                // buildOutboundPlan 未来新增提前 return 的路径误释放目标位锁。
                if (order.isOutbound()) {
                    positionService.rollbackPositionsByTaskNoKeep(taskNo, order.getToCode());
                } else {
                    positionService.rollbackPositionsByTaskNo(taskNo);
                }
                order.setFailReason(reason);
                order.setStatus(OrderStatus.FAILED);
                return OrchestrateResult.fail(reason);
            }

            // 预热场景：首步类型必须与空闲车匹配，否则不提交（释放位置预锁，订单回池，正式切换后按正常流程重试）
            if (expectedFirstStepType != null) {
                TaskStep firstStep = plan.getAllSteps().get(0);
                if (firstStep.getStepType() != expectedFirstStepType) {
                    log.info("[蓄单编排器] 预热跳过（首步类型不匹配）: taskNo={}, 首步={}, 空闲车={}",
                            taskNo, firstStep.getStepType().getDesc(), expectedFirstStepType.getDesc());
                    // 出库任务必须保留蓄单池预分配的目标位锁：订单回池后正式编排仍需该目标位。
                    // 此前误用全量回滚释放目标位锁，导致目标位被其他任务抢占后本订单永久编排失败
                    //（现场事故：TSK261008000081 预热跳过释放 B04-02-20-01，被 TSK261008000141/172 抢占，
                    //  反复失败约 190 次直至被取消）。
                    if (order.isOutbound()) {
                        positionService.rollbackPositionsByTaskNoKeep(taskNo, order.getToCode());
                    } else {
                        positionService.rollbackPositionsByTaskNo(taskNo);
                    }
                    positionService.rollbackPositionsByTaskNo(taskNo);
                    order.setStatus(OrderStatus.POOLING);
                    return OrchestrateResult.skipped();
                }
            }

            plan.setSource(order.getSource());
            if (!taskPlanStore.savePlan(plan)) {
                String reason = "任务计划持久化失败";
                log.error("[蓄单编排器] {}: {}", reason, taskNo);
                // 出库任务保留蓄单池预分配的目标位锁（toCode 已返回 WMS，锁需随订单回池继续保留，
                // 否则目标位被其他任务抢占后本订单重试时与 WMS 承诺不一致）
                if (order.isOutbound()) {
                    positionService.rollbackPositionsByTaskNoKeep(taskNo, order.getToCode());
                } else {
                    positionService.rollbackPositionsByTaskNo(taskNo);
                }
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
                // 出库任务保留蓄单池预分配的目标位锁，防止目标位被抢占导致与 WMS 的 toCode 承诺不一致
                if (order.isOutbound()) {
                    positionService.rollbackPositionsByTaskNoKeep(taskNo, order.getToCode());
                } else {
                    positionService.rollbackPositionsByTaskNo(taskNo);
                }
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
            pendingNextAisle = null;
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

    /** 获取预热锁定的下一巷道（null=未在预热） */
    public String getPendingNextAisle() {
        return pendingNextAisle;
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
        final boolean skipped;
        final String failReason;

        OrchestrateResult(boolean success, boolean skipped, String failReason) {
            this.success = success;
            this.skipped = skipped;
            this.failReason = failReason;
        }

        static OrchestrateResult success() {
            return new OrchestrateResult(true, false, null);
        }

        static OrchestrateResult skipped() {
            return new OrchestrateResult(false, true, null);
        }

        static OrchestrateResult fail(String reason) {
            return new OrchestrateResult(false, false, reason);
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
