package com.warehouse.wcs.service.pool;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.entity.PooledOrderEntity;
import com.warehouse.wcs.mapper.LocationMapper;
import com.warehouse.wcs.mapper.PooledOrderMapper;
import com.warehouse.wcs.model.PooledOrder;
import com.warehouse.wcs.model.PooledOrder.OrderStatus;
import com.warehouse.wcs.event.PoolStatusChangedEvent;
import com.warehouse.wcs.spi.OrderAddedListener;
import com.warehouse.wcs.spi.PositionRollback;
import com.warehouse.wcs.spi.PoolStateProvider;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Collectors;

/**
 * 蓄单池服务（Spring Bean）
 *
 * 核心职责：
 *   1. 接收 WMS 订单入池，按通道（巷道）分组存储
 *   2. 支持按通道顺序取出订单进行编排
 *   3. 支持订单取消、查询、统计
 *   4. 线程安全：读写锁保护内部状态
 *   5. 持久化：订单入池即写库，重启后自动恢复 POOLING 状态订单
 *
 * 蓄单对象：仅入库/出库订单（不含补空架）
 * 通道定义：storageAisleCode（仓储位所在巷道）
 */
@Component
public class OrderPoolService implements PoolStateProvider {

    private static final Logger log = LoggerFactory.getLogger(OrderPoolService.class);

    private PooledOrderMapper pooledOrderMapper;
    private LocationMapper locationMapper;
    private AccumulationTimer accumulationTimer;
    private PositionRollback positionRollback;
    private OrderAddedListener orderAddedListener;
    private ApplicationEventPublisher eventPublisher;

    /** 蓄单池：key=taskNo, value=PooledOrder */
    private final Map<String, PooledOrder> orderMap = new ConcurrentHashMap<>();

    /** 按通道分组的订单索引：key=aisleCode, value=有序订单列表（按优先级+入池时间排序） */
    private final Map<String, List<PooledOrder>> aisleIndex = new ConcurrentHashMap<>();

    /** 保护 aisleIndex 的读写锁（orderMap 用 ConcurrentHashMap 已线程安全） */
    private final ReentrantReadWriteLock indexLock = new ReentrantReadWriteLock();

    /** 已出池、正在编排中的订单暂存区（编排成功/失败后从这里移除） */
    private final Map<String, PooledOrder> orchestratingMap = new ConcurrentHashMap<>();

    /** 最近取消的订单缓存（用于回调WMS时获取订单信息，获取后自动移除） */
    private final Map<String, PooledOrder> cancelledOrderCache = new ConcurrentHashMap<>();

    /** 入池订单总数（累计，含已出池） */
    private volatile long totalPooledCount = 0;

    /** 全巷道编码缓存（启动时从 t_location 查询一次，之后只读） */
    private volatile List<String> cachedAllAisleCodes;

    @Autowired
    public void setPooledOrderMapper(PooledOrderMapper pooledOrderMapper) {
        this.pooledOrderMapper = pooledOrderMapper;
    }

    @Autowired(required = false)
    public void setLocationMapper(LocationMapper locationMapper) {
        this.locationMapper = locationMapper;
    }

    @Autowired(required = false)
    public void setAccumulationTimer(AccumulationTimer accumulationTimer) {
        this.accumulationTimer = accumulationTimer;
    }

    @Autowired(required = false)
    public void setPositionRollback(PositionRollback positionRollback) {
        this.positionRollback = positionRollback;
    }

    @Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    public void setOrderAddedListener(OrderAddedListener listener) {
        this.orderAddedListener = listener;
    }

