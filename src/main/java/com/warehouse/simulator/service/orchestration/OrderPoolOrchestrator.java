package com.warehouse.simulator.service.orchestration;

import com.warehouse.simulator.model.PooledOrder;
import com.warehouse.simulator.model.PooledOrder.OrderStatus;
import com.warehouse.simulator.model.TaskPlan;
import com.warehouse.simulator.model.TaskStep;
import com.warehouse.simulator.queue.AgvTaskQueue;
import com.warehouse.simulator.service.pool.OrderPoolService;
import com.warehouse.simulator.service.pool.AccumulationTimer;
import com.warehouse.simulator.service.pool.ActiveChannelManager;
import com.warehouse.simulator.service.task.TaskPlanStore;
import com.warehouse.simulator.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 蓄单池编排调度器（Spring Bean）
 *
 * 职责：
 *   1. 接收蓄单池倒计时结束信号
 *   2. 计算活跃通道，按通道顺序从蓄单池取单
 *   3. 逐个调用 TaskOrchestrator 进行编排
 *   4. 编排成功 → 保存 TaskPlan + 提交 AGV 队列
 *   5. 编排失败 → 记录失败，继续下一个（容错，不阻断）
 *   6. 支持开关控制、手动触发
 *
 * 线程模型：
 *   - 倒计时回调在 accumulation-timer 线程执行
 *   - 编排任务在独立线程池执行，避免阻塞 timer
 */
@Component
public class OrderPoolOrchestrator {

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

    /** 编排执行线程池 */
    private final ExecutorService orchestrateExecutor;

    /** 是否正在编排中（防止并发触发） */
    private final AtomicBoolean orchestrating = new AtomicBoolean(false);

    /** 本轮编排统计 */
    private volatile OrchestrateStats lastStats = new OrchestrateStats();

