package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.model.PooledOrder;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.service.orchestration.TaskPlan;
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

import java.util.AbstractMap;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 蓄单池 → 编排 端到端链路测试（系统最核心链路）。
 *
 * 覆盖用户最关心的场景：
 *   蓄单池攒够「多种类型」订单后，倒计时触发编排是否正确路由、
 *   单订单失败是否阻断其余订单、资源回滚是否到位。
 *
 * 说明：直接测试同步方法 {@link OrderPoolOrchestrator#doOrchestrate()}，
 * 通过 mock 让编排一轮后池即为空，避免进入后台连续处理循环，保证测试确定性。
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

        orchestrator = new OrderPoolOrchestrator(
                orderPoolService, accumulationTimer, activeChannelManager,
                taskOrchestrator, taskPlanStore, agvTaskQueue,
                positionService, sceneRouter, true);
    }

    /** 构造一个仅含一步的合法 TaskPlan */
    private TaskPlan singleStepPlan(String taskNo, String type) {
        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType(type);
        plan.addStep(new TaskStep(taskNo, 1, StepType.LATENT,
                "BUF_01", "DOCK_01",
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                "{}", "A"));
        return plan;
    }

    private PooledOrder order(String taskNo, String type) {
        return new PooledOrder(taskNo, type, "FROM_" + taskNo, "TO_" + taskNo, "A", 99, TaskSource.WMS);
    }

    @Test
    @DisplayName("混合多类型：入库+出库+移库攒在同一活跃通道，倒计时触发后全部正确路由并成功编排")
    void doOrchestrate_mixedTypes_allRoutedAndSucceed() {
        PooledOrder inbound = order("T1", "INBOUND");
        PooledOrder outbound = order("T2", "OUTBOUND");
        PooledOrder move = order("T3", "MOVE");

        // 池大小：开始=3，编排后=0（进入池空清理分支，不启动连续处理循环）
        when(orderPoolService.getCurrentSize()).thenReturn(3, 0, 0);
        when(activeChannelManager.getActiveChannels()).thenReturn(Collections.singletonList("A"));
        when(sceneRouter.isHotAisleEnabled()).thenReturn(false);
        // 该活跃通道依次取出三种类型订单，然后取空
        when(orderPoolService.pollByAisle("A")).thenReturn(inbound).thenReturn(outbound).thenReturn(move).thenReturn(null);

        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T1", "入库"));
        when(taskOrchestrator.buildOutboundPlan(eq("T2"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T2", "出库"));
        when(taskOrchestrator.buildMovePlan(eq("T3"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T3", "移库"));
        when(taskPlanStore.savePlan(any())).thenReturn(true);

        orchestrator.doOrchestrate();

        // 三种类型各按正确的 build 方法路由一次
        verify(taskOrchestrator, times(1)).buildInboundPlan(eq("T1"), anyString(), anyString());
        verify(taskOrchestrator, times(1)).buildOutboundPlan(eq("T2"), anyString(), anyString());
        verify(taskOrchestrator, times(1)).buildMovePlan(eq("T3"), anyString(), anyString());
        // 每个成功编排都提交首步到 AGV 队列并确认出池
        verify(agvTaskQueue, times(3)).submit(any(), any());
        verify(orderPoolService, times(3)).confirmOrchestration(anyString());
        verify(orderPoolService, never()).rollbackOrchestration(anyString());

        OrderPoolOrchestrator.OrchestrateStats stats = orchestrator.getLastStats();
        assertThat(stats.totalCount).isEqualTo(3);
        assertThat(stats.successCount).isEqualTo(3);
        assertThat(stats.failCount).isEqualTo(0);
        assertThat(stats.remainingCount).isEqualTo(0);
    }

    @Test
    @DisplayName("容错：单个订单编排失败不阻断其余订单，失败订单被回滚")
    void doOrchestrate_oneFails_othersNotBlocked() {
        PooledOrder inbound = order("T1", "INBOUND");
        PooledOrder outbound = order("T2", "OUTBOUND"); // 该单编排失败
        PooledOrder move = order("T3", "MOVE");

        when(orderPoolService.getCurrentSize()).thenReturn(3, 0, 0);
        when(activeChannelManager.getActiveChannels()).thenReturn(Collections.singletonList("A"));
        when(sceneRouter.isHotAisleEnabled()).thenReturn(false);
        when(orderPoolService.pollByAisle("A")).thenReturn(inbound).thenReturn(outbound).thenReturn(move).thenReturn(null);

        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T1", "入库"));
        when(taskOrchestrator.buildOutboundPlan(eq("T2"), anyString(), anyString()))
                .thenReturn(null); // 资源不足，编排失败
        when(taskOrchestrator.getLastFailureSummary()).thenReturn("无可用接驳位");
        when(taskOrchestrator.buildMovePlan(eq("T3"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T3", "移库"));
        when(taskPlanStore.savePlan(any())).thenReturn(true);

        orchestrator.doOrchestrate();

        // 成功的两单确认出池，失败的一单回滚
        verify(orderPoolService, times(2)).confirmOrchestration(anyString());
        verify(orderPoolService, times(1)).rollbackOrchestration("T2");
        verify(agvTaskQueue, times(2)).submit(any(), any());

        OrderPoolOrchestrator.OrchestrateStats stats = orchestrator.getLastStats();
        assertThat(stats.successCount).isEqualTo(2);
        assertThat(stats.failCount).isEqualTo(1);
        assertThat(stats.failDetails).extracting(Map.Entry::getKey).contains("T2");
    }

    @Test
    @DisplayName("未知任务类型：直接判失败并回滚，不调用任何 build 方法")
    void doOrchestrate_unknownType_fails() {
        PooledOrder weird = order("TX", "UNKNOWN_TYPE");

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0);
        when(activeChannelManager.getActiveChannels()).thenReturn(Collections.singletonList("A"));
        when(sceneRouter.isHotAisleEnabled()).thenReturn(false);
        when(orderPoolService.pollByAisle("A")).thenReturn(weird).thenReturn(null);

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

        when(orderPoolService.getCurrentSize()).thenReturn(1, 0, 0);
        when(activeChannelManager.getActiveChannels()).thenReturn(Collections.singletonList("A"));
        when(sceneRouter.isHotAisleEnabled()).thenReturn(false);
        when(orderPoolService.pollByAisle("A")).thenReturn(inbound).thenReturn(null);
        when(taskOrchestrator.buildInboundPlan(eq("T1"), anyString(), anyString()))
                .thenReturn(singleStepPlan("T1", "入库"));
        when(taskPlanStore.savePlan(any())).thenReturn(false); // 持久化失败

        orchestrator.doOrchestrate();

        verify(positionService, times(1)).rollbackPositionsByTaskNo("T1");
        verify(orderPoolService, times(1)).rollbackOrchestration("T1");
        verify(agvTaskQueue, never()).submit(any(), any());
        assertThat(orchestrator.getLastStats().failCount).isEqualTo(1);
    }

    @Test
    @DisplayName("无活跃通道：跳过编排，统计全部为 0")
    void doOrchestrate_noActiveChannel_skips() {
        when(orderPoolService.getCurrentSize()).thenReturn(2);
        when(activeChannelManager.getActiveChannels()).thenReturn(Collections.emptyList());
        when(orderPoolService.getAisleOrderCounts()).thenReturn(Collections.emptyList());
        when(activeChannelManager.recalculate(any())).thenReturn(Collections.emptyList());

        orchestrator.doOrchestrate();

        verify(orderPoolService, never()).pollByAisle(anyString());
        verify(agvTaskQueue, never()).submit(any(), any());
        assertThat(orchestrator.getLastStats().successCount).isEqualTo(0);
        assertThat(orchestrator.getLastStats().failCount).isEqualTo(0);
    }

    @Test
    @DisplayName("热力巷道优先：编排时热力巷道排到活跃通道队列最前面先取单")
    void doOrchestrate_hotAislePriority_reordersActiveAisles() {
        // 活跃通道原始顺序 [N, H]，H 为热力巷道，应被重排到最前
        when(orderPoolService.getCurrentSize()).thenReturn(2, 0, 0);
        when(activeChannelManager.getActiveChannels()).thenReturn(Arrays.asList("N", "H"));
        when(sceneRouter.isHotAisleEnabled()).thenReturn(true);
        when(sceneRouter.isHotAisle("H")).thenReturn(true);
        when(sceneRouter.isHotAisle("N")).thenReturn(false);

        PooledOrder hot = order("HOT1", "INBOUND");
        PooledOrder normal = order("NORMAL1", "INBOUND");
        when(orderPoolService.pollByAisle("H")).thenReturn(hot).thenReturn(null);
        when(orderPoolService.pollByAisle("N")).thenReturn(normal).thenReturn(null);
        when(taskOrchestrator.buildInboundPlan(anyString(), anyString(), anyString()))
                .thenAnswer(inv -> singleStepPlan(inv.getArgument(0), "入库"));
        when(taskPlanStore.savePlan(any())).thenReturn(true);

        orchestrator.doOrchestrate();

        // 热力巷道 H 应先于普通巷道 N 被完整取单（H 取空后才轮到 N）
        org.mockito.InOrder inOrder = inOrder(orderPoolService);
        inOrder.verify(orderPoolService, times(2)).pollByAisle("H");
        inOrder.verify(orderPoolService, times(2)).pollByAisle("N");
        assertThat(orchestrator.getLastStats().successCount).isEqualTo(2);
    }
}