    @Autowired
    public void setEventPublisher(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    // ==================== 启动恢复 ====================

    /**
     * 启动时一次性加载全巷道编码（从 t_location 去重查询），后续直接读缓存
     */
    @PostConstruct
    public void loadAisleCodes() {
        if (locationMapper != null) {
            try {
                cachedAllAisleCodes = locationMapper.selectDistinctAisleCodes();
                log.info("[蓄单池] 已缓存全巷道编码 {} 条: {}",
                        cachedAllAisleCodes != null ? cachedAllAisleCodes.size() : 0,
                        cachedAllAisleCodes);
            } catch (Exception e) {
                log.warn("[蓄单池] 全巷道编码加载失败，将仅显示有订单的巷道", e);
                cachedAllAisleCodes = Collections.emptyList();
            }
        } else {
            cachedAllAisleCodes = Collections.emptyList();
        }
    }

    /**
     * 启动时从数据库恢复尚未编排的订单（POOLING 状态）
     */
    @PostConstruct
    public void restoreFromDb() {
        if (pooledOrderMapper == null) {
            log.warn("[蓄单池] PooledOrderMapper 未注入，跳过数据库恢复");
            return;
        }

        try {
            LambdaQueryWrapper<PooledOrderEntity> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(PooledOrderEntity::getStatus, OrderStatus.POOLING.name());
            List<PooledOrderEntity> entities = pooledOrderMapper.selectList(wrapper);

            if (entities == null || entities.isEmpty()) {
                log.info("[蓄单池] 数据库中无待恢复订单");
                return;
            }

            int restored = 0;
            for (PooledOrderEntity e : entities) {
                PooledOrder order = new PooledOrder(
                        e.getTaskNo(), e.getTaskType(),
                        e.getFromCode(), e.getToCode(),
                        e.getStorageAisleCode(), e.getPriority(),
                        e.getCreateTime(), OrderStatus.valueOf(e.getStatus()),
                        TaskSource.WMS, e.getMaxHeight()
                );
                // 直接放入内存，不再写库（已在库中）
                if (orderMap.putIfAbsent(order.getTaskNo(), order) == null) {
                    indexLock.writeLock().lock();
                    try {
                        aisleIndex.computeIfAbsent(order.getStorageAisleCode(), k -> new ArrayList<>()).add(order);
                        sortAisleList(order.getStorageAisleCode());
                    } finally {
                        indexLock.writeLock().unlock();
                    }
                    totalPooledCount++;
                    restored++;
                }
            }

            log.info("[蓄单池] 从数据库恢复 {} 个订单，池内总数={}", restored, orderMap.size());

            // 恢复后若池中有订单，启动倒计时
            if (restored > 0 && accumulationTimer != null) {
                accumulationTimer.reset();
                log.info("[蓄单池] 已启动蓄单倒计时");
            }
        } catch (Exception ex) {
            log.error("[蓄单池] 数据库恢复失败，将以空池启动", ex);
        }
    }

    // ==================== 查询 ====================

    /** 当前池内订单数 */
    public int getCurrentSize() {
        return orderMap.size();
    }

    /** 累计入池数 */
    public long getTotalPooledCount() {
        return totalPooledCount;
    }

    // ==================== WebSocket 事件推送 ====================

    private void publishPoolEvent(PoolStatusChangedEvent.Action action, String taskNo, String aisleCode) {
        if (eventPublisher == null) return;
        try {
            eventPublisher.publishEvent(new PoolStatusChangedEvent(action, taskNo, aisleCode, orderMap.size()));
        } catch (Exception e) {
            log.warn("[蓄单池] WebSocket 事件推送失败: action={}, taskNo={}", action, taskNo, e.getMessage());
        }
    }

    // ==================== 入池 ====================

    /**
     * 订单入池
     *
     * @return true=入池成功, false=任务号已存在（重复）
     */
    public boolean addOrder(PooledOrder order) {
        // 记录入池前池是否为空（必须在 put 之前判断，用于控制倒计时启动）
        boolean wasEmpty = orderMap.isEmpty();

        if (orderMap.putIfAbsent(order.getTaskNo(), order) != null) {
            log.warn("[蓄单池] 任务号重复，拒绝入池: {}", order.getTaskNo());
            return false;
        }

        indexLock.writeLock().lock();
        try {
            aisleIndex.computeIfAbsent(order.getStorageAisleCode(), k -> new ArrayList<>()).add(order);
            sortAisleList(order.getStorageAisleCode());
        } finally {
            indexLock.writeLock().unlock();
        }

        // 持久化到数据库（异步容错：失败不影响内存状态）
        saveToDb(order);

        // ── 倒计时控制 ──
        // 原则：
        // 1. 池原本为空时，第一个订单入池启动倒计时
        // 2. 倒计时期间新订单入池不重置
        // 3. 倒计时结束后开始处理，直到所有巷道订单处理完毕
        if (accumulationTimer != null && wasEmpty && !accumulationTimer.isCounting()) {
            accumulationTimer.reset();
            log.info("[蓄单池] 首个订单入池，启动倒计时，{}秒后开始处理",
                    accumulationTimer.getAccumulationSeconds());
        }

        totalPooledCount++;
        log.info("[蓄单池] 订单入池 ✓ taskNo={}, aisle={}, priority={}, 池内总数={}",
                order.getTaskNo(), order.getStorageAisleCode(), order.getPriority(), orderMap.size());

        // 通知编排器：有新订单入池（如果属于当前处理巷道则触发继续编排）
        if (orderAddedListener != null) {
            try {
                orderAddedListener.onOrderAdded(order);
            } catch (Exception ex) {
                log.warn("[蓄单池] 订单入池通知异常: taskNo={}", order.getTaskNo(), ex);
            }
        }

        // 推送 WebSocket 事件
        publishPoolEvent(PoolStatusChangedEvent.Action.ORDER_ADDED, order.getTaskNo(), order.getStorageAisleCode());

        return true;
    }

    /**
     * 批量订单入池（WMS 批量推送时使用）
     */
    public int addOrders(List<PooledOrder> orders) {
        int success = 0;
        for (PooledOrder order : orders) {
            if (addOrder(order)) {
                success++;
            }
        }
        return success;
    }

    // ==================== 出池 ====================

    /**
     * 按通道取出下一个待编排订单（FIFO + 优先级）
     * <p>
     * 订单被移入 orchestratingMap 暂存区，等待编排结果确认：
     * - 编排成功 → 调用 {@link #confirmOrchestration(String)}
     * - 编排失败 → 调用 {@link #rollbackOrchestration(String)}
     *
     * @param aisleCode 通道编码
     * @return 订单，无可用返回 null
     */
    public PooledOrder pollByAisle(String aisleCode) {
        indexLock.writeLock().lock();
        try {
            List<PooledOrder> list = aisleIndex.get(aisleCode);
            if (list == null || list.isEmpty()) {
                if (list != null) {
                    aisleIndex.remove(aisleCode);  // 清理空列表残留
                }
                return null;
            }

            // 找到第一个可编排订单（POOLING 或 FAILED 重试）
            Iterator<PooledOrder> it = list.iterator();
            while (it.hasNext()) {
                PooledOrder order = it.next();
                if (order.getStatus() == OrderStatus.POOLING || order.getStatus() == OrderStatus.FAILED) {
                    order.setStatus(OrderStatus.ORCHESTRATING);
                    it.remove();
                    orderMap.remove(order.getTaskNo());
                    // 列表已空则清理键，避免 getAisleOrderCounts() 返回 0 订单通道
                    if (list.isEmpty()) {
                        aisleIndex.remove(aisleCode);
                    }
                    // 移入暂存区，等待编排结果确认（不删除数据库）
                    orchestratingMap.put(order.getTaskNo(), order);
                    log.info("[蓄单池] 订单出池 → 编排 taskNo={}, aisle={}, 池内剩余={}, 暂存区={}",
                            order.getTaskNo(), aisleCode, orderMap.size(), orchestratingMap.size());
                    return order;
                }
            }
            // 列表中没有可编排订单（异常状态），清理
            aisleIndex.remove(aisleCode);
            return null;
        } finally {
            indexLock.writeLock().unlock();
        }
    }

    /**
     * 按通道取出下一个待编排订单（FIFO + 优先级），仅返回满足匹配条件的订单
     * <p>
     * 语义与 {@link #pollByAisle(String)} 一致，但跳过不匹配的订单继续向后查找，
     * 用于巷道预热等按任务类型定向取单的场景。
     *
     * @param aisleCode 通道编码
     * @param matcher   匹配条件（null 时退化为 pollByAisle）
     * @return 匹配的订单，无可用返回 null
     */
    public PooledOrder pollByAisleMatching(String aisleCode, java.util.function.Predicate<PooledOrder> matcher) {
        if (matcher == null) {
            return pollByAisle(aisleCode);
        }
        indexLock.writeLock().lock();
        try {
            List<PooledOrder> list = aisleIndex.get(aisleCode);
            if (list == null || list.isEmpty()) {
                if (list != null) {
                    aisleIndex.remove(aisleCode);  // 清理空列表残留
                }
                return null;
            }

            // 找到第一个满足匹配条件且可编排的订单（POOLING 或 FAILED 重试）
            Iterator<PooledOrder> it = list.iterator();
            while (it.hasNext()) {
                PooledOrder order = it.next();
                if (order.getStatus() == OrderStatus.POOLING || order.getStatus() == OrderStatus.FAILED) {
                    if (!matcher.test(order)) {
                        continue;  // 类型不匹配，跳过继续向后查找
                    }
                    order.setStatus(OrderStatus.ORCHESTRATING);
                    it.remove();
                    orderMap.remove(order.getTaskNo());
                    // 列表已空则清理键，避免 getAisleOrderCounts() 返回 0 订单通道
                    if (list.isEmpty()) {
                        aisleIndex.remove(aisleCode);
                    }
                    // 移入暂存区，等待编排结果确认（不删除数据库）
                    orchestratingMap.put(order.getTaskNo(), order);
                    log.info("[蓄单池] 订单出池(定向) → 编排 taskNo={}, aisle={}, 池内剩余={}, 暂存区={}",
                            order.getTaskNo(), aisleCode, orderMap.size(), orchestratingMap.size());
                    return order;
                }
            }
            // 列表中没有可编排订单（异常状态）时才清理键。
            // 注意：不能仅因"没有匹配 matcher 的订单"就删除键 —— 被 matcher 跳过的订单
            // 仍是合法的 POOLING/FAILED 待编排订单，若删键会导致订单滞留 orderMap 却不在
            // aisleIndex（幽灵订单），selectTargetAisle/getAisleOrderCounts 将永远看不到它。
            boolean hasEligible = false;
            for (PooledOrder o : list) {
                if (o.getStatus() == OrderStatus.POOLING || o.getStatus() == OrderStatus.FAILED) {
                    hasEligible = true;
                    break;
                }
            }
            if (!hasEligible) {
                aisleIndex.remove(aisleCode);
            }
            return null;
        } finally {
            indexLock.writeLock().unlock();
        }
    }

    /**
     * 确认编排成功：从暂存区彻底移除订单
     */
    public void confirmOrchestration(String taskNo) {
        PooledOrder order = orchestratingMap.remove(taskNo);
        if (order == null) {
            log.warn("[蓄单池] 确认编排成功时找不到暂存订单: {}", taskNo);
            return;
        }
        order.setStatus(OrderStatus.ORCHESTRATED);
        // 从数据库删除（已编排完成，不再保留）
        deleteFromDb(taskNo);
        log.info("[蓄单池] 订单编排确认成功，已彻底移除 taskNo={}", taskNo);
    }

    /**
     * 编排失败回滚：将订单从暂存区恢复回蓄单池
     */
    public void rollbackOrchestration(String taskNo) {
        PooledOrder order = orchestratingMap.remove(taskNo);
        if (order == null) {
            log.warn("[蓄单池] 回滚时找不到暂存订单: {}", taskNo);
            return;
        }
        // 保留 orchestrateSingle() 已设置的 FAILED 状态和 failReason，不再覆盖为 POOLING

        // 恢复回内存池
        if (orderMap.putIfAbsent(taskNo, order) != null) {
            log.error("[蓄单池] 回滚时发现订单已在池中（异常）taskNo={}", taskNo);
            return;
        }

        indexLock.writeLock().lock();
        try {
            // 失败回滚的订单追加到列表末尾，不参与 sortAisleList 重排，
            // 确保同巷道的其他 POOLING 订单优先被编排，避免失败订单"饿死"后续订单
            aisleIndex.computeIfAbsent(order.getStorageAisleCode(), k -> new ArrayList<>()).add(order);
        } finally {
            indexLock.writeLock().unlock();
        }

        log.info("[蓄单池] 订单编排失败，已回滚到蓄单池 taskNo={}, aisle={}, 池内总数={}",
                taskNo, order.getStorageAisleCode(), orderMap.size());
    }

    /**
     * 按活跃通道列表依次取单，每个通道取一单，循环一轮
     */
    public List<PooledOrder> pollRoundRobin(List<String> activeAisles) {
        List<PooledOrder> result = new ArrayList<>();
        if (activeAisles == null || activeAisles.isEmpty()) {
            return result;
        }

        for (String aisle : activeAisles) {
            PooledOrder order = pollByAisle(aisle);
            if (order != null) {
                result.add(order);
            }
        }
        return result;
    }

    /**
     * 按活跃通道列表依次取单，每个通道取完所有 POOLING 订单后再切下一个通道
     */
    public List<PooledOrder> pollByChannelSequence(List<String> activeAisles) {
        List<PooledOrder> result = new ArrayList<>();
        if (activeAisles == null || activeAisles.isEmpty()) {
            return result;
        }

        for (String aisle : activeAisles) {
            PooledOrder order;
            while ((order = pollByAisle(aisle)) != null) {
                result.add(order);
            }
        }
        return result;
    }

    // ==================== 查询 ====================

    /**
     * 获取全巷道编码（启动时已从 t_location 缓存，直接返回）
     */
    public List<String> getAllKnownAisleCodes() {
        return cachedAllAisleCodes != null ? cachedAllAisleCodes : Collections.emptyList();
    }

    /**
     * 获取所有通道及其订单数量（按订单数降序）
     */
    public List<Map.Entry<String, Integer>> getAisleOrderCounts() {
        indexLock.readLock().lock();
        try {
            return aisleIndex.entrySet().stream()
                    .map(e -> new AbstractMap.SimpleEntry<>(e.getKey(), e.getValue().size()))
                    .sorted(Comparator
                            .<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue).reversed()
                            .thenComparing(Map.Entry::getKey))
                    .collect(Collectors.toList());
        } finally {
            indexLock.readLock().unlock();
        }
    }

