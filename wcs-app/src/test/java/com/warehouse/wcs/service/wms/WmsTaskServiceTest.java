package com.warehouse.wcs.service.wms;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.model.*;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.config.SceneConfigService;
import com.warehouse.wcs.service.orchestration.OrderPoolOrchestrator;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.orchestration.TaskOrchestrator;
import com.warehouse.wcs.service.pool.AccumulationTimer;
import com.warehouse.wcs.service.pool.OrderPoolService;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * WmsTaskService 测试（缺口 A）：WMS 任务接收/取消/腾位兜底。
 * 通过 mock 全部依赖，覆盖直接编排、蓄单池入池、出库缓存区腾位、取消可行性判定。
 */
class WmsTaskServiceTest {

    private PositionService positionService;
    private TaskOrchestrator taskOrchestrator;
    private TaskPlanStore taskPlanStore;
    private AgvTaskQueue agvTaskQueue;
    private StepExecutor stepExecutor;
    private SceneConfigService sceneConfigService;
    private WmsCallbackService wmsCallbackService;

    private OrderPoolService orderPoolService;
    private AccumulationTimer accumulationTimer;
    private OrderPoolOrchestrator orderPoolOrchestrator;

    private WmsTaskService wmsTaskService;

    private static final String TASK = "WMSTASK-001";
    private static final String FROM = "INB-01";
    private static final String TO = "STO-01";

    @BeforeEach
    void setUp() {
        positionService = mock(PositionService.class);
        taskOrchestrator = mock(TaskOrchestrator.class);
        taskPlanStore = mock(TaskPlanStore.class);
        agvTaskQueue = mock(AgvTaskQueue.class);
        stepExecutor = mock(StepExecutor.class);
        sceneConfigService = mock(SceneConfigService.class);
        wmsCallbackService = mock(WmsCallbackService.class);

        orderPoolService = mock(OrderPoolService.class);
        accumulationTimer = mock(AccumulationTimer.class);
        orderPoolOrchestrator = mock(OrderPoolOrchestrator.class);

        // 蓄单池相关默认不注入（即关闭），需要时由 enableOrderPool() 注入
        wmsTaskService = new WmsTaskService(positionService, taskOrchestrator,
                taskPlanStore, agvTaskQueue, stepExecutor, sceneConfigService, wmsCallbackService);

        when(taskPlanStore.exists(anyString())).thenReturn(false);
        when(taskPlanStore.savePlan(any())).thenReturn(true);
        when(agvTaskQueue.removeByTaskNo(anyString())).thenReturn(0);
        when(positionService.rollbackPositionsByTaskNo(anyString())).thenReturn(0);
        when(stepExecutor.cancelExecutingStep(anyString())).thenReturn("no_step");
        when(stepExecutor.isPickupCompleted(anyString())).thenReturn(false);
        when(orderPoolService.contains(anyString())).thenReturn(false);
    }

    private TaskPlan planWithSteps(StepStatus... statuses) {
        TaskPlan plan = new TaskPlan(TASK);
        int i = 1;
        for (StepStatus st : statuses) {
            TaskStep step = new TaskStep(TASK, i, StepType.LATENT, "F" + i, "T" + i,
                    PositionState.HAS_RACK_GOODS, PositionState.FREE,
                    PositionState.FREE, PositionState.HAS_RACK_GOODS, "{}", "A");
            step.setStatus(st);
            plan.addStep(step);
            i++;
        }
        return plan;
    }

    private TaskPlan aPlan() {
        TaskPlan plan = new TaskPlan(TASK);
        plan.setTaskType("入库");
        plan.addStep(new TaskStep(TASK, 1, StepType.LATENT, "F1", "T1",
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS, "{}", "A"));
        return plan;
    }

    private void enableOrderPool() {
        when(orderPoolOrchestrator.isEnabled()).thenReturn(true);
        SceneConfig scene = SceneConfig.builder().orderPoolEnabled(true).build();
        when(sceneConfigService.getActiveScene()).thenReturn(scene);
        wmsTaskService.setOrderPoolService(orderPoolService);
        wmsTaskService.setAccumulationTimer(accumulationTimer);
        wmsTaskService.setOrderPoolOrchestrator(orderPoolOrchestrator);
    }

    // ===== 入库/出库/移库 直接编排 =====

