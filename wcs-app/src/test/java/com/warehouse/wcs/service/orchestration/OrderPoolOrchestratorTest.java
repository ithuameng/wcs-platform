package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.model.PooledOrder;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.pool.AccumulationTimer;
import com.warehouse.wcs.service.pool.ActiveChannelManager;
import com.warehouse.wcs.service.pool.OrderPoolService;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.TaskPlanStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 蓄单池编排器测试（事件驱动状态机版）。
 *
 * 覆盖核心场景：
 *   1. 混合多类型订单编排路由
 *   2. 单订单失败不阻断同巷道其他订单
 *   3. 未知任务类型失败处理
 *   4. 持久化失败回滚
 *   5. 无可编排巷道时跳过
 *   6. 热力巷道优先选单
 *   7. 任务完成回调驱动巷道切换
 *   8. 新订单入池回调触发继续编排
 *   9. 巷道预热：AGV 空闲信号按类型定向预热下一巷道、匹配规则、开关与前置条件、承诺切换
 */
class OrderPoolOrchestratorTest {

    private OrderPoolService orderPoolService;
    private AccumulationTimer accumulationTimer;
    private ActiveChannelManager activeChannelManager;
    private TaskOrchestrator taskOrchestrator;
    private TaskPlanStore taskPlanStore;
    private AgvTaskQueue agvTaskQueue;
    private PositionService positionService;
    private SceneRouter sceneRouter;

    private OrderPoolOrchestrator orchestrator;

    @BeforeEach
    void setUp() {
        orderPoolService = mock(OrderPoolService.class);
        accumulationTimer = mock(AccumulationTimer.class);
        activeChannelManager = mock(ActiveChannelManager.class);
        taskOrchestrator = mock(TaskOrchestrator.class);
        taskPlanStore = mock(TaskPlanStore.class);
        agvTaskQueue = mock(AgvTaskQueue.class);
        positionService = mock(PositionService.class);
        sceneRouter = mock(SceneRouter.class);

        // 默认：热力巷道未启用
        when(sceneRouter.isHotAisleEnabled()).thenReturn(false);

        orchestrator = new OrderPoolOrchestrator(
                orderPoolService, accumulationTimer, activeChannelManager,
                taskOrchestrator, taskPlanStore, agvTaskQueue,
                positionService, sceneRouter,
                true,   // enabled
                30,     // maxWaitMinutes
                100,    // retryIntervalMs（测试中用短间隔）
                60000,  // timeoutCheckIntervalMs
                true);  // prewarmEnabled
    }

    /** 构造一个仅含一步的合法 TaskPlan（默认潜伏） */
    private TaskPlan singleStepPlan(String taskNo, String type) {
        return singleStepPlan(taskNo, type, StepType.LATENT);
    }

    /** 构造一个仅含一步的合法 TaskPlan，首步类型可指定 */
    private TaskPlan singleStepPlan(String taskNo, String type, StepType stepType) {
        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType(type);
        plan.addStep(new TaskStep(taskNo, 1, stepType,
                "BUF_01", "DOCK_01",
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                "{}", "A"));
        return plan;
    }

    private PooledOrder order(String taskNo, String type) {
        return new PooledOrder(taskNo, type, "FROM_" + taskNo, "TO_" + taskNo, "A", 99, TaskSource.WMS);
    }