    /**
     * 获取指定通道的所有订单（只读快照）
     */
    public List<PooledOrder> getOrdersByAisle(String aisleCode) {
        indexLock.readLock().lock();
        try {
            List<PooledOrder> list = aisleIndex.get(aisleCode);
            return list == null ? Collections.emptyList() : new ArrayList<>(list);
        } finally {
            indexLock.readLock().unlock();
        }
    }

    /**
     * 获取所有池内订单（只读快照）
     */
    public List<PooledOrder> getAllOrders() {
        return new ArrayList<>(orderMap.values());
    }

    /**
     * 按状态查询订单
     */
    public List<PooledOrder> getOrdersByStatus(OrderStatus status) {
        return orderMap.values().stream()
                .filter(o -> o.getStatus() == status)
                .collect(Collectors.toList());
    }

    /**
     * 按任务号查询
     */
    public PooledOrder getOrder(String taskNo) {
        return orderMap.get(taskNo);
    }

    /**
     * 判断任务号是否已在池中
     */
    public boolean contains(String taskNo) {
        return orderMap.containsKey(taskNo);
    }

    // ==================== 取消 / 移除 ====================

    /**
     * 取消池中订单（WMS 取消或手动干预）
     * <p>
     * 支持取消主池和暂存区中的订单
     */
    public boolean cancelOrder(String taskNo) {
        // 1. 尝试从主池移除
        PooledOrder order = orderMap.remove(taskNo);
        if (order != null) {
            indexLock.writeLock().lock();
            try {
                List<PooledOrder> list = aisleIndex.get(order.getStorageAisleCode());
                if (list != null) {
                    list.remove(order);
                    if (list.isEmpty()) {
                        aisleIndex.remove(order.getStorageAisleCode());
                    }
                }
            } finally {
                indexLock.writeLock().unlock();
            }
            order.setStatus(OrderStatus.CANCELLED);
            cancelledOrderCache.put(taskNo, order);
            deleteFromDb(taskNo);
            // 仅出库任务需要释放预占的接驳位，入库任务在编排前无资源占用
            if (order.isOutbound()) {
                rollbackPositionsForCancel(taskNo, order);
            }
            // 如果取消后池子为空，停止倒计时
            if (orderMap.isEmpty() && accumulationTimer != null) {
                accumulationTimer.clear();
            }
            // 推送 WebSocket 事件
            publishPoolEvent(PoolStatusChangedEvent.Action.ORDER_REMOVED, taskNo, order.getStorageAisleCode());

            log.info("[蓄单池] 订单已取消 taskNo={}, type={}, 池内剩余={}", taskNo, order.getTaskType(), orderMap.size());
            return true;
        }

        // 2. 尝试从暂存区移除（正在编排中的订单）
        PooledOrder orchestratingOrder = orchestratingMap.remove(taskNo);
        if (orchestratingOrder != null) {
            orchestratingOrder.setStatus(OrderStatus.CANCELLED);
            cancelledOrderCache.put(taskNo, orchestratingOrder);
            deleteFromDb(taskNo);
            // 仅出库任务需释放预占位
            if (orchestratingOrder.isOutbound()) {
                rollbackPositionsForCancel(taskNo, orchestratingOrder);
            }
            // 推送 WebSocket 事件
            publishPoolEvent(PoolStatusChangedEvent.Action.ORDER_REMOVED, taskNo, orchestratingOrder.getStorageAisleCode());

            log.info("[蓄单池] 编排中订单已取消 taskNo={}, type={}", taskNo, orchestratingOrder.getTaskType());
            return true;
        }

        return false;
    }