    @Test
    @DisplayName("入库：蓄单池关闭时直接编排下发")
    void processInbound_direct() {
        TaskPlan plan = aPlan();
        when(taskOrchestrator.buildInboundPlan(TASK, FROM, TO)).thenReturn(plan);

        Map<String, Object> result = wmsTaskService.processInbound(TASK, FROM, TO);

        assertThat(result.get("success")).isEqualTo(true);
        assertThat(result.get("taskType")).isEqualTo("入库");
        assertThat(result.get("totalSteps")).isEqualTo(1);
        verify(taskPlanStore).savePlan(plan);
        verify(agvTaskQueue).submit(any(), any());
    }

    @Test
    @DisplayName("入库：任务号重复 → 抛异常")
    void processInbound_duplicate() {
        when(taskPlanStore.exists(TASK)).thenReturn(true);
        assertThatThrownBy(() -> wmsTaskService.processInbound(TASK, FROM, TO))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("任务号重复");
    }

    @Test
    @DisplayName("出库：蓄单池关闭时直接编排下发")
    void processOutbound_direct() {
        TaskPlan plan = aPlan();
        when(taskOrchestrator.buildOutboundPlan(TASK, FROM, null)).thenReturn(plan);

        Map<String, Object> result = wmsTaskService.processOutbound(TASK, FROM);

        assertThat(result.get("success")).isEqualTo(true);
        assertThat(result.get("toCode")).isEqualTo("T1");
    }

    @Test
    @DisplayName("移库：直接编排下发")
    void processMove_direct() {
        TaskPlan plan = aPlan();
        when(taskOrchestrator.buildMovePlan(TASK, FROM, TO)).thenReturn(plan);

        Map<String, Object> result = wmsTaskService.processMove(TASK, FROM, TO, null);

        assertThat(result.get("success")).isEqualTo(true);
    }

    @Test
    @DisplayName("出库：缓存区无 FREE 时触发腾位兜底，返回 OUTBOUND_BUFFER_FULL")
    void processOutbound_vacateFallback() {
        when(taskOrchestrator.buildOutboundPlan(TASK, FROM, null)).thenReturn(null);
        when(taskOrchestrator.getLastFailureSummary()).thenReturn("自动分配出库缓存区失败");
        TaskPlan vacatePlan = new TaskPlan("VACATE-1");
        vacatePlan.setTaskType("出库缓存区腾位");
        vacatePlan.addStep(new TaskStep("VACATE-1", 1, StepType.LATENT, "OB-1", "DOCK-1",
                PositionState.HAS_RACK, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK, "{}", null));
        when(taskOrchestrator.tryVacateOutboundBuffer(anyString())).thenReturn(vacatePlan);

        Map<String, Object> result = wmsTaskService.processOutbound(TASK, FROM);

        assertThat(result.get("success")).isEqualTo(false);
        assertThat(result.get("reason")).isEqualTo("OUTBOUND_BUFFER_FULL");
        assertThat(result.get("taskType")).isEqualTo("MOVE");
        assertThat((String) result.get("taskNo")).startsWith("VACATE-");
        verify(taskPlanStore).savePlan(vacatePlan);
    }

    @Test
    @DisplayName("出库：缓存区满且腾位失败 → 抛异常")
    void processOutbound_vacateFails() {
        when(taskOrchestrator.buildOutboundPlan(TASK, FROM, null)).thenReturn(null);
        when(taskOrchestrator.tryVacateOutboundBuffer(anyString())).thenReturn(null);
        when(taskOrchestrator.getLastFailureSummary()).thenReturn("无可用 OUTBOUND_BUFFER 位置");

        assertThatThrownBy(() -> wmsTaskService.processOutbound(TASK, FROM))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("出库任务编排失败");
    }

    // ===== 蓄单池启用：入池路径 =====

    @Test
    @DisplayName("入库：蓄单池启用时入池成功")
    void processInbound_toPool() {
        enableOrderPool();
        when(positionService.getPosition(FROM)).thenReturn(
                new Position(FROM, ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS, "A", 1, 1, 1));
        when(positionService.getPosition(TO)).thenReturn(
                new Position(TO, ZoneType.STORAGE, PositionState.FREE, "A", 1, 1, 1));
        when(positionService.getAisleCode(TO)).thenReturn("A");
        when(orderPoolService.addOrder(any())).thenReturn(true);
        when(orderPoolService.getCurrentSize()).thenReturn(1);

        Map<String, Object> result = wmsTaskService.processInbound(TASK, FROM, TO);

        assertThat(result.get("success")).isEqualTo(true);
        assertThat((String) result.get("message")).contains("入蓄单池");
        assertThat(result.get("aisleCode")).isEqualTo("A");
        verify(orderPoolService).addOrder(any());
    }