    public OrderPoolOrchestrator(
            OrderPoolService orderPoolService,
            AccumulationTimer accumulationTimer,
            ActiveChannelManager activeChannelManager,
            TaskOrchestrator taskOrchestrator,
            TaskPlanStore taskPlanStore,
            AgvTaskQueue agvTaskQueue,
            PositionService positionService,
            SceneRouter sceneRouter,
            @Value("${wcs.order-pool.enabled:false}") boolean enabled) {
        this.orderPoolService = orderPoolService;
        this.accumulationTimer = accumulationTimer;
        this.activeChannelManager = activeChannelManager;
        this.taskOrchestrator = taskOrchestrator;
        this.taskPlanStore = taskPlanStore;
        this.agvTaskQueue = agvTaskQueue;
        this.positionService = positionService;
        this.sceneRouter = sceneRouter;
        this.enabled = new AtomicBoolean(enabled);

        this.orchestrateExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "order-pool-orchestrator");
            t.setDaemon(true);
            return t;
        });

        log.info("[蓄单编排器] 初始化完成，开关状态={}", enabled);
    }

    @PostConstruct
    public void init() {
        // 注册倒计时回调
        accumulationTimer.setOnTimeoutCallback(this::onAccumulationTimeout);
    }

    // ==================== 核心编排流程 ====================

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
     * 执行一轮编排
     */
    public void doOrchestrate() {
        long startTime = System.currentTimeMillis();
        int total = orderPoolService.getCurrentSize();
        int successCount = 0;
        int failCount = 0;
        List<Map.Entry<String, String>> failDetails = new ArrayList<>();

        log.info("[蓄单编排器] ========== 开始编排轮次，池内订单={} ==========", total);

        // 1. 获取当前活跃通道（不重新计算，保持锁定）
        // 活跃通道在蓄单周期内不变，倒计时结束直接编排已有的活跃通道
        List<String> activeAisles = activeChannelManager.getActiveChannels();
        if (activeAisles.isEmpty()) {
            // 首次或异常场景（无活跃通道），尝试重新计算
            List<Map.Entry<String, Integer>> aisleCounts = orderPoolService.getAisleOrderCounts();
            activeAisles = activeChannelManager.recalculate(aisleCounts);
        }

        if (activeAisles.isEmpty()) {
            log.info("[蓄单编排器] 无活跃通道，跳过编排");
            lastStats = new OrchestrateStats(0, 0, 0, 0, System.currentTimeMillis() - startTime);
            return;
        }

        log.info("[蓄单编排器] 当前活跃通道（锁定）: {}", activeAisles);

        // 2. 热力巷道优先：确保热力巷道排在活跃通道队列最前面（二次保障）
        //    即使 activeChannelManager 缓存了旧顺序，编排时仍强制热力巷道优先取单
        if (sceneRouter != null && sceneRouter.isHotAisleEnabled()) {
            List<String> sorted = new ArrayList<>(activeAisles);
            sorted.sort((a, b) -> {
                boolean aHot = sceneRouter.isHotAisle(a);
                boolean bHot = sceneRouter.isHotAisle(b);
                if (aHot && !bHot) return -1;
                if (!aHot && bHot) return 1;
                return 0; // 同为热力或同为非热力，保持原顺序
            });
            activeAisles = sorted;
            log.debug("[蓄单编排器] 热力巷道优先排序后: {}", activeAisles);
        }

        // 3. 按通道顺序取单并编排
        // 策略：先按活跃通道顺序，每个通道内按优先级+入池时间排序取单
        // 注意：先把该通道所有订单一次性移入暂存区，再逐个编排。
        // 这样编排失败回滚后，不会在同一轮中再次取到该订单（避免死循环）。
        for (String aisle : activeAisles) {
            List<PooledOrder> batch = new ArrayList<>();
            PooledOrder order;
            while ((order = orderPoolService.pollByAisle(aisle)) != null) {
                batch.add(order);
            }
            for (PooledOrder o : batch) {
                OrchestrateResult result = orchestrateSingle(o);
                if (result.success) {
                    orderPoolService.confirmOrchestration(o.getTaskNo());
                    successCount++;
                } else {
                    orderPoolService.rollbackOrchestration(o.getTaskNo());
                    failCount++;
                    // 收集失败原因（直接从返回值获取，避免竞态）
                    failDetails.add(new AbstractMap.SimpleEntry<>(o.getTaskNo(), result.failReason));
                }
            }
        }

        long duration = System.currentTimeMillis() - startTime;
        lastStats = new OrchestrateStats(total, successCount, failCount,
                orderPoolService.getCurrentSize(), duration, failDetails);

        log.info("[蓄单编排器] ========== 编排轮次完成，成功={}，失败={}，剩余={}，耗时={}ms ==========",
                successCount, failCount, lastStats.remainingCount, duration);

        // 3. 编排完成后处理
        // 原则：活跃通道在蓄单周期内应保持固定，编排失败回滚的订单不应触发通道重新洗牌
        int remaining = orderPoolService.getCurrentSize();
        if (remaining == 0) {
            // 池已空，清空活跃通道状态 + 还原计时器为就绪状态，等待下次入池重新触发
            activeChannelManager.reset();
            if (accumulationTimer != null) {
                accumulationTimer.clear();
            }
            log.info("[蓄单编排器] 蓄单池已清空，活跃通道已重置，计时器已还原，等待新订单触发");
        } else if (failCount > 0) {
            // 有失败回滚订单 → 保持当前活跃通道不变，仅重启倒计时重试
            if (accumulationTimer != null) {
                accumulationTimer.reset();
            }
            log.info("[蓄单编排器] 本轮有 {} 个失败订单已回滚，保持活跃通道={} 不变，重启倒计时重试",
                    failCount, activeAisles);
        } else {
            // 全部成功且池中还有剩余 → 静默通道可能有新订单，可以重新计算
            List<Map.Entry<String, Integer>> newCounts = orderPoolService.getAisleOrderCounts();
            List<String> newActive = activeChannelManager.recalculate(newCounts);
            if (!newActive.isEmpty() && accumulationTimer != null) {
                accumulationTimer.reset();
                log.info("[蓄单编排器] 全部编排成功，已启动新一轮蓄单倒计时，活跃通道={}", newActive);
            } else {
                log.info("[蓄单编排器] 蓄单池已空或暂无活跃通道，不启动倒计时");
            }
        }
    }

    /**
     * 编排结果
     */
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

    /**
     * 编排单个订单
     *
     * @return 编排结果（成功/失败 + 失败原因）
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

            if (plan == null) {
                // 优先取 TaskOrchestrator 记录的详细原因，兜底为通用描述
                String reason = taskOrchestrator.getLastFailureSummary();
                if (reason == null || reason.isEmpty() || "未知原因".equals(reason)) {
                    reason = "编排失败，无可用的 AGV / 接驳位 / 存储位资源";
                }
                log.warn("[蓄单编排器] 编排失败: {} → {}", taskNo, reason);
                order.setFailReason(reason);
                order.setStatus(OrderStatus.FAILED);
                return OrchestrateResult.fail(reason);
            }

            // 保存并提交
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
            // 异常时尝试回滚资源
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
     * 手动强制触发一轮编排（GUI 或 API 调用）
     */
    public void forceOrchestrate() {
        log.info("[蓄单编排器] 收到手动触发编排请求");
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

    /**
     * 开关控制
     */
    public void setEnabled(boolean enabled) {
        this.enabled.set(enabled);
        log.info("[蓄单编排器] 开关状态={}", enabled);
    }

    public boolean isEnabled() {
        return enabled.get();
    }

    /**
     * 是否正在编排中
     */
    public boolean isOrchestrating() {
        return orchestrating.get();
    }

    /**
     * 获取上轮编排统计
     */
    public OrchestrateStats getLastStats() {
        return lastStats;
    }

    // ==================== 统计类 ====================

    public static class OrchestrateStats {
        public final int totalCount;
        public final int successCount;
        public final int failCount;
        public final int remainingCount;
        public final long durationMs;
        /** 最近一批编排失败的详情列表（taskNo → 失败原因） */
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
