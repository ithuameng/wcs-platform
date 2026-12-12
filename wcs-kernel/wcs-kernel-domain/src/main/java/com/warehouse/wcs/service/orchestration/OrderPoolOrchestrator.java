package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.service.orchestration.StepBuilder;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.model.PooledOrder;
import com.warehouse.wcs.model.PooledOrder.OrderStatus;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.kernel.port.OrderPoolProvider;
import com.warehouse.wcs.service.pool.AccumulationTimer;
import com.warehouse.wcs.service.pool.ActiveChannelManager;
import com.warehouse.wcs.service.task.TaskPlanStorePort;
import com.warehouse.wcs.spi.PositionPort;
import com.warehouse.wcs.spi.AisleTaskCompletionCallback;
import com.warehouse.wcs.spi.OrderAddedListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 蓄单池编排调度器（Spring Bean）—— 事件驱动状态机
 *
 * <h3>调度策略</h3>
 * <ol>
 *   <li>蓄单倒计时结束后，经 ActiveChannelManager 选前 maxActiveChannels 个订单数最多的巷道
 *       （热力巷道加权优先）作为活跃巷道集合 activeAisles，并发编排执行</li>
 *   <li>逐个编排每个活跃巷道内所有订单：成功 → 加入活跃任务集合；失败 → 回滚重试</li>
 *   <li>编排失败不换巷道，持续重试同巷道的其他订单或该订单本身</li>
 *   <li>活跃巷道订单全部编排成功后进入等待，直到该巷道任务执行完成（DONE/CANCELLED）</li>
 *   <li>等待期间若活跃巷道有新订单入池，继续编排；静默巷道订单仅入池等待</li>
 *   <li>活跃巷道处理完（无待编排且无活跃任务）即退出活跃集合；集合清空后重新选下一批</li>
 *   <li>超时保护：某个活跃巷道等待超过 maxWaitMinutes 则强制踢出并重新选批</li>
 *   <li>巷道预热（仅 maxActiveChannels=1 的单巷道模式生效）：当前巷道只剩最后一个步骤且
 *       互补类型 AGV 空闲时，提前编排下一巷道（订单数最多）的同类型订单，等待期间空闲车持续干活；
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
    @Autowired
    private DirectionRegistry directionRegistry;

    @Autowired
    private StepBuilder stepBuilder = StepBuilder.defaults();


    private static final Logger log = LoggerFactory.getLogger(OrderPoolOrchestrator.class);

    private final OrderPoolProvider orderPoolService;
    private final AccumulationTimer accumulationTimer;
    private final ActiveChannelManager activeChannelManager;
    private final TaskOrchestrator taskOrchestrator;
    private final TaskPlanStorePort taskPlanStore;
    private final AgvTaskQueue agvTaskQueue;
    private final PositionPort positionService;
    private final SceneRouter sceneRouter;

    /** 蓄单池功能开关 */
    private final AtomicBoolean enabled;

    /** 单巷道最大等待时间（分钟），超时强制切换 —— 由场景配置动态同步 */
    private volatile long maxWaitMinutes;

    /** 编排失败重试间隔（毫秒） —— 由场景配置动态同步 */
    private volatile long retryIntervalMs;

    /** 超时检查间隔（毫秒） —— 由场景配置动态同步 */
    private volatile long timeoutCheckIntervalMs;

    /** 编排执行线程池（单线程保证状态机串行；只做分发与状态收敛，不阻塞等待编排） */
    private final ExecutorService orchestrateExecutor;

    /**
     * 每巷道独立编排执行槽：同一巷道串行执行，不同巷道并行。
     * 某巷道编排失败进入重试等待时只占用自己的槽，其他巷道不受影响。
     */
    private final Map<String, ExecutorService> aisleExecutors = new ConcurrentHashMap<>();

    /** 正在执行编排的巷道（防止同一巷道重复投递堆积） */
    private final Set<String> aisleInFlight = ConcurrentHashMap.newKeySet();

    /** 各巷道下一次编排重试的触发时刻（毫秒时间戳）；为空表示当前没有巷道处于重试节奏 —— 供前端做真实倒计时 */
    private final Map<String, Long> nextRetryByAisle = new ConcurrentHashMap<>();

    /** 当前轮次统计累加器（异步编排由各巷道执行槽完成时累加，仅供仪表盘展示） */
    private final AtomicInteger roundSuccess = new AtomicInteger();
    private final AtomicInteger roundFail = new AtomicInteger();
    private volatile int roundTotal;
    private volatile long roundStartTime;

    /** 是否正在编排中（防止倒计时重复触发） */
    private final AtomicBoolean orchestrating = new AtomicBoolean(false);

    /** 本轮编排统计 */
    private volatile OrchestrateStats lastStats = new OrchestrateStats();

    // ==================== 状态机字段 ====================

    /**
     * 当前活跃处理巷道集合（并发编排的 N 个巷道，N = maxActiveChannels）。
     * 由 ActiveChannelManager 按订单数（热力加权）取前 N 个锁定；
     * 批处理期间保持不变，巷道处理完或超时后移除，全部移除后重新选批。
     * CopyOnWrite 保证超时检查线程与编排线程并发修改安全。
     */
    private final Set<String> activeAisles = new CopyOnWriteArraySet<>();

    /** 每个活跃巷道的开始处理时间（用于超时判断） */
    private final Map<String, Long> aisleStartTimes = new ConcurrentHashMap<>();

    /** 预热锁定的下一巷道（预热成功后设置，当前巷道收尾后优先切换到该巷道） */
    private volatile String pendingNextAisle;

    /** 巷道预热功能开关（场景配置动态同步） */
    private volatile boolean prewarmEnabled;

    /** 每个巷道的活跃任务集合：key=aisleCode, value=Map<taskNo, 加入时间戳> */
    private final Map<String, Map<String, Long>> activeTasksByAisle = new ConcurrentHashMap<>();

    /** 超时检查定时器 */
    private ScheduledExecutorService timeoutChecker;

    public OrderPoolOrchestrator(
            OrderPoolProvider orderPoolService,
            AccumulationTimer accumulationTimer,
            ActiveChannelManager activeChannelManager,
            TaskOrchestrator taskOrchestrator,
            TaskPlanStorePort taskPlanStore,
            AgvTaskQueue agvTaskQueue,
            PositionPort positionService,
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

        log.info("[蓄单编排器] 初始化完成，开关={}，活跃巷道最大等待={}分钟，重试间隔={}ms，预热={}",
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
            log.info("[蓄单编排器] 巷道预热开关: {} → {}（多巷道并发模式 maxActiveChannels>1 下不生效）",
                    old, prewarmEnabled);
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
        aisleExecutors.values().forEach(ExecutorService::shutdownNow);
        aisleExecutors.clear();
        aisleInFlight.clear();
    }

    /**
     * 清空蓄单池后的编排器复位：立即回到待命状态。
     * <p>
     * 清空活跃巷道/任务记录/预热承诺/在飞标记；正在执行槽中的重试会在下一轮
     * poll 返回 null（订单已从池中移除）后自然退出，其完成回调因活跃集合为空而直接忽略。
     */
    public void resetForPoolClear() {
        activeAisles.clear();
        activeTasksByAisle.clear();
        aisleStartTimes.clear();
        pendingNextAisle = null;
        activeChannelManager.reset();
        orchestrating.set(false);
        aisleInFlight.clear();
        nextRetryByAisle.clear();
        log.info("[蓄单编排器] 已复位（蓄单池被清空），回到待命状态");
    }

    /**
     * 距下次编排重试的剩余毫秒数：多巷道同时重试时取最近的一次（0 表示当前不在重试节奏中）
     */
    public long getNextRetryRemainingMs() {
        long now = System.currentTimeMillis();
        long min = 0;
        for (Long at : nextRetryByAisle.values()) {
            if (at == null) {
                continue;
            }
            long remain = at - now;
            if (remain <= 0) {
                return 0;
            }
            if (min == 0 || remain < min) {
                min = remain;
            }
        }
        return min;
    }

    /**
     * 是否处于重试节奏中（失败后按固定速率反复尝试）
     */
    public boolean isRetrying() {
        return !nextRetryByAisle.isEmpty();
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
     * 任务完成回调（由 TaskPlanStorePort 调用）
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
     * 新订单入池回调（由 OrderPoolProvider 调用）
     */
    @Override
    public void onOrderAdded(PooledOrder order) {
        if (!enabled.get()) return;
        // 预热承诺切换期间：活跃巷道的新订单仅入池等待，不再触发继续编排（A 已接近尾声，交由下一轮处理）
        if (pendingNextAisle != null) {
            log.info("[蓄单编排器] 预热承诺切换至 {} 中，活跃巷道新订单 {} 仅入池等待",
                    pendingNextAisle, order.getTaskNo());
            return;
        }
        String aisle = order.getStorageAisleCode();
        boolean inActive = activeAisles.contains(aisle);
        // 仅当上一批仍在进行（活跃集合非空）时才立即续编/补位（巷道已在活跃集合内，
        // 或配额尚有富余可补位）；活跃集合为空（如清空池后）时新订单一律走蓄单倒计时，不跳过计时
        if (!activeAisles.isEmpty()
                && (inActive || activeAisles.size() < activeChannelManager.getMaxActiveChannels())) {
            log.info("[蓄单编排器] 新订单入池 taskNo={}，巷道 {}（活跃={}，配额={}）→ 触发编排尝试",
                    order.getTaskNo(), aisle, inActive, activeChannelManager.getMaxActiveChannels());
            orchestrateExecutor.submit(this::onNewOrderEvent);
        }
    }

    // ==================== 核心编排流程 ====================

    /**
     * 执行一轮编排（倒计时触发或手动触发）。
     * 经 ActiveChannelManager 选前 maxActiveChannels 个订单数最多的巷道，逐个并发编排。
     */
    public void doOrchestrate() {
        long startTime = System.currentTimeMillis();
        int total = orderPoolService.getCurrentSize();
        roundTotal = total;
        roundStartTime = startTime;
        roundSuccess.set(0);
        roundFail.set(0);

        log.info("[蓄单编排器] ========== 开始编排轮次，池内订单={} ==========", total);

        // 预热承诺切换期间：不重新锁定巷道，等当前巷道收尾后切到预热的巷道（仅单巷道模式）
        if (pendingNextAisle != null) {
            log.info("[蓄单编排器] 已预热承诺切换至巷道 {}，跳过本轮巷道重选（等当前巷道收尾后切换）",
                    pendingNextAisle);
            return;
        }

        // 已有活跃巷道在批处理中：防御重入，把现有活跃巷道投递到各自执行槽
        if (!activeAisles.isEmpty()) {
            log.debug("[蓄单编排器] 已有活跃巷道 {}，投递编排执行槽", activeAisles);
            for (String aisle : activeAisles) {
                dispatchAisleOrchestration(aisle);
            }
            // 配额未满时补位：某巷道在重试只占用自己的槽，不能饿死其他巷道的新订单
            if (activeAisles.size() < activeChannelManager.getMaxActiveChannels()) {
                refillActiveAisles();
            }
            // 编排在各自巷道槽内异步执行，完成后回调收敛，不阻塞调度线程
            return;
        }

        // 选择本批活跃巷道（前 N 个订单最多的巷道，热力加权）
        List<Map.Entry<String, Integer>> aisleCounts = orderPoolService.getAisleOrderCounts();
        List<String> selected = activeChannelManager.recalculate(aisleCounts);
        if (selected.isEmpty()) {
            log.info("[蓄单编排器] 无可编排巷道，跳过");
            lastStats = new OrchestrateStats(0, 0, 0, 0, System.currentTimeMillis() - startTime);
            return;
        }

        lockNewBatch(selected);
        log.info("[蓄单编排器] 锁定 {} 个活跃巷道作为本批处理巷道: {}", selected.size(), selected);

        // 巷道间并行：每个巷道投递到自己的执行槽，互不等待
        for (String aisle : selected) {
            dispatchAisleOrchestration(aisle);
        }
        log.info("[蓄单编排器] ========== 本批活跃巷道已投递执行槽: {} ==========", selected);
    }

    /**
     * 任务完成事件处理（在编排线程池中执行）
     */
    private void onTaskFinishedEvent() {
        if (!enabled.get()) return;
        if (activeAisles.isEmpty()) return;

        // 兜底触发：任务完成时若当前巷道只剩最后一个步骤，尝试预热下一巷道（仅单巷道模式）
        // （补充 AGV 空闲信号之外可能漏掉的触发时机）
        tryPrewarmDerived();

        log.debug("[蓄单编排器] 任务完成事件触发，检查活跃巷道 {} 状态", activeAisles);
        enterWaitingOrSwitch();
    }

    /**
     * 新订单入池事件处理（在编排线程池中执行）
     */
    private void onNewOrderEvent() {
        if (!enabled.get()) return;

        // 1) 活跃巷道内的待编排订单：投递到各自执行槽
        boolean anyPending = false;
        for (String aisle : activeAisles) {
            if (hasPendingOrders(aisle)) {
                anyPending = true;
                log.info("[蓄单编排器] 活跃巷道 {} 有新订单待编排，投递执行槽", aisle);
                dispatchAisleOrchestration(aisle);
            }
        }

        // 2) 活跃集合未满配额：从池内补位。
        //    某巷道无限重试时只占用自己的槽，不能让其余配额空着导致其他巷道新订单无人编排。
        if (activeAisles.size() < activeChannelManager.getMaxActiveChannels()) {
            int before = activeAisles.size();
            refillActiveAisles();
            if (activeAisles.size() > before) {
                log.info("[蓄单编排器] 新订单触发补充活跃巷道 {} → {}", before, activeAisles);
            }
        }

        if (!anyPending && activeAisles.size() >= activeChannelManager.getMaxActiveChannels()) {
            log.debug("[蓄单编排器] 新订单入池事件，配额已满且活跃巷道无待编排订单");
        }
        // 不在此处收敛：编排槽完成后统一回调 onAisleOrchestrationDone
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
        final long interval = Math.max(0, retryIntervalMs);
        // 是否已进入"重试节奏"：一旦失败即按固定速率重试——每 interval 毫秒尝试一次，
        // 尝试本身的耗时也算在间隔内，保证前端每轮倒计时都从同一时长重新开始
        boolean retrying = false;

        try {
            while (true) {
                PooledOrder order = orderPoolService.pollByAisle(aisle);
                if (order == null) {
                    // 该巷道没有更多待编排订单
                    break;
                }

                // 重试节奏中：本次尝试开始即锚定下一次重试时刻（固定速率，不受尝试耗时影响）
                if (retrying) {
                    nextRetryByAisle.put(aisle, System.currentTimeMillis() + interval);
                }

                OrchestrateResult result = orchestrateSingle(order);

                if (result.success) {
                    retrying = false;
                    nextRetryByAisle.remove(aisle);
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

                    // 首次失败：从现在起建立重试节奏
                    if (!retrying) {
                        retrying = true;
                        nextRetryByAisle.put(aisle, System.currentTimeMillis() + interval);
                    }

                    // 睡眠到锚定时刻（固定速率：下一轮尝试仍在 interval 之后开始）
                    Long anchoredAt = nextRetryByAisle.get(aisle);
                    long wait = anchoredAt == null ? 0 : anchoredAt - System.currentTimeMillis();
                    if (wait > 0) {
                        awaitRetrySlot(aisle, wait);
                        // 等待期间订单被全部取消/清池：没有可重试的订单，立即退出重试节奏，
                        // 由 finally 清理重试基准，界面马上回到待命状态
                        if (!hasPendingOrders(aisle)) {
                            log.info("[蓄单编排器] 巷道 {} 待编排订单已清空，结束重试等待", aisle);
                            break;
                        }
                    }
                }
            }
        } finally {
            // 本轮编排结束（订单耗尽 / 安全阀 / 异常），清除该巷道的重试基准
            nextRetryByAisle.remove(aisle);
        }

        return new int[]{successCount, failCount};
    }

    /**
     * 异步投递某巷道的编排任务到该巷道专属执行槽。
     * <p>
     * 同一巷道串行执行（不会并发 poll 同一巷道的订单），不同巷道互不阻塞：
     * 某巷道编排失败进入 sleep 重试时只占用自己的槽，其他巷道照常编排。
     * 若该巷道已有编排在跑，直接忽略本次投递——待编排订单仍留在池里，
     * 槽完成后回到调度线程做一次收敛时会重新发现并投递，不会丢事件。
     */
    private void dispatchAisleOrchestration(String aisle) {
        if (!aisleInFlight.add(aisle)) {
            log.debug("[蓄单编排器] 巷道 {} 编排执行中，跳过本次投递（完成后由收敛重新检查）", aisle);
            return;
        }
        try {
            executorForAisle(aisle).submit(() -> {
                try {
                    int[] counts = orchestrateAisleOrders(aisle);
                    roundSuccess.addAndGet(counts[0]);
                    roundFail.addAndGet(counts[1]);
                    log.info("[蓄单编排器] 巷道 {} 编排槽完成，成功={}，失败={}", aisle, counts[0], counts[1]);
                } catch (Exception e) {
                    log.error("[蓄单编排器] 巷道 {} 编排槽异常", aisle, e);
                } finally {
                    aisleInFlight.remove(aisle);
                    // 统一回到调度线程收敛状态机（清理/补位/换批/继续重试）
                    submitQuietly(this::onAisleOrchestrationDone);
                }
            });
        } catch (RejectedExecutionException e) {
            aisleInFlight.remove(aisle);
        }
    }

    /** 巷道专属单线程执行槽（懒创建） */
    private ExecutorService executorForAisle(String aisle) {
        return aisleExecutors.computeIfAbsent(aisle, a -> Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "order-pool-aisle-" + a);
            t.setDaemon(true);
            return t;
        }));
    }

    private void submitQuietly(Runnable task) {
        try {
            orchestrateExecutor.submit(task);
        } catch (RejectedExecutionException ignore) {
            // 编排器已关闭，忽略
        }
    }

    /** 某巷道编排槽完成后的状态机收敛（在调度线程执行） */
    private void onAisleOrchestrationDone() {
        if (!enabled.get()) return;
        refreshLastStats();
        if (activeAisles.isEmpty()) return;
        enterWaitingOrSwitch();
    }

    /** 刷新最近一轮编排统计（异步编排累加结果） */
    private void refreshLastStats() {
        long duration = roundStartTime == 0 ? 0 : System.currentTimeMillis() - roundStartTime;
        lastStats = new OrchestrateStats(roundTotal, roundSuccess.get(), roundFail.get(),
                orderPoolService.getCurrentSize(), duration);
    }

    // ==================== 巷道预热 ====================

    /**
     * AGV 空闲信号（由 AgvTaskQueue 在 AGV 真正空闲时回调，S1 起参数为车辆品类）。
     * 蓄单预热模型仍是潜伏/搬运互补，动态品类（如 CTU）的空闲信号不参与预热。
     */
    private void onAgvIdleSignal(String vehicleClass) {
        if (!enabled.get()) return;
        StepType idleType = toLegacyStepType(vehicleClass);
        if (idleType == null) {
            log.debug("[蓄单编排器] 忽略非潜伏/搬运品类的空闲信号: class={}", vehicleClass);
            return;
        }
        try {
            orchestrateExecutor.submit(() -> tryPrewarm(idleType));
        } catch (RejectedExecutionException e) {
            // 编排器已关闭，忽略
        }
    }

    /** 品类编码 → 存量 StepType（预热链路专用）；动态品类返回 null */
    private static StepType toLegacyStepType(String vehicleClass) {
        if (vehicleClass == null) return null;
        try {
            return StepType.valueOf(vehicleClass);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * 预热是否生效：开关打开且为单巷道模式（maxActiveChannels=1）。
     * 多巷道并发模式下 AGV 空闲信号无法归因到单一巷道，预热与并发互斥，自动关闭。
     */
    private boolean isPrewarmEffective() {
        return prewarmEnabled && activeChannelManager.getMaxActiveChannels() <= 1;
    }

    /** 唯一活跃巷道（预热仅适用于单巷道模式） */
    private String singleActiveAisle() {
        if (activeAisles.size() != 1) return null;
        return activeAisles.iterator().next();
    }

    /**
     * 任务完成事件兜底触发：从当前巷道最后一步类型推导空闲车类型后尝试预热
     */
    private void tryPrewarmDerived() {
        if (!isPrewarmEffective() || !enabled.get() || pendingNextAisle != null) return;
        String aisle = singleActiveAisle();
        if (aisle == null) return;

        Map<String, Long> activeTasks = activeTasksByAisle.get(aisle);
        if (activeTasks == null || activeTasks.size() != 1) return;
        String taskNo = activeTasks.keySet().iterator().next();
        TaskPlan plan = taskPlanStore.getPlan(taskNo);
        if (plan == null || plan.getCurrentStepIndex() != plan.getTotalSteps() - 1) return;
        TaskStep lastStep = plan.getCurrentStep();
        if (lastStep == null) return;

        // 空闲车 = 最后一步品类的互补类型（S1 品类配置化：非 LATENT 品类按搬运侧处理）
        String lastClass = lastStep.getVehicleClass() != null ? lastStep.getVehicleClass()
                : (lastStep.getStepType() != null ? lastStep.getStepType().name() : null);
        StepType idleType = "LATENT".equals(lastClass) ? StepType.CARRY : StepType.LATENT;
        tryPrewarm(idleType);
    }

    /**
     * 尝试预热下一巷道（仅单巷道模式生效）。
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
        if (!isPrewarmEffective()) return;
        if (!enabled.get()) return;
        if (pendingNextAisle != null) return;
        String aisle = singleActiveAisle();
        if (aisle == null) return;

        // 1. 当前巷道必须无待编排订单
        List<PooledOrder> remaining = orderPoolService.getOrdersByAisle(aisle);
        boolean hasPending = remaining.stream()
                .anyMatch(o -> o.getStatus() == OrderStatus.POOLING || o.getStatus() == OrderStatus.FAILED);
        if (hasPending) return;

        // 2. 当前巷道活跃任务必须只剩最后一个步骤
        Map<String, Long> activeTasks = activeTasksByAisle.get(aisle);
        if (activeTasks == null || activeTasks.size() != 1) return;
        String lastTaskNo = activeTasks.keySet().iterator().next();
        TaskPlan lastPlan = taskPlanStore.getPlan(lastTaskNo);
        if (lastPlan == null) return;
        if (lastPlan.getCurrentStepIndex() != lastPlan.getTotalSteps() - 1) return;
        TaskStep lastStep = lastPlan.getCurrentStep();
        if (lastStep == null) return;
        // 空闲车不能是正在执行最后一步的车（按品类比较，兼容动态品类）
        String lastClass = lastStep.getVehicleClass() != null ? lastStep.getVehicleClass()
                : (lastStep.getStepType() != null ? lastStep.getStepType().name() : null);
        if (idleAgvType.name().equals(lastClass)) return;

        // 3. 选择要预热的巷道（订单数最多，热力优先）
        String nextAisle = selectTargetAisle();
        if (nextAisle == null || nextAisle.equals(aisle)) return;

        log.info("[蓄单编排器] ⚡ 预热条件满足: 当前巷道 {} 只剩最后一步(task={}, type={}), 空闲车={}, 预热目标巷道 {}",
                aisle, lastTaskNo, lastClass != null ? lastClass : "?",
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
     * 进入等待阶段或切换到下一批活跃巷道（多巷道并发版）
     * <p>
     * 处理顺序：
     *   1. 对每个活跃巷道，若还有待编排订单（新入池/失败回滚）则继续编排
     *   2. 处理完的巷道（无待编排 + 无活跃任务）退出活跃集合
     *   3. 若活跃集合清空 → 选下一批；否则若仍有剩余配额 → 从静默巷道补充
     */
    private void enterWaitingOrSwitch() {
        if (activeAisles.isEmpty()) return;

        // 阶段1：有待编排订单的活跃巷道投递到各自执行槽（巷道间并行，失败重试只占用本巷道）
        if (pendingNextAisle == null) {
            for (String aisle : activeAisles) {
                if (hasPendingOrders(aisle)) {
                    log.info("[蓄单编排器] 巷道 {} 仍有待编排订单，投递执行槽继续编排", aisle);
                    dispatchAisleOrchestration(aisle);
                }
            }
            // 已投递的巷道仍有待编排订单，不会在阶段2被误清理；编排完成由槽回调继续收敛
        }

        // 阶段2：清理已完成的巷道（无待编排 + 无活跃任务）
        Set<String> completed = new HashSet<>();
        for (String aisle : activeAisles) {
            if (!hasPendingOrders(aisle) && getActiveTaskCount(aisle) == 0) {
                completed.add(aisle);
            }
        }
        if (completed.isEmpty()) {
            // 无巷道可清理：若配额仍有富余（典型场景：某巷道无限重试只占用自己的槽），补位
            if (activeAisles.size() < activeChannelManager.getMaxActiveChannels()) {
                refillActiveAisles();
            } else {
                log.info("[蓄单编排器] 活跃巷道均在处理中，进入等待: {}", activeAisles);
            }
            return;
        }

        for (String aisle : completed) {
            log.info("[蓄单编排器] 巷道 {} 处理完成，退出活跃集合", aisle);
            activeAisles.remove(aisle);
            activeTasksByAisle.remove(aisle);
            aisleStartTimes.remove(aisle);
        }

        // 阶段3：全部完成 → 选下一批；否则补充新巷道补足配额
        if (activeAisles.isEmpty()) {
            switchToNextBatch();
        } else {
            refillActiveAisles();
        }
    }

    /**
     * 锁定新一批活跃巷道（由 doOrchestrate / switchToNextBatch 调用）
     */
    private void lockNewBatch(List<String> selected) {
        activeAisles.addAll(selected);
        long now = System.currentTimeMillis();
        for (String aisle : selected) {
            aisleStartTimes.put(aisle, now);
        }
    }

    /**
     * 切换到下一批活跃巷道
     */
    private void switchToNextBatch() {
        // 清理全部活跃巷道状态
        activeAisles.clear();
        activeTasksByAisle.clear();
        aisleStartTimes.clear();
        activeChannelManager.reset();

        // 预热承诺的巷道优先（仅单巷道模式：即使池内已无订单，也要接管其运行中的预热任务）
        if (pendingNextAisle != null) {
            String nextAisle = pendingNextAisle;
            pendingNextAisle = null;
            lockNewBatch(Collections.singletonList(nextAisle));
            log.info("[蓄单编排器] ★ 切换到预热承诺的巷道 {}", nextAisle);
            dispatchAisleOrchestration(nextAisle);
            return;
        }

        // 检查蓄单池是否还有订单
        if (orderPoolService.getCurrentSize() == 0) {
            log.info("[蓄单编排器] 蓄单池已空，重置计时器，等待新订单");
            accumulationTimer.clear();
            return;
        }

        // 选择下一批订单数最多的巷道（前 maxActiveChannels 个）
        List<Map.Entry<String, Integer>> aisleCounts = orderPoolService.getAisleOrderCounts();
        List<String> selected = activeChannelManager.recalculate(aisleCounts);
        if (selected.isEmpty()) {
            log.info("[蓄单编排器] 无可切换巷道，重置计时器");
            accumulationTimer.clear();
            return;
        }

        lockNewBatch(selected);
        log.info("[蓄单编排器] ★ 切换到新一批活跃巷道 {}", selected);

        // 巷道间并行：新批次各巷道投递到自己的执行槽
        for (String aisle : selected) {
            dispatchAisleOrchestration(aisle);
        }

        // 编排槽完成后回调 onAisleOrchestrationDone 收敛状态机
    }

    /**
     * 补充新巷道：活跃巷道处理完后，从池内补足到 maxActiveChannels 个
     */
    private void refillActiveAisles() {
        int missing = activeChannelManager.getMaxActiveChannels() - activeAisles.size();
        if (missing <= 0) return;

        List<Map.Entry<String, Integer>> aisleCounts = orderPoolService.getAisleOrderCounts();
        if (aisleCounts.isEmpty()) return;
        // recalculate 按当前订单分布选前 N 个候选（热力加权）
        List<String> candidate = activeChannelManager.recalculate(aisleCounts);

        long now = System.currentTimeMillis();
        List<String> addedAisles = new ArrayList<>();
        for (String aisle : candidate) {
            if (addedAisles.size() >= missing) break;
            if (activeAisles.contains(aisle)) continue;
            activeAisles.add(aisle);
            aisleStartTimes.put(aisle, now);
            addedAisles.add(aisle);
            log.info("[蓄单编排器] 补充活跃巷道 {}", aisle);
        }

        // 只投递新补充的巷道：已在跑的巷道由收敛逻辑自行处理，避免反复给它打重试标记
        for (String aisle : addedAisles) {
            if (hasPendingOrders(aisle)) {
                dispatchAisleOrchestration(aisle);
            }
        }
    }

    /** 指定巷道是否还有待编排订单（POOLING 或 FAILED） */
    private boolean hasPendingOrders(String aisle) {
        List<PooledOrder> remainingOrders = orderPoolService.getOrdersByAisle(aisle);
        return remainingOrders.stream()
                .anyMatch(o -> o.getStatus() == OrderStatus.POOLING || o.getStatus() == OrderStatus.FAILED);
    }

    // ==================== 超时检查 ====================

    /**
     * 定时检查活跃巷道是否超时（每个巷道独立计时，超时踢出）
     */
    private void checkAisleTimeout() {
        if (!enabled.get()) return;
        if (activeAisles.isEmpty()) return;

        long now = System.currentTimeMillis();
        long maxWaitMs = maxWaitMinutes * 60 * 1000L;
        Set<String> timedOut = new HashSet<>();
        for (String aisle : activeAisles) {
            Long start = aisleStartTimes.get(aisle);
            if (start == null) continue;
            if (now - start > maxWaitMs) {
                timedOut.add(aisle);
            }
        }
        if (timedOut.isEmpty()) return;

        // 踢出超时巷道并清理僵尸任务记录
        for (String aisle : timedOut) {
            Map<String, Long> tasks = activeTasksByAisle.get(aisle);
            if (tasks != null) {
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
            log.warn("[蓄单编排器] ⚠ 巷道 {} 等待超过 {} 分钟，强制踢出", aisle, maxWaitMinutes);
            activeAisles.remove(aisle);
            activeTasksByAisle.remove(aisle);
            aisleStartTimes.remove(aisle);
        }

        // 提交到编排线程池执行补充/换批
        orchestrateExecutor.submit(this::forceSwitchAisle);
    }

    /**
     * 强制补充/换批（超时触发）
     */
    private void forceSwitchAisle() {
        if (!enabled.get()) return;
        if (activeAisles.isEmpty()) {
            // 全部被踢出，重新选批
            switchToNextBatch();
        } else {
            // 其余巷道继续处理，补足配额
            refillActiveAisles();
        }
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
            // 方向泛化：按注册表归一化方向编码后统一分发（自定义方向注册后蓄单池自动支持）
            String direction = directionRegistry.normalize(order.getTaskType());
            if (direction == null || !taskOrchestrator.supportedPlanDirections().contains(direction)) {
                String reason = "未知任务类型: " + order.getTaskType();
                log.error("[蓄单编排器] {}", reason);
                order.setFailReason(reason);
                order.setStatus(OrderStatus.FAILED);
                return OrchestrateResult.fail(reason);
            }
            // 出库目标位不在入池时预分配：入池即回池确认（未向 WMS 承诺 toCode），
            // 由出池编排自动分配（FREE → 借位 HAS_RACK → 失败回池重试），
            // 最终目标位通过 CREATED 状态回调下发给 WMS。
            TaskPlan plan = taskOrchestrator.buildPlan(direction, taskNo, order.getFromCode(), order.getToCode());

            if (plan != null) {
                plan.setMaxHeightOnLastStep(order.getMaxHeight(), stepBuilder);
            }

            if (plan == null) {
                String reason = taskOrchestrator.getLastFailureSummary();
                if (reason == null || reason.isEmpty() || "未知原因".equals(reason)) {
                    reason = "编排失败，无可用的 AGV / 接驳位 / 存储位资源";
                }
                log.warn("[蓄单编排器] 编排失败: {} → {}", taskNo, reason);
                // 出库目标位由编排时临时分配、未向 WMS 承诺，失败直接全量回滚本任务锁，
                // 订单回池后重新分配（缓存区无 FREE 时回池等下一轮/借位）。
                // 入库/移库的 toCode 来自 WMS 订单，同样回滚本任务锁后回池重试。
                positionService.rollbackPositionsByTaskNo(taskNo);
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
                    // 出库目标位由编排时临时分配（未预分配、未向 WMS 承诺），跳过时全量回滚本任务锁，
                    // 订单回池后等正式切换再重新分配。
                    positionService.rollbackPositionsByTaskNo(taskNo);
                    order.setStatus(OrderStatus.POOLING);
                    return OrchestrateResult.skipped();
                }
            }

            plan.setSource(order.getSource());
            if (!taskPlanStore.savePlan(plan)) {
                String reason = "任务计划持久化失败";
                log.error("[蓄单编排器] {}: {}", reason, taskNo);
                // 出库未预分配目标位（无 toCode 承诺），全量回滚本任务锁，订单回池重试。
                positionService.rollbackPositionsByTaskNo(taskNo);
                order.setFailReason(reason);
                order.setStatus(OrderStatus.FAILED);
                return OrchestrateResult.fail(reason);
            }

            TaskStep firstStep = plan.getAllSteps().get(0);
            agvTaskQueue.submit(firstStep.getVehicleClass(), firstStep);

            order.setStatus(OrderStatus.ORCHESTRATED);
            log.info("[蓄单编排器] 编排成功 ✓ taskNo={}, type={}, steps={}",
                    taskNo, plan.getTaskType(), plan.getTotalSteps());
            return OrchestrateResult.success();

        } catch (Exception e) {
            String reason = "编排异常: " + e.getMessage();
            log.error("[蓄单编排器] 编排异常: {}", taskNo, e);
            try {
                // 出库未预分配目标位（无 toCode 承诺），异常时全量回滚本任务锁，订单回池重试。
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

        // 关闭时清理活跃巷道状态，避免残留
        if (old && !enabled) {
            activeAisles.clear();
            pendingNextAisle = null;
            activeTasksByAisle.clear();
            aisleStartTimes.clear();
            activeChannelManager.reset();
            if (accumulationTimer != null) {
                accumulationTimer.clear();
            }
            log.info("[蓄单编排器] 蓄单池已关闭，活跃巷道状态已清理");
        }
    }

    public boolean isEnabled() {
        return enabled.get();
    }

    public boolean isOrchestrating() {
        // 调度线程本身只做分发（快速返回），真实编排在进行中以各巷道执行槽为准
        return orchestrating.get() || !aisleInFlight.isEmpty();
    }

    public OrchestrateStats getLastStats() {
        return lastStats;
    }

    /** 获取当前活跃巷道集合（只读视图） */
    public Set<String> getActiveAisles() {
        return Collections.unmodifiableSet(activeAisles);
    }

    /** 获取当前处理巷道（主活跃巷道，兼容旧接口；无则 null） */
    public String getCurrentAisle() {
        if (activeAisles.isEmpty()) return null;
        return activeAisles.iterator().next();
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

    /**
     * 分段等待下一次重试时刻：每 200ms 探一次该巷道是否还有待编排订单。
     * <p>
     * 池内订单被取消/清空后能立即结束等待（不必等满整个重试间隔），
     * 避免界面上仍显示"下次重试"倒计时、迟迟不回到待命。
     */
    private void awaitRetrySlot(String aisle, long millis) {
        long end = System.currentTimeMillis() + millis;
        while (true) {
            long left = end - System.currentTimeMillis();
            if (left <= 0) return;
            sleep(Math.min(left, 200));
            if (Thread.currentThread().isInterrupted()) return;
            if (!hasPendingOrders(aisle)) return;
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