    @Test
    @DisplayName("入库：蓄单池启用但源位区域错误 → 抛异常")
    void processInbound_toPool_badZone() {
        enableOrderPool();
        when(positionService.getPosition(FROM)).thenReturn(
                new Position(FROM, ZoneType.DOCK, PositionState.HAS_RACK_GOODS, "A", 1, 1, 1));
        when(positionService.getPosition(TO)).thenReturn(
                new Position(TO, ZoneType.STORAGE, PositionState.FREE, "A", 1, 1, 1));
        when(positionService.getAisleCode(TO)).thenReturn("A");

        assertThatThrownBy(() -> wmsTaskService.processInbound(TASK, FROM, TO))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("区域错误");
    }

    @Test
    @DisplayName("出库：蓄单池启用时预分配目标位并入池")
    void processOutbound_toPool() {
        enableOrderPool();
        when(positionService.getPosition(FROM)).thenReturn(
                new Position(FROM, ZoneType.STORAGE, PositionState.HAS_RACK_GOODS, "A", 1, 1, 1));
        when(positionService.getAisleCode(FROM)).thenReturn("A");
        when(taskOrchestrator.preAllocateOutboundBuffer(FROM, TASK)).thenReturn("OB-1");
        when(orderPoolService.addOrder(any())).thenReturn(true);
        when(orderPoolService.getCurrentSize()).thenReturn(1);

        Map<String, Object> result = wmsTaskService.processOutbound(TASK, FROM);

        assertThat(result.get("success")).isEqualTo(true);
        assertThat(result.get("toCode")).isEqualTo("OB-1");
    }

    // ===== 取消可行性判定 =====

    @Test
    @DisplayName("取消：任务不存在且无蓄单池 → 返回任务不存在")
    void cancelTask_notExists() {
        when(taskPlanStore.getPlan(TASK)).thenReturn(null);

        Map<String, Object> result = wmsTaskService.cancelTask(TASK);

        assertThat(result.get("success")).isEqualTo(false);
        assertThat((String) result.get("message")).contains("任务不存在");
    }

    @Test
    @DisplayName("取消：步骤全部 PENDING → 允许取消")
    void cancelTask_allPending_allowed() {
        when(taskPlanStore.getPlan(TASK)).thenReturn(planWithSteps(StepStatus.PENDING, StepStatus.PENDING));

        Map<String, Object> result = wmsTaskService.cancelTask(TASK);

        assertThat(result.get("success")).isEqualTo(true);
        verify(taskPlanStore).cancelPlan(TASK);
    }

    @Test
    @DisplayName("取消：步骤1已取货且已下发 → 拒绝(NOT_CANCELABLE)")
    void cancelTask_step1Picked_rejected() {
        TaskPlan plan = planWithSteps(StepStatus.DONE, StepStatus.PENDING);
        when(taskPlanStore.getPlan(TASK)).thenReturn(plan);

        Map<String, Object> result = wmsTaskService.cancelTask(TASK);

        assertThat(result.get("success")).isEqualTo(false);
        assertThat(result.get("reason")).isEqualTo("NOT_CANCELABLE");
        verify(taskPlanStore, never()).cancelPlan(anyString());
    }

    @Test
    @DisplayName("取消：步骤1执行中但未取货 → 允许取消")
    void cancelTask_step1ExecutingNotPicked_allowed() {
        TaskPlan plan = planWithSteps(StepStatus.EXECUTING, StepStatus.PENDING);
        when(taskPlanStore.getPlan(TASK)).thenReturn(plan);
        when(stepExecutor.isPickupCompleted(anyString())).thenReturn(false);

        Map<String, Object> result = wmsTaskService.cancelTask(TASK);

        assertThat(result.get("success")).isEqualTo(true);
    }