    /**
     * 获取已取消的订单信息（用于回调WMS），获取后自动从缓存中移除。
     *
     * @param taskNo 任务号
     * @return 已取消的订单，如果不存在则返回null
     */
    public PooledOrder getCancelledOrder(String taskNo) {
        return cancelledOrderCache.remove(taskNo);
    }

    /**
     * 取消订单时释放预占的位置（接驳位、缓存区等）
     */
    private void rollbackPositionsForCancel(String taskNo, PooledOrder order) {
        if (positionRollback == null) return;
        int count = positionRollback.rollbackPositionsByTaskNo(taskNo);
        if (count > 0) {
            log.info("[蓄单池] 取消订单 {} (type={}) 已释放 {} 个预占位置", taskNo, order.getTaskType(), count);
        }
    }

    /**
     * 清空蓄单池（紧急重置用）
     */
    public int clearAll() {
        int poolCount = orderMap.size();
        int stagingCount = orchestratingMap.size();

        // 收集所有出库订单的 taskNo（仅出库任务预占了接驳位，需释放）
        Set<String> outboundTaskNos = new java.util.LinkedHashSet<>();
        for (PooledOrder order : orderMap.values()) {
            if (order.isOutbound()) {
                outboundTaskNos.add(order.getTaskNo());
            }
        }
        for (PooledOrder order : orchestratingMap.values()) {
            if (order.isOutbound()) {
                outboundTaskNos.add(order.getTaskNo());
            }
        }

        orderMap.clear();
        orchestratingMap.clear();
        indexLock.writeLock().lock();
        try {
            aisleIndex.clear();
        } finally {
            indexLock.writeLock().unlock();
        }
        // 清空数据库
        clearDb();

        // 释放出库订单预占的接驳位
        if (positionRollback != null && !outboundTaskNos.isEmpty()) {
            int released = 0;
            for (String taskNo : outboundTaskNos) {
                released += positionRollback.rollbackPositionsByTaskNo(taskNo);
            }
            log.info("[蓄单池] 已清空全部 {} 个订单（主池{} + 暂存区{}），释放 {} 个出库预占位置",
                    poolCount + stagingCount, poolCount, stagingCount, released);
        } else {
            log.info("[蓄单池] 已清空全部 {} 个订单（主池{} + 暂存区{}）", poolCount + stagingCount, poolCount, stagingCount);
        }
        return poolCount + stagingCount;
    }

