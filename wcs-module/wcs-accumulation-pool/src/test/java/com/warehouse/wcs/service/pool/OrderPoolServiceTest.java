package com.warehouse.wcs.service.pool;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.mapper.PooledOrderMapper;
import com.warehouse.wcs.model.PooledOrder;
import com.warehouse.wcs.model.PooledOrder.OrderStatus;
import com.warehouse.wcs.spi.PositionRollback;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * 蓄单池服务测试：攒单、出池、回滚、确认、取消、清空、统计、并发安全。
 */
class OrderPoolServiceTest {

    private OrderPoolService pool;
    private PooledOrderMapper mapper;
    private AccumulationTimer timer;
    private PositionRollback positionRollback;

    @BeforeEach
    void setUp() {
        mapper = mock(PooledOrderMapper.class);
        timer = mock(AccumulationTimer.class);
        positionRollback = mock(PositionRollback.class);

        pool = new OrderPoolService();
        pool.setPooledOrderMapper(mapper);
        pool.setAccumulationTimer(timer);
        pool.setPositionRollback(positionRollback);
    }

    private PooledOrder in(String taskNo, String aisle, int priority) {
        return new PooledOrder(taskNo, "INBOUND", "F_" + taskNo, "T_" + taskNo, aisle, priority, TaskSource.WMS);
    }

    private PooledOrder out(String taskNo, String aisle, int priority) {
        return new PooledOrder(taskNo, "OUTBOUND", "F_" + taskNo, "T_" + taskNo, aisle, priority, TaskSource.WMS);
    }

    @Test
    @DisplayName("入池成功；重复任务号被拒绝")
    void addOrder_duplicateRejected() {
        assertThat(pool.addOrder(in("T1", "A", 99))).isTrue();
        assertThat(pool.addOrder(in("T1", "A", 99))).isFalse();
        assertThat(pool.getCurrentSize()).isEqualTo(1);
    }

    @Test
    @DisplayName("首个订单入池启动倒计时；后续入池不重复启动")
    void addOrder_firstStartsTimer() {
        when(timer.isCounting()).thenReturn(false);
        pool.addOrder(in("T1", "A", 99));
        // 第二单入池时池非空，不应再次触发 reset
        when(timer.isCounting()).thenReturn(true);
        pool.addOrder(in("T2", "A", 99));

        verify(timer, times(1)).reset();
    }

    @Test
    @DisplayName("同巷道按优先级+入池时间排序：高优先级(数值小)先出池")
    void pollByAisle_priorityOrder() {
        pool.addOrder(in("LOW", "A", 99));
        pool.addOrder(in("HIGH", "A", 1));

        PooledOrder first = pool.pollByAisle("A");
        assertThat(first.getTaskNo()).isEqualTo("HIGH");
        assertThat(first.getStatus()).isEqualTo(OrderStatus.ORCHESTRATING);
    }

    @Test
    @DisplayName("出池：POOLING → ORCHESTRATING 并移入暂存区，主池移除")
    void pollByAisle_movesToStaging() {
        pool.addOrder(in("T1", "A", 99));
        PooledOrder polled = pool.pollByAisle("A");

        assertThat(polled).isNotNull();
        assertThat(pool.getOrder("T1")).isNull();      // 主池已移除
        assertThat(pool.getCurrentSize()).isEqualTo(0);
    }

    @Test
    @DisplayName("空巷道出池返回 null")
    void pollByAisle_emptyReturnsNull() {
        assertThat(pool.pollByAisle("NOPE")).isNull();
    }

    @Test
    @DisplayName("编排失败回滚：订单从暂存区恢复回主池且可再次出池")
    void rollbackOrchestration_returnsToPool() {
        pool.addOrder(in("T1", "A", 99));
        PooledOrder polled = pool.pollByAisle("A");
        polled.setStatus(OrderStatus.FAILED);

        pool.rollbackOrchestration("T1");

        assertThat(pool.getOrder("T1")).isNotNull();
        assertThat(pool.getCurrentSize()).isEqualTo(1);
        // 回滚后可再次出池
        assertThat(pool.pollByAisle("A")).isNotNull();
    }

    @Test
    @DisplayName("编排确认成功：从暂存区彻底移除并删库")
    void confirmOrchestration_removesAndDeletes() {
        pool.addOrder(in("T1", "A", 99));
        pool.pollByAisle("A");

        pool.confirmOrchestration("T1");

        assertThat(pool.getOrder("T1")).isNull();
        // 回滚已无对象，池仍为空
        pool.rollbackOrchestration("T1");
        assertThat(pool.getCurrentSize()).isEqualTo(0);
        verify(mapper, atLeastOnce()).deleteById("T1");
    }