    @Test
    @DisplayName("取消：步骤1已取货(RCS标记) → 拒绝")
    void cancelTask_step1PickedByRcs_rejected() {
        TaskPlan plan = planWithSteps(StepStatus.EXECUTING, StepStatus.PENDING);
        when(taskPlanStore.getPlan(TASK)).thenReturn(plan);
        when(stepExecutor.isPickupCompleted(anyString())).thenReturn(true);

        Map<String, Object> result = wmsTaskService.cancelTask(TASK);

        assertThat(result.get("success")).isEqualTo(false);
        assertThat(result.get("reason")).isEqualTo("NOT_CANCELABLE");
    }

    @Test
    @DisplayName("取消：RCS 拒绝取消 → 返回 RCS_REJECTED")
    void cancelTask_rcsRejected() {
        when(taskPlanStore.getPlan(TASK)).thenReturn(planWithSteps(StepStatus.PENDING));
        when(stepExecutor.cancelExecutingStep(TASK)).thenReturn("rejected");

        Map<String, Object> result = wmsTaskService.cancelTask(TASK);

        assertThat(result.get("success")).isEqualTo(false);
        assertThat(result.get("reason")).isEqualTo("RCS_REJECTED");
    }

    // ===== getCancelRejectReason 纯逻辑 =====

    @Test
    @DisplayName("getCancelRejectReason：空步骤 → null(允许)")
    void getCancelRejectReason_empty() {
        assertThat(wmsTaskService.getCancelRejectReason(new TaskPlan(TASK))).isNull();
    }

    @Test
    @DisplayName("getCancelRejectReason：步骤1已完成取货 → 拒绝原因")
    void getCancelRejectReason_step1Done() {
        TaskPlan plan = planWithSteps(StepStatus.DONE, StepStatus.PENDING);
        assertThat(wmsTaskService.getCancelRejectReason(plan))
                .contains("步骤1已完成取货");
    }

    // ===== 蓄单池取消回调 =====

    @Test
    @DisplayName("取消：蓄单池订单取消后回调WMS")
    void cancelTask_pooledOrder_notifiesWms() {
        enableOrderPool();
        wmsTaskService.setOrderPoolService(orderPoolService);
        wmsTaskService.setAccumulationTimer(accumulationTimer);
        wmsTaskService.setOrderPoolOrchestrator(orderPoolOrchestrator);

        when(taskPlanStore.getPlan(TASK)).thenReturn(null);
        when(orderPoolService.cancelOrder(TASK)).thenReturn(true);

        PooledOrder cancelledOrder = new PooledOrder(TASK, "OUTBOUND", "FROM-01", "TO-01",
                "AISLE-1", 99, TaskSource.WMS);
        when(orderPoolService.getCancelledOrder(TASK)).thenReturn(cancelledOrder);

        Map<String, Object> result = wmsTaskService.cancelTask(TASK);

        assertThat(result.get("success")).isEqualTo(true);
        assertThat(result.get("source")).isEqualTo("ORDER_POOL");
        verify(wmsCallbackService).notifyPooledOrderStatus(
                TASK, "CANCELLED", TaskSource.WMS, "OUTBOUND", "FROM-01", "TO-01");
    }

    @Test
    @DisplayName("取消：蓄单池WCS任务取消后不回调WMS")
    void cancelTask_pooledSystemOrder_doesNotNotifyWms() {
        enableOrderPool();
        wmsTaskService.setOrderPoolService(orderPoolService);
        wmsTaskService.setAccumulationTimer(accumulationTimer);
        wmsTaskService.setOrderPoolOrchestrator(orderPoolOrchestrator);

        when(taskPlanStore.getPlan(TASK)).thenReturn(null);
        when(orderPoolService.cancelOrder(TASK)).thenReturn(true);

        PooledOrder cancelledOrder = new PooledOrder(TASK, "OUTBOUND", "FROM-01", "TO-01",
                "AISLE-1", 99, TaskSource.SYSTEM);
        when(orderPoolService.getCancelledOrder(TASK)).thenReturn(cancelledOrder);

        Map<String, Object> result = wmsTaskService.cancelTask(TASK);

        assertThat(result.get("success")).isEqualTo(true);
        verify(wmsCallbackService).notifyPooledOrderStatus(
                TASK, "CANCELLED", TaskSource.SYSTEM, "OUTBOUND", "FROM-01", "TO-01");
    }
}