    // ==================== 统计 ====================

    /**
     * 获取各状态订单数量
     */
    public Map<OrderStatus, Integer> getStatusCounts() {
        Map<OrderStatus, Integer> counts = new EnumMap<>(OrderStatus.class);
        for (PooledOrder order : orderMap.values()) {
            counts.merge(order.getStatus(), 1, Integer::sum);
        }
        return counts;
    }

    /**
     * 获取通道总数
     */
    public int getAisleCount() {
        indexLock.readLock().lock();
        try {
            return aisleIndex.size();
        } finally {
            indexLock.readLock().unlock();
        }
    }

    // ==================== 数据库持久化（内部） ====================

    private void saveToDb(PooledOrder order) {
        if (pooledOrderMapper == null) return;
        try {
            PooledOrderEntity entity = new PooledOrderEntity();
            entity.setTaskNo(order.getTaskNo());
            entity.setTaskType(order.getTaskType());
            entity.setFromCode(order.getFromCode());
            entity.setToCode(order.getToCode());
            entity.setStorageAisleCode(order.getStorageAisleCode());
            entity.setPriority(order.getPriority());
            entity.setStatus(order.getStatus().name());
            entity.setCreateTime(order.getCreateTime());
            entity.setMaxHeight(order.getMaxHeight());
            pooledOrderMapper.insert(entity);
        } catch (Exception e) {
            log.error("[蓄单池] 订单持久化失败 taskNo={}", order.getTaskNo(), e);
        }
    }

    private void deleteFromDb(String taskNo) {
        if (pooledOrderMapper == null) return;
        try {
            pooledOrderMapper.deleteById(taskNo);
        } catch (Exception e) {
            log.error("[蓄单池] 订单删除失败 taskNo={}", taskNo, e);
        }
    }

    private void clearDb() {
        if (pooledOrderMapper == null) return;
        try {
            pooledOrderMapper.delete(new LambdaQueryWrapper<>());
        } catch (Exception e) {
            log.error("[蓄单池] 清空数据库失败", e);
        }
    }

    // ==================== 内部工具 ====================

    private void sortAisleList(String aisleCode) {
        List<PooledOrder> list = aisleIndex.get(aisleCode);
        if (list == null) return;
        list.sort(Comparator
                .comparingInt(PooledOrder::getPriority)
                .thenComparing(PooledOrder::getCreateTime));
    }
}
