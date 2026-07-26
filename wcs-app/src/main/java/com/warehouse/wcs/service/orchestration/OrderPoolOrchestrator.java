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

    /** 是否正在连续处理中 */
    private final AtomicBoolean continuousProcessing = new AtomicBoolean(false);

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

        // 3. 编排完成后处理 - 根据新需求修改
        // 新需求：处理完一个巷道后立即切换到下一个订单最多的巷道，直到所有巷道都处理完毕
        // 失败订单立即重试，无需等待倒计时
        int remaining = orderPoolService.getCurrentSize();
        if (remaining == 0) {
            // 池已空，清空活跃通道状态 + 还原计时器为就绪状态，等待下次入池重新触发
            activeChannelManager.reset();
            if (accumulationTimer != null) {
                accumulationTimer.clear();
            }
            log.info("[蓄单编排器] 蓄单池已清空，活跃通道已重置，计时器已还原，等待新订单触发");
        } else {
            // 池中还有订单，开始连续处理循环
            startContinuousProcessing();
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

            if (plan != null) {
                // 入库单：将蓄单池保存的最大堆高写入最后一步（CARRY）
                plan.setMaxHeightOnLastStep(order.getMaxHeight());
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

            // 保存并提交（蓄单池订单携带来源，来自 WMS 的才回调）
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
        // 手动触发时清空倒计时，让 GUI 立即显示"就绪"状态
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

    // ==================== 连续处理循环（新需求） ====================

    /**
     * 启动连续处理循环
     * 倒计时结束后调用，持续处理直到所有巷道订单处理完毕
     */
    private void startContinuousProcessing() {
        if (!continuousProcessing.compareAndSet(false, true)) {
            log.info("[蓄单编排器] 连续处理已在运行中，跳过重复启动");
            return;
        }

        orchestrateExecutor.submit(() -> {
            try {
                log.info("[蓄单编排器] ========== 开始连续处理循环 ==========");
                mainProcessingLoop();
            } catch (Exception e) {
                log.error("[蓄单编排器] 连续处理循环异常", e);
            } finally {
                continuousProcessing.set(false);
                log.info("[蓄单编排器] ========== 连续处理循环结束 ==========");
            }
        });
    }

    /**
     * 主处理循环
     */
    private void mainProcessingLoop() {
        int loopCount = 0;
        long loopStartTime = System.currentTimeMillis();

        while (true) {
            loopCount++;
            
            // 1. 检查蓄单池是否为空
            if (orderPoolService.getCurrentSize() == 0) {
                log.info("[蓄单编排器] 蓄单池已空，结束连续处理循环");
                activeChannelManager.reset();
                if (accumulationTimer != null) {
                    accumulationTimer.clear();
                }
                break;
            }

            // 2. 找到订单数最多的巷道，考虑热力巷道优先
            List<Map.Entry<String, Integer>> aisleCounts = orderPoolService.getAisleOrderCounts();
            if (aisleCounts.isEmpty()) {
                log.warn("[蓄单编排器] 获取巷道订单数失败，等待后重试");
                sleep(3000);
                continue;
            }

            // 应用热力巷道优先逻辑
            String targetAisle = selectTargetAisleWithHotPriority(aisleCounts);
            int orderCount = 0;
            for (Map.Entry<String, Integer> entry : aisleCounts) {
                if (entry.getKey().equals(targetAisle)) {
                    orderCount = entry.getValue();
                    break;
                }
            }
            
            log.info("[蓄单编排器] 第{}轮处理，选择巷道 {}（订单数={}）", 
                    loopCount, targetAisle, orderCount);

            // 3. 将当前处理巷道设置为活跃巷道，以便GUI显示
            setCurrentAisleAsActive(targetAisle);

            // 4. 处理该巷道内所有订单
            processSingleAisleCompletely(targetAisle);

            // 5. 巷道处理完成后短暂延迟，然后继续循环
            log.info("[蓄单编排器] 巷道 {} 处理完成，等待3秒后检查下一个巷道", targetAisle);
            sleep(3000);
        }

        long totalDuration = System.currentTimeMillis() - loopStartTime;
        log.info("[蓄单编排器] 连续处理循环结束，共处理 {} 轮，总耗时 {}ms", loopCount, totalDuration);
    }

    /**
     * 将当前处理的巷道设置为活跃巷道，以便在GUI上显示
     * 使用完整的巷道订单统计，让ActiveChannelManager处理热力巷道逻辑
     */
    private void setCurrentAisleAsActive(String aisle) {
        try {
            // 获取完整的巷道订单统计
            List<Map.Entry<String, Integer>> aisleCounts = orderPoolService.getAisleOrderCounts();
            
            if (aisleCounts.isEmpty()) {
                // 如果没有统计数据，创建一个只包含当前巷道的列表
                List<Map.Entry<String, Integer>> singleAisleCount = new ArrayList<>();
                singleAisleCount.add(new AbstractMap.SimpleEntry<>(aisle, 1));
                aisleCounts = singleAisleCount;
            }
            
            // 调用recalculate设置活跃巷道，ActiveChannelManager会自动处理热力巷道逻辑
            List<String> activeAisles = activeChannelManager.recalculate(aisleCounts);
            log.info("[蓄单编排器] 设置巷道 {} 为活跃巷道，GUI将显示为高亮，活跃巷道列表: {}", 
                    aisle, activeAisles);
            
        } catch (Exception e) {
            log.warn("[蓄单编排器] 设置活跃巷道失败: {}", aisle, e);
        }
    }

    /**
     * 处理单个巷道内的所有订单
     * 解决订单处理顺序问题：使用更简单直接的循环处理方式
     */
    private void processSingleAisleCompletely(String aisle) {
        log.info("[蓄单编排器] 开始处理巷道 {} 的所有订单", aisle);
        
        int processedCount = 0;
        int successCount = 0;
        int failCount = 0;
        int consecutiveEmptyCount = 0;
        final int MAX_CONSECUTIVE_EMPTY = 5;
        
        while (true) {
            // 1. 从巷道取出一个订单
            PooledOrder order = orderPoolService.pollByAisle(aisle);
            
            if (order == null) {
                // 巷道可能为空，检查是否真的没有订单了
                consecutiveEmptyCount++;
                if (consecutiveEmptyCount >= MAX_CONSECUTIVE_EMPTY) {
                    // 连续多次尝试都为空，认为巷道已处理完成
                    log.info("[蓄单编排器] 巷道 {} 订单处理完成，成功: {}，失败: {}", 
                            aisle, successCount, failCount);
                    
                    // 巷道处理完成后，检查该巷道是否还有订单
                    // 如果没有订单了，就重置活跃巷道状态
                    checkAndClearActiveAisle(aisle);
                    return;
                }
                
                // 短暂等待后重试
                sleep(1000);
                continue;
            }
            
            // 重置连续为空计数
            consecutiveEmptyCount = 0;
            processedCount++;
            String taskNo = order.getTaskNo();
            
            // 2. 尝试编排订单
            OrchestrateResult result = orchestrateSingle(order);
            
            if (result.success) {
                // 编排成功
                orderPoolService.confirmOrchestration(taskNo);
                successCount++;
                log.info("[蓄单编排器] 巷道 {} 订单 {} 编排成功 (第 {} 个成功订单)", 
                        aisle, taskNo, successCount);
                
                // 成功后可立即处理下一个订单，不需要延迟
            } else {
                // 编排失败
                failCount++;
                log.warn("[蓄单编排器] 巷道 {} 订单 {} 编排失败，原因: {}", 
                        aisle, taskNo, result.failReason);
                
                // 失败订单放回蓄单池重试
                orderPoolService.rollbackOrchestration(taskNo);
                
                // 失败后短暂延迟（避免立即重试可能还是失败）
                sleep(1000);
            }
            
            // 3. 安全阀：防止无限循环
            if (processedCount > 1000) {
                log.warn("[蓄单编排器] 巷道 {} 已处理 {} 个订单，强制结束巷道处理", 
                        aisle, processedCount);
                break;
            }
            
            // 4. 处理完一个订单后短暂延迟，避免CPU忙等待
            sleep(500);
        }
    }

    /**
     * 检查并清除已处理完成的巷道活跃状态
     */
    private void checkAndClearActiveAisle(String aisle) {
        try {
            // 检查该巷道是否还有订单
            List<Map.Entry<String, Integer>> aisleCounts = orderPoolService.getAisleOrderCounts();
            boolean hasOrdersInAisle = aisleCounts.stream()
                    .anyMatch(e -> e.getKey().equals(aisle) && e.getValue() > 0);
            
            if (!hasOrdersInAisle) {
                // 如果巷道已无订单，重置活跃巷道状态
                activeChannelManager.reset();
                log.info("[蓄单编排器] 巷道 {} 已无订单，重置活跃巷道状态", aisle);
            }
        } catch (Exception e) {
            log.warn("[蓄单编排器] 检查巷道状态失败: {}", aisle, e);
        }
    }

    /**
     * 选择目标巷道，考虑热力巷道优先
     * 如果热力巷道功能启用，则优先选择热力巷道中订单数最多的
     * 否则选择所有巷道中订单数最多的
     */
    private String selectTargetAisleWithHotPriority(List<Map.Entry<String, Integer>> aisleCounts) {
        if (sceneRouter == null || !sceneRouter.isHotAisleEnabled()) {
            // 热力巷道功能未启用，直接返回订单数最多的巷道
            return aisleCounts.get(0).getKey();
        }

        // 找出所有热力巷道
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
            // 有热力巷道，选择热力巷道中订单数最多的
            log.debug("[蓄单编排器] 热力巷道优先，候选热力巷道: {}", 
                    hotAisles.stream().map(e -> e.getKey() + "(" + e.getValue() + ")").collect(java.util.stream.Collectors.joining(", ")));
            return hotAisles.get(0).getKey();
        } else {
            // 没有热力巷道，选择所有巷道中订单数最多的
            log.debug("[蓄单编排器] 无热力巷道，选择订单数最多的巷道");
            return aisleCounts.get(0).getKey();
        }
    }

    /**
     * 安全睡眠方法
     */
    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("[蓄单编排器] 睡眠被中断");
        }
    }
}