    @Test
    @DisplayName("巷道统计按订单数降序，且过滤空巷道")
    void getAisleOrderCounts_sortedDescending() {
        pool.addOrder(in("A1", "A", 99));
        pool.addOrder(in("A2", "A", 99));
        pool.addOrder(in("B1", "B", 99));

        List<Map.Entry<String, Integer>> counts = pool.getAisleOrderCounts();
        assertThat(counts.get(0).getKey()).isEqualTo("A");
        assertThat(counts.get(0).getValue()).isEqualTo(2);
        assertThat(counts.get(1).getKey()).isEqualTo("B");
    }

    @Test
    @DisplayName("取消主池订单：移除并停倒计时；出库单释放预占位")
    void cancelOrder_outboundReleasesPreempt() {
        pool.addOrder(out("OUT1", "A", 99));

        assertThat(pool.cancelOrder("OUT1")).isTrue();
        assertThat(pool.getCurrentSize()).isEqualTo(0);
        verify(positionRollback, times(1)).rollbackPositionsByTaskNo("OUT1");
        verify(timer, times(1)).clear(); // 池空后停倒计时
    }

    @Test
    @DisplayName("取消暂存区中（编排中）的订单")
    void cancelOrder_fromStaging() {
        pool.addOrder(in("T1", "A", 99));
        pool.pollByAisle("A"); // 移入暂存区

        assertThat(pool.cancelOrder("T1")).isTrue();
        // 已取消，回滚不再恢复
        pool.rollbackOrchestration("T1");
        assertThat(pool.getCurrentSize()).isEqualTo(0);
    }

    @Test
    @DisplayName("清空全部：主池+暂存区清空，出库预占位释放")
    void clearAll_releasesOutbound() {
        pool.addOrder(in("T1", "A", 99));
        pool.addOrder(out("OUT1", "A", 99));
        pool.pollByAisle("A"); // 移一个到暂存区

        List<PooledOrder> cleared = pool.clearAll();

        assertThat(cleared).hasSize(2);
        assertThat(pool.getCurrentSize()).isEqualTo(0);
        verify(positionRollback, atLeastOnce()).rollbackPositionsByTaskNo("OUT1");
    }

    @Test
    @DisplayName("预热 matcher 排除全部订单后，巷道索引保留（防幽灵订单）")
    void pollByAisleMatching_skippedKeepsAisleIndex() {
        pool.addOrder(in("T1", "A", 99));

        // 第一轮预热取单：matcher 全通过，订单出池
        PooledOrder polled = pool.pollByAisleMatching("A", o -> true);
        assertThat(polled).isNotNull();

        // 模拟预热 skipped 分支：orchestrateSingle 将状态设回 POOLING 并回池
        polled.setStatus(OrderStatus.POOLING);
        pool.rollbackOrchestration("T1");
        assertThat(pool.getCurrentSize()).isEqualTo(1);

        // 第二轮预热：该订单已被 skippedTasks 排除（matcher 全拒绝），应返回 null
        assertThat(pool.pollByAisleMatching("A", o -> false)).isNull();

        // 回归点：订单仍在主池且巷道索引必须保留（不能被 pollByAisleMatching 清掉）
        assertThat(pool.getCurrentSize()).isEqualTo(1);
        assertThat(pool.getAisleOrderCounts())
                .extracting(Map.Entry::getKey, Map.Entry::getValue)
                .contains(org.assertj.core.groups.Tuple.tuple("A", 1));
        // 索引未丢失：后续仍能正常出池
        assertThat(pool.pollByAisle("A")).isNotNull();
    }

    @Test
    @DisplayName("并发入池：多线程同时加入不丢单、不重复")
    void concurrentAdd_noLoss() throws InterruptedException {
        int n = 200;
        ExecutorService es = Executors.newFixedThreadPool(16);
        CountDownLatch latch = new CountDownLatch(n);
        for (int i = 0; i < n; i++) {
            final int idx = i;
            es.submit(() -> {
                try {
                    pool.addOrder(in("T" + idx, "A", 99));
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await(10, TimeUnit.SECONDS);
        es.shutdownNow();

        assertThat(pool.getCurrentSize()).isEqualTo(n);
        assertThat(pool.getOrdersByAisle("A")).hasSize(n);
    }

    @Test
    @DisplayName("并发出池：同一批订单被多线程 poll，不重复出池")
    void concurrentPoll_noDuplicate() throws InterruptedException {
        int n = 200;
        for (int i = 0; i < n; i++) {
            pool.addOrder(in("T" + i, "A", 99));
        }

        Set<String> polled = ConcurrentHashMap.newKeySet();
        ExecutorService es = Executors.newFixedThreadPool(16);
        CountDownLatch latch = new CountDownLatch(16);
        for (int t = 0; t < 16; t++) {
            es.submit(() -> {
                try {
                    PooledOrder o;
                    while ((o = pool.pollByAisle("A")) != null) {
                        // add 返回 false 表示重复出池
                        assertThat(polled.add(o.getTaskNo())).isTrue();
                    }
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await(10, TimeUnit.SECONDS);
        es.shutdownNow();

        assertThat(polled).hasSize(n);
        assertThat(pool.getCurrentSize()).isEqualTo(0);
    }
}