    /**
     * 模拟巷道A有订单，编排后池变空。
     * doOrchestrate 后编排器会进入 enterWaitingOrSwitch → 池空 → switchToNextAisle → currentAisle=null。
     */
    private void mockAisleA_OrdersAndEmptyAfter(PooledOrder... orders) {
        // getCurrentSize：首次=订单数，之后=0（编排成功后池空）
        Integer[] sizes = new Integer[orders.length + 2];
        Arrays.fill(sizes, 0);
        sizes[0] = orders.length;
        when(orderPoolService.getCurrentSize()).thenReturn(sizes[0], Arrays.copyOfRange(sizes, 1, sizes.length));

        // getAisleOrderCounts：返回巷道A，编排后为空
        List<Map.Entry<String, Integer>> counts = new ArrayList<>();
        counts.add(new AbstractMap.SimpleEntry<>("A", orders.length));
        when(orderPoolService.getAisleOrderCounts()).thenReturn(counts).thenReturn(Collections.emptyList());

        // pollByAisle：依次返回订单，最后返回null
        // 使用 thenReturn 链式调用
        if (orders.length == 0) {
            when(orderPoolService.pollByAisle("A")).thenReturn(null);
        } else if (orders.length == 1) {
            when(orderPoolService.pollByAisle("A")).thenReturn(orders[0]).thenReturn(null);
        } else {
            // Mockito 对变长参数的处理
            Object[] chain = new Object[orders.length + 1];
            System.arraycopy(orders, 0, chain, 0, orders.length);
            chain[orders.length] = null;
            // 逐个链接
            when(orderPoolService.pollByAisle("A")).thenReturn(orders[0]);
            for (int i = 1; i < chain.length; i++) {
                if (chain[i] == null) {
                    // 最后一个 null，需要额外 thenReturn
                }
            }
            // 简化：用 thenAnswer
            when(orderPoolService.pollByAisle("A")).thenAnswer(inv -> {
                // 用一个计数器
                return null; // 占位，下面每个测试单独 mock
            });
        }

        // getOrdersByAisle：返回空列表（表示编排后无待编排订单）
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());

        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));
    }

    // ==================== 基础编排测试 ====================

    @Test
    @DisplayName("混合多类型：入库+出库+移库在同一巷道，编排后全部成功路由")
    void doOrchestrate_mixedTypes_allRoutedAndSucceed() {
        PooledOrder inbound = order("T1", "INBOUND");
        PooledOrder outbound = order("T2", "OUTBOUND");
        PooledOrder move = order("T3", "MOVE");

        when(orderPoolService.getCurrentSize()).thenReturn(3, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 3)))
                .thenReturn(Collections.emptyList());
        when(orderPoolService.pollByAisle("A"))
                .thenReturn(inbound).thenReturn(outbound).thenReturn(move).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());

        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T1", "入库"));
        when(taskOrchestrator.buildOutboundPlan(eq("T2"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T2", "出库"));
        when(taskOrchestrator.buildMovePlan(eq("T3"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T3", "移库"));
        when(taskPlanStore.savePlan(any())).thenReturn(true);

        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();

        verify(taskOrchestrator, times(1)).buildInboundPlan(eq("T1"), anyString(), anyString());
        verify(taskOrchestrator, times(1)).buildOutboundPlan(eq("T2"), anyString(), anyString());
        verify(taskOrchestrator, times(1)).buildMovePlan(eq("T3"), anyString(), anyString());
        verify(agvTaskQueue, times(3)).submit(any(), any());
        verify(orderPoolService, times(3)).confirmOrchestration(anyString());
        verify(orderPoolService, never()).rollbackOrchestration(anyString());

        OrderPoolOrchestrator.OrchestrateStats stats = orchestrator.getLastStats();
        assertThat(stats.totalCount).isEqualTo(3);
        assertThat(stats.successCount).isEqualTo(3);
        assertThat(stats.failCount).isEqualTo(0);
    }

    @Test
    @DisplayName("容错：单个订单编排失败不阻断同巷道其余订单，失败订单被回滚")
    void doOrchestrate_oneFails_othersNotBlocked() {
        PooledOrder inbound = order("T1", "INBOUND");
        PooledOrder outbound = order("T2", "OUTBOUND"); // 该单编排失败
        PooledOrder move = order("T3", "MOVE");

        when(orderPoolService.getCurrentSize()).thenReturn(3, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 3)))
                .thenReturn(Collections.emptyList());
        when(orderPoolService.pollByAisle("A"))
                .thenReturn(inbound).thenReturn(outbound).thenReturn(move).thenReturn(null);
        // 失败订单回滚后，enterWaitingOrSwitch 检查待编排订单时返回空列表
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());

        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T1", "入库"));
        when(taskOrchestrator.buildOutboundPlan(eq("T2"), anyString(), anyString()))
                .thenReturn(null); // 资源不足，编排失败
        when(taskOrchestrator.getLastFailureSummary()).thenReturn("无可用接驳位");
        when(taskOrchestrator.buildMovePlan(eq("T3"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T3", "移库"));
        when(taskPlanStore.savePlan(any())).thenReturn(true);

        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();

        verify(orderPoolService, times(2)).confirmOrchestration(anyString());
        verify(orderPoolService, times(1)).rollbackOrchestration("T2");
        verify(agvTaskQueue, times(2)).submit(any(), any());

        OrderPoolOrchestrator.OrchestrateStats stats = orchestrator.getLastStats();
        assertThat(stats.successCount).isEqualTo(2);
        assertThat(stats.failCount).isEqualTo(1);
    }

    @Test
    @DisplayName("未知任务类型：直接判失败并回滚，不调用任何 build 方法")
    void doOrchestrate_unknownType_fails() {
        PooledOrder weird = order("TX", "UNKNOWN_TYPE");

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)))
                .thenReturn(Collections.emptyList());
        when(orderPoolService.pollByAisle("A")).thenReturn(weird).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());

        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();

        verify(taskOrchestrator, never()).buildInboundPlan(anyString(), anyString(), anyString());
        verify(taskOrchestrator, never()).buildOutboundPlan(anyString(), anyString(), anyString());
        verify(taskOrchestrator, never()).buildMovePlan(anyString(), anyString(), anyString());
        verify(orderPoolService, times(1)).rollbackOrchestration("TX");
        assertThat(orchestrator.getLastStats().failCount).isEqualTo(1);
    }

    @Test
    @DisplayName("持久化失败：savePlan 返回 false 时回滚已预占的仓位并判失败")
    void doOrchestrate_savePlanFails_rollbackPositions() {
        PooledOrder inbound = order("T1", "INBOUND");

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)))
                .thenReturn(Collections.emptyList());
        when(orderPoolService.pollByAisle("A")).thenReturn(inbound).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T1", "入库"));
        when(taskPlanStore.savePlan(any())).thenReturn(false);

        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();

        verify(positionService, times(1)).rollbackPositionsByTaskNo("T1");
        verify(orderPoolService, times(1)).rollbackOrchestration("T1");
        verify(agvTaskQueue, never()).submit(any(), any());
        assertThat(orchestrator.getLastStats().failCount).isEqualTo(1);
    }

    @Test
    @DisplayName("无可用巷道：跳过编排，统计全部为 0")
    void doOrchestrate_noAisle_skips() {
        when(orderPoolService.getCurrentSize()).thenReturn(2);
        when(orderPoolService.getAisleOrderCounts()).thenReturn(Collections.emptyList());

        orchestrator.doOrchestrate();

        verify(orderPoolService, never()).pollByAisle(anyString());
        verify(agvTaskQueue, never()).submit(any(), any());
        assertThat(orchestrator.getLastStats().successCount).isEqualTo(0);
        assertThat(orchestrator.getLastStats().failCount).isEqualTo(0);
    }

    // ==================== 热力巷道优先 ====================

    @Test
    @DisplayName("热力巷道优先：有热力巷道和普通巷道时，优先选热力巷道")
    void doOrchestrate_hotAislePriority_selectedFirst() {
        when(sceneRouter.isHotAisleEnabled()).thenReturn(true);
        when(sceneRouter.isHotAisle("H")).thenReturn(true);
        when(sceneRouter.isHotAisle("N")).thenReturn(false);

        // 巷道统计：N有3个订单，H有1个订单。虽然N订单多，但H是热力巷道应被优先选
        List<Map.Entry<String, Integer>> counts = new ArrayList<>();
        counts.add(new AbstractMap.SimpleEntry<>("N", 3));
        counts.add(new AbstractMap.SimpleEntry<>("H", 1));
        when(orderPoolService.getAisleOrderCounts()).thenReturn(counts).thenReturn(Collections.emptyList());

        PooledOrder hot = order("HOT1", "INBOUND");
        when(orderPoolService.getCurrentSize()).thenReturn(4, 0, 0, 0, 0);
        when(orderPoolService.pollByAisle("H")).thenReturn(hot).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("H")).thenReturn(Collections.emptyList());
        when(taskOrchestrator.buildInboundPlan(anyString(), anyString(), anyString()))
                .thenReturn(singleStepPlan("HOT1", "入库"));
        when(taskPlanStore.savePlan(any())).thenReturn(true);

        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("H"));

        orchestrator.doOrchestrate();

        // 应该选了热力巷道 H，而不是订单数更多的 N
        verify(orderPoolService, atLeastOnce()).pollByAisle("H");
        verify(orderPoolService, never()).pollByAisle("N");
        // T1 编排成功后进入活跃任务集合，currentAisle 仍为 H（等待任务完成）
        assertThat(orchestrator.getCurrentAisle()).isEqualTo("H");
    }

    // ==================== 任务完成回调 ====================

    /** 等待异步编排任务完成（最多5秒） */
    private void waitAsyncComplete() {
        // orchestrator 内部用单线程池，提交一个空任务并等待完成即可保证之前的任务都执行完
        try {
            java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
            // 通过反射获取 orchestrateExecutor 不现实，用轮询等待代替
            for (int i = 0; i < 100; i++) {
                Thread.sleep(50);
                // 检查 currentAisle 和 activeTasks 是否稳定
                if (orchestrator.getCurrentAisle() == null || orchestrator.getActiveTaskCount("A") == 0) {
                    Thread.sleep(100); // 额外等待状态稳定
                    break;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    @DisplayName("任务完成回调：onTaskFinished 移除活跃任务，当全部完成且无新订单时切换巷道")
    void onTaskFinished_removesActiveTask_andSwitchesWhenAllDone() {
        PooledOrder inbound = order("T1", "INBOUND");

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)))
                .thenReturn(Collections.emptyList());
        when(orderPoolService.pollByAisle("A")).thenReturn(inbound).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T1", "入库"));
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        // 1. 编排 → 巷道A锁定，T1进入活跃任务集合，然后进入等待
        orchestrator.doOrchestrate();
        assertThat(orchestrator.getActiveTaskCount("A")).isEqualTo(1);

        // 2. 模拟T1任务完成回调（内部异步执行）
        orchestrator.onTaskFinished("T1", "A", true);

        // 3. 等待异步处理完成
        waitAsyncComplete();

        // 4. 活跃任务应被移除，池空后 currentAisle 被置 null
        assertThat(orchestrator.getActiveTaskCount("A")).isEqualTo(0);
        // 池空 → accumulationTimer.clear() 应被调用
        verify(accumulationTimer, atLeastOnce()).clear();
    }

    @Test
    @DisplayName("任务完成回调：非当前巷道的回调被忽略")
    void onTaskFinished_otherAisle_ignored() {
        PooledOrder inbound = order("T1", "INBOUND");

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)))
                .thenReturn(Collections.emptyList());
        when(orderPoolService.pollByAisle("A")).thenReturn(inbound).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T1", "入库"));
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();

        // 模拟其他巷道B的任务完成回调，不应影响当前状态
        orchestrator.onTaskFinished("OTHER_TASK", "B", true);

        // 巷道A的活跃任务数不变
        assertThat(orchestrator.getActiveTaskCount("A")).isEqualTo(1);
    }

    // ==================== 新订单入池回调 ====================

    @Test
    @DisplayName("新订单入池回调：属于当前巷道时触发继续编排")
    void onOrderAdded_currentAisle_triggersContinue() {
        PooledOrder first = order("T1", "INBOUND");
        PooledOrder second = order("T2", "INBOUND");

        // getOrdersByAisle("A")：首次返回空（doOrchestrate时无待编排）
        when(orderPoolService.getOrdersByAisle("A"))
                .thenReturn(Collections.emptyList())    // doOrchestrate 编排T1后检查
                .thenReturn(Collections.singletonList(second));  // onNewOrderEvent 检查有T2

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)))
                .thenReturn(Collections.emptyList());
        when(orderPoolService.pollByAisle("A")).thenReturn(first).thenReturn(null);
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T1", "入库"));
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        // 1. 首次编排，T1成功
        orchestrator.doOrchestrate();
        verify(taskOrchestrator, times(1)).buildInboundPlan(eq("T1"), anyString(), anyString());
        // currentAisle 仍为 A（T1 在活跃任务集合中等待完成）
        assertThat(orchestrator.getCurrentAisle()).isEqualTo("A");

        // 2. 模拟T2入池回调（同巷道A），重新设置 pollByAisle 返回 T2
        when(orderPoolService.pollByAisle("A")).thenReturn(second).thenReturn(null);
        when(taskOrchestrator.buildInboundPlan(eq("T2"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T2", "入库"));

        orchestrator.onOrderAdded(second);

        // 等待异步处理完成（最多5秒）
        waitAsyncComplete();

        // T2 应被编排
        verify(taskOrchestrator, times(1)).buildInboundPlan(eq("T2"), anyString(), anyString());
        verify(orderPoolService, times(1)).confirmOrchestration("T2");
    }

    @Test
    @DisplayName("新订单入池回调：不属于当前巷道时被忽略")
    void onOrderAdded_otherAisle_ignored() {
        PooledOrder first = order("T1", "INBOUND");
        PooledOrder otherAisle = new PooledOrder("T2", "INBOUND", "F", "T", "B", 99, TaskSource.WMS);

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)))
                .thenReturn(Collections.emptyList());
        when(orderPoolService.pollByAisle("A")).thenReturn(first).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T1", "入库"));
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();

        // 模拟其他巷道B的订单入池，不应触发编排
        orchestrator.onOrderAdded(otherAisle);

        // 不应调用 B 巷道的 pollByAisle
        verify(orderPoolService, never()).pollByAisle("B");
    }

    // ==================== 开关控制 ====================

    @Test
    @DisplayName("关闭蓄单池：清理当前巷道状态")
    void setEnabled_false_clearsState() {
        PooledOrder inbound = order("T1", "INBOUND");
        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)))
                .thenReturn(Collections.emptyList());
        when(orderPoolService.pollByAisle("A")).thenReturn(inbound).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T1", "入库"));
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();
        assertThat(orchestrator.getActiveTaskCount("A")).isEqualTo(1);

        // 关闭
        orchestrator.setEnabled(false);

        assertThat(orchestrator.getActiveTaskCount("A")).isEqualTo(0);
        verify(activeChannelManager, atLeastOnce()).reset();
        verify(accumulationTimer, atLeastOnce()).clear();
    }

    @Test
    @DisplayName("关闭后重新开启：恢复正常工作")
    void setEnabled_toggle_restoresFunction() {
        orchestrator.setEnabled(false);
        assertThat(orchestrator.isEnabled()).isFalse();

        orchestrator.setEnabled(true);
        assertThat(orchestrator.isEnabled()).isTrue();
    }

    // ==================== 巷道预热 ====================

    /** 初始化编排器并捕获 AGV 空闲监听器（预热触发入口） */
    private AgvTaskQueue.AgvIdleListener prewarmListener() {
        orchestrator.init();
        ArgumentCaptor<AgvTaskQueue.AgvIdleListener> captor =
                ArgumentCaptor.forClass(AgvTaskQueue.AgvIdleListener.class);
        verify(agvTaskQueue).setAgvIdleListener(captor.capture());
        return captor.getValue();
    }

    /** 构造两步 TaskPlan，最后一步类型可指定（预热要求当前巷道活跃任务处于最后一步） */
    private TaskPlan twoStepPlan(String taskNo, StepType lastStepType) {
        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType("入库");
        StepType first = lastStepType == StepType.CARRY ? StepType.LATENT : StepType.CARRY;
        plan.addStep(new TaskStep(taskNo, 1, first, "BUF_01", "DOCK_01",
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                "{}", "A"));
        plan.addStep(new TaskStep(taskNo, 2, lastStepType, "DOCK_01", "STORE_01",
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                "{}", "A"));
        return plan;
    }

    private void settle(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    @DisplayName("巷道预热：条件满足时编排目标巷道匹配订单并锁定预热承诺")
    void onAgvIdleSignal_prewarmOrchestratesNextAisle() {
        AgvTaskQueue.AgvIdleListener listener = prewarmListener();

        PooledOrder t1 = order("T1", "INBOUND");
        TaskPlan plan = twoStepPlan("T1", StepType.CARRY);
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(taskPlanStore.getPlan("T1")).thenReturn(plan);

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)));
        when(orderPoolService.pollByAisle("A")).thenReturn(t1).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();
        assertThat(orchestrator.getCurrentAisle()).isEqualTo("A");
        assertThat(orchestrator.getActiveTaskCount("A")).isEqualTo(1);

        // 推进到最后一步（CARRY），此时潜伏车空闲触发预热
        plan.advancePastStep(1);

        PooledOrder t2 = order("T2", "INBOUND");
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("B", 2)));
        when(orderPoolService.pollByAisleMatching(eq("B"), any())).thenReturn(t2).thenReturn(null);
        when(taskOrchestrator.buildInboundPlan(eq("T2"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T2", "入库"));

        listener.onAgvIdle(StepType.LATENT);

        verify(orderPoolService, timeout(3000).times(2)).pollByAisleMatching(eq("B"), any());
        verify(taskOrchestrator, timeout(3000)).buildInboundPlan(eq("T2"), anyString(), anyString());
        verify(orderPoolService, timeout(3000)).confirmOrchestration("T2");
        settle(200);
        assertThat(orchestrator.getActiveTaskCount("B")).isEqualTo(1);

        // 预热承诺锁定期间：当前巷道 A 的新订单仅入池等待，不触发继续编排
        PooledOrder t3 = order("T3", "INBOUND");
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.singletonList(t3));
        orchestrator.onOrderAdded(t3);
        settle(200);
        // pollByAisle("A") 仅 doOrchestrate 编排 T1 时调用过 2 次（取单+取空），新订单事件未再次触发
        verify(orderPoolService, times(2)).pollByAisle("A");
        verify(taskOrchestrator, never()).buildInboundPlan(eq("T3"), anyString(), anyString());
    }

    @Test
    @DisplayName("巷道预热：首步不匹配被跳过的订单，当轮不再被重复取出（防死循环）")
    void prewarm_skippedOrderNotRepolled() {
        AgvTaskQueue.AgvIdleListener listener = prewarmListener();

        PooledOrder t1 = order("T1", "INBOUND");
        TaskPlan plan = twoStepPlan("T1", StepType.LATENT);
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(taskPlanStore.getPlan("T1")).thenReturn(plan);

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)));
        when(orderPoolService.pollByAisle("A")).thenReturn(t1).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();
        plan.advancePastStep(1);

        // 目标巷道 B：出库(含补空架) 首步潜伏，空闲搬运车无法执行 → 被跳过
        PooledOrder t2 = order("T2", "OUTBOUND");
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("B", 2)));
        // 模拟真实蓄单池语义：出池移除、回池追加到队尾、matcher 不匹配则继续向后找
        List<PooledOrder> bPool = new ArrayList<>(Collections.singletonList(t2));
        when(orderPoolService.pollByAisleMatching(eq("B"), any())).thenAnswer(inv -> {
            java.util.function.Predicate<PooledOrder> matcher = inv.getArgument(1);
            for (Iterator<PooledOrder> it = bPool.iterator(); it.hasNext(); ) {
                PooledOrder o = it.next();
                if (matcher.test(o)) {
                    it.remove();
                    return o;
                }
            }
            return null;
        });
        doAnswer(inv -> {
            bPool.add(t2);
            return null;
        }).when(orderPoolService).rollbackOrchestration("T2");
        when(taskOrchestrator.buildOutboundPlan(eq("T2"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T2", "出库(含补空架)", StepType.LATENT));

        listener.onAgvIdle(StepType.CARRY);

        // 若跳过订单被重复取出会死循环：poll 应恰好 2 次（第 1 次取 T2，第 2 次被 matcher 排除返回 null）
        verify(orderPoolService, timeout(3000).times(2)).pollByAisleMatching(eq("B"), any());
        verify(orderPoolService, timeout(3000)).rollbackOrchestration("T2");
        verify(orderPoolService, never()).confirmOrchestration("T2");
    }

    @Test
    @DisplayName("巷道预热：空闲潜伏车预热首步为潜伏的出库(含补空架)订单")
    void prewarm_latentIdle_prewarmsOutboundWithReplenish() {
        AgvTaskQueue.AgvIdleListener listener = prewarmListener();

        PooledOrder t1 = order("T1", "INBOUND");
        TaskPlan plan = twoStepPlan("T1", StepType.CARRY); // 最后一步 = 搬运 → 潜伏车空闲
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(taskPlanStore.getPlan("T1")).thenReturn(plan);

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)));
        when(orderPoolService.pollByAisle("A")).thenReturn(t1).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();
        plan.advancePastStep(1);

        // 目标巷道 B：出库(含补空架) 订单，实际计划首步 = LATENT（补空架），可由空闲潜伏车执行
        PooledOrder t2 = order("T2", "OUTBOUND");
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("B", 2)));
        when(orderPoolService.pollByAisleMatching(eq("B"), any())).thenReturn(t2).thenReturn(null);
        when(taskOrchestrator.buildOutboundPlan(eq("T2"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T2", "出库(含补空架)", StepType.LATENT));

        listener.onAgvIdle(StepType.LATENT);

        verify(orderPoolService, timeout(3000)).confirmOrchestration("T2");
        verify(taskOrchestrator, timeout(3000)).buildOutboundPlan(eq("T2"), anyString(), anyString());
        settle(200);
        assertThat(orchestrator.getActiveTaskCount("B")).isEqualTo(1);
    }

    @Test
    @DisplayName("巷道预热：空闲搬运车跳过首步为潜伏的出库(含补空架)，订单回池不提交")
    void prewarm_carryIdle_skipsOutboundWithReplenish() {
        AgvTaskQueue.AgvIdleListener listener = prewarmListener();

        PooledOrder t1 = order("T1", "INBOUND");
        TaskPlan plan = twoStepPlan("T1", StepType.LATENT); // 最后一步 = 潜伏 → 搬运车空闲
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(taskPlanStore.getPlan("T1")).thenReturn(plan);

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)));
        when(orderPoolService.pollByAisle("A")).thenReturn(t1).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();
        plan.advancePastStep(1);

        // 目标巷道 B：出库(含补空架) 首步潜伏，空闲搬运车无法执行 → 跳过并回池
        PooledOrder t2 = order("T2", "OUTBOUND");
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("B", 2)));
        when(orderPoolService.pollByAisleMatching(eq("B"), any())).thenReturn(t2).thenReturn(null);
        when(taskOrchestrator.buildOutboundPlan(eq("T2"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T2", "出库(含补空架)", StepType.LATENT));

        listener.onAgvIdle(StepType.CARRY);

        verify(taskOrchestrator, timeout(3000)).buildOutboundPlan(eq("T2"), anyString(), anyString());
        verify(orderPoolService, timeout(3000)).rollbackOrchestration("T2");
        verify(positionService, timeout(3000)).rollbackPositionsByTaskNo("T2");
        verify(orderPoolService, never()).confirmOrchestration("T2");
        settle(200);
        assertThat(orchestrator.getPendingNextAisle()).isNull();
    }

    @Test
    @DisplayName("巷道预热：空闲搬运车（最后一步为潜伏）预热首步为搬运的标准出库订单")
    void onAgvIdleSignal_prewarmCarryMatchesOutbound() {
        AgvTaskQueue.AgvIdleListener listener = prewarmListener();

        PooledOrder t1 = order("T1", "INBOUND");
        TaskPlan plan = twoStepPlan("T1", StepType.LATENT); // 最后一步 = 潜伏
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(taskPlanStore.getPlan("T1")).thenReturn(plan);

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)));
        when(orderPoolService.pollByAisle("A")).thenReturn(t1).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();
        plan.advancePastStep(1);

        PooledOrder t2 = order("T2", "OUTBOUND");
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("B", 2)));
        when(orderPoolService.pollByAisleMatching(eq("B"), any())).thenReturn(t2).thenReturn(null);
        when(taskOrchestrator.buildOutboundPlan(eq("T2"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T2", "出库", StepType.CARRY));

        listener.onAgvIdle(StepType.CARRY);

        verify(orderPoolService, timeout(3000).times(2)).pollByAisleMatching(eq("B"), any());
        verify(taskOrchestrator, timeout(3000)).buildOutboundPlan(eq("T2"), anyString(), anyString());
        verify(orderPoolService, timeout(3000)).confirmOrchestration("T2");
    }

    @Test
    @DisplayName("巷道预热：当前巷道仍有待编排订单时不预热")
    void tryPrewarm_skipsWhenCurrentAisleHasPendingOrders() {
        AgvTaskQueue.AgvIdleListener listener = prewarmListener();

        PooledOrder t1 = order("T1", "INBOUND");
        TaskPlan plan = twoStepPlan("T1", StepType.CARRY);
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(taskPlanStore.getPlan("T1")).thenReturn(plan);

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)));
        when(orderPoolService.pollByAisle("A")).thenReturn(t1).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();
        plan.advancePastStep(1);

        // 当前巷道 A 出现新的待编排订单
        PooledOrder t2 = order("T2", "INBOUND");
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.singletonList(t2));

        listener.onAgvIdle(StepType.LATENT);

        settle(300);
        verify(orderPoolService, never()).pollByAisleMatching(anyString(), any());
    }

    @Test
    @DisplayName("巷道预热：当前巷道活跃任务未到最后一步时不预热")
    void tryPrewarm_skipsWhenTaskNotAtLastStep() {
        AgvTaskQueue.AgvIdleListener listener = prewarmListener();

        PooledOrder t1 = order("T1", "INBOUND");
        TaskPlan plan = twoStepPlan("T1", StepType.CARRY);
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(taskPlanStore.getPlan("T1")).thenReturn(plan);

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)));
        when(orderPoolService.pollByAisle("A")).thenReturn(t1).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();
        // 不推进到最后一步（currentStepIndex 仍为 0）

        listener.onAgvIdle(StepType.LATENT);

        settle(300);
        verify(orderPoolService, never()).pollByAisleMatching(anyString(), any());
    }

    @Test
    @DisplayName("巷道预热：当前巷道活跃任务不止一个时不预热")
    void tryPrewarm_skipsWhenMultipleActiveTasks() {
        AgvTaskQueue.AgvIdleListener listener = prewarmListener();

        PooledOrder t1 = order("T1", "INBOUND");
        PooledOrder t2 = order("T2", "INBOUND");
        when(taskOrchestrator.buildInboundPlan(anyString(), anyString(), anyString()))
                .thenReturn(singleStepPlan("T1", "入库"), singleStepPlan("T2", "入库"));
        when(taskPlanStore.savePlan(any())).thenReturn(true);

        when(orderPoolService.getCurrentSize()).thenReturn(2, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 2)));
        when(orderPoolService.pollByAisle("A")).thenReturn(t1).thenReturn(t2).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();
        assertThat(orchestrator.getActiveTaskCount("A")).isEqualTo(2);

        listener.onAgvIdle(StepType.LATENT);

        settle(300);
        verify(orderPoolService, never()).pollByAisleMatching(anyString(), any());
    }

    @Test
    @DisplayName("巷道预热：空闲车与收尾车同类型时不预热")
    void tryPrewarm_skipsWhenIdleSameTypeAsLastStep() {
        AgvTaskQueue.AgvIdleListener listener = prewarmListener();

        PooledOrder t1 = order("T1", "INBOUND");
        TaskPlan plan = twoStepPlan("T1", StepType.CARRY);
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(taskPlanStore.getPlan("T1")).thenReturn(plan);

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)));
        when(orderPoolService.pollByAisle("A")).thenReturn(t1).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();
        plan.advancePastStep(1);

        // 空闲车 = 正在执行最后一步的车（CARRY）→ 不预热
        listener.onAgvIdle(StepType.CARRY);

        settle(300);
        verify(orderPoolService, never()).pollByAisleMatching(anyString(), any());
    }

    @Test
    @DisplayName("巷道预热：预热开关关闭时不预热")
    void setPrewarmEnabled_false_preventsPrewarm() {
        orchestrator.setPrewarmEnabled(false);
        assertThat(orchestrator.isPrewarmEnabled()).isFalse();

        AgvTaskQueue.AgvIdleListener listener = prewarmListener();
        listener.onAgvIdle(StepType.LATENT);

        settle(300);
        verify(orderPoolService, never()).pollByAisleMatching(anyString(), any());
    }

    @Test
    @DisplayName("巷道预热：目标巷道无匹配订单时取消预热承诺，新订单仍触发继续编排")
    void prewarm_noMatchingOrders_cancelsPromise() {
        AgvTaskQueue.AgvIdleListener listener = prewarmListener();

        PooledOrder t1 = order("T1", "INBOUND");
        TaskPlan plan = twoStepPlan("T1", StepType.CARRY);
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(taskPlanStore.getPlan("T1")).thenReturn(plan);

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)));
        when(orderPoolService.pollByAisle("A")).thenReturn(t1).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();
        plan.advancePastStep(1);

        // 目标巷道 B 无匹配订单 → 预热失败，取消承诺
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("B", 2)));
        when(orderPoolService.pollByAisleMatching(eq("B"), any())).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("B")).thenReturn(Collections.emptyList());

        listener.onAgvIdle(StepType.LATENT);
        verify(orderPoolService, timeout(3000)).pollByAisleMatching(eq("B"), any());
        settle(200);
        assertThat(orchestrator.getActiveTaskCount("B")).isEqualTo(0);

        // 预热取消后：当前巷道 A 的新订单重新触发继续编排
        PooledOrder t3 = order("T3", "INBOUND");
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.singletonList(t3));
        when(orderPoolService.pollByAisle("A")).thenReturn(t3).thenReturn(null);
        when(taskOrchestrator.buildInboundPlan(eq("T3"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T3", "入库"));

        orchestrator.onOrderAdded(t3);
        verify(taskOrchestrator, timeout(3000)).buildInboundPlan(eq("T3"), anyString(), anyString());
        verify(orderPoolService, timeout(3000)).confirmOrchestration("T3");
        settle(200);
        assertThat(orchestrator.getActiveTaskCount("A")).isEqualTo(2);
    }

    @Test
    @DisplayName("巷道预热：当前巷道收尾后自动切换到预热的巷道（流水线衔接）")
    void prewarm_switchToPrewarmedAisleAfterFinish() {
        AgvTaskQueue.AgvIdleListener listener = prewarmListener();

        PooledOrder t1 = order("T1", "INBOUND");
        TaskPlan plan = twoStepPlan("T1", StepType.CARRY);
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(taskPlanStore.getPlan("T1")).thenReturn(plan);

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0, 0, 0);
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("A", 1)));
        when(orderPoolService.pollByAisle("A")).thenReturn(t1).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("A")).thenReturn(Collections.emptyList());
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.singletonList("A"));

        orchestrator.doOrchestrate();
        plan.advancePastStep(1);

        // 预热巷道 B
        PooledOrder t2 = order("T2", "INBOUND");
        when(orderPoolService.getAisleOrderCounts())
                .thenReturn(Collections.singletonList(new AbstractMap.SimpleEntry<>("B", 2)));
        when(orderPoolService.pollByAisleMatching(eq("B"), any())).thenReturn(t2).thenReturn(null);
        when(taskOrchestrator.buildInboundPlan(eq("T2"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T2", "入库"));

        listener.onAgvIdle(StepType.LATENT);
        verify(orderPoolService, timeout(3000)).confirmOrchestration("T2");
        settle(200);
        assertThat(orchestrator.getActiveTaskCount("B")).isEqualTo(1);

        // A 收尾（T1 完成）→ 应切换到预热的巷道 B，并接管 B 的预热任务
        when(orderPoolService.pollByAisle("B")).thenReturn(null);
        when(orderPoolService.getOrdersByAisle("B")).thenReturn(Collections.emptyList());
        orchestrator.onTaskFinished("T1", "A", true);

        verify(orderPoolService, timeout(3000)).pollByAisle("B");
        settle(200);
        assertThat(orchestrator.getCurrentAisle()).isEqualTo("B");
        assertThat(orchestrator.getActiveTaskCount("B")).isEqualTo(1);
    }
}
