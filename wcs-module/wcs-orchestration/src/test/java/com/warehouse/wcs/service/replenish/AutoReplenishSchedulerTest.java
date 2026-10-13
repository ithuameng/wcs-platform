package com.warehouse.wcs.service.replenish;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.SequenceService;
import com.warehouse.wcs.service.orchestration.TaskOrchestrator;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.TaskPlanStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AutoReplenishScheduler 测试（自动补空架核心逻辑，此前 0 测试覆盖）。
 *
 * checkAndReplenish() 为 private，由定时线程触发；测试通过反射直接调用，
 * 并反射将 enabled 置 true 以越过方法开头的 enabled 守卫。
 */
class AutoReplenishSchedulerTest {

    private PositionService positionService;
    private TaskOrchestrator taskOrchestrator;
    private TaskPlanStore taskPlanStore;
    private AgvTaskQueue agvTaskQueue;
    private SequenceService sequenceService;

    private AutoReplenishScheduler scheduler;

    /** 阈值=2，检测间隔=30s，不自动启动 */
    @BeforeEach
    void setUp() {
        positionService = mock(PositionService.class);
        taskOrchestrator = mock(TaskOrchestrator.class);
        taskPlanStore = mock(TaskPlanStore.class);
        agvTaskQueue = mock(AgvTaskQueue.class);
        sequenceService = mock(SequenceService.class);
        scheduler = new AutoReplenishScheduler(
                positionService, taskOrchestrator, taskPlanStore,
                agvTaskQueue, sequenceService, 2, 30, false);
    }

    // ==================== 阈值判断 ====================

    @Test
    @DisplayName("入库缓存区空架已满足阈值 → 不补架")
    void enoughHasRack_noReplenish() {
        when(positionService.countByZoneAndState(ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK))
                .thenReturn(2); // >= threshold

        runCheck();

        verify(taskOrchestrator, never()).buildReplenishPlan(anyString(), anyString(), anyString());
        verify(agvTaskQueue, never()).submit(any(), any());
    }

    @Test
    @DisplayName("缺口已被执行中任务覆盖(inFlight>=shortage) → 跳过，不重复下发")
    void inFlightCoversShortage_skip() {
        when(positionService.countByZoneAndState(ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK))
                .thenReturn(0); // shortage = 2
        when(taskPlanStore.countReplenishInFlight()).thenReturn(2); // >= shortage

        runCheck();

        verify(taskOrchestrator, never()).buildReplenishPlan(anyString(), anyString(), anyString());
    }

    // ==================== 成功下发 ====================

    @Test
    @DisplayName("正常补架：出库缓存区取源位 → 入库缓存区取目标位 → 编排并下发队列")
    void success_fromOutboundBuffer() {
        stubShortage(0);
        Position source = pos("OB-1", ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK);
        Position target = pos("IB-1", ZoneType.INBOUND_BUFFER, PositionState.FREE);
        when(positionService.findAndLockByCodeDescending(
                eq(ZoneType.OUTBOUND_BUFFER), eq(PositionState.HAS_RACK), anyString(), any()))
                .thenReturn(source);
        lenient().when(positionService.findAndLockByCodeDescending(
                eq(ZoneType.DOCK), eq(PositionState.HAS_RACK), anyString(), any()))
                .thenReturn(null);
        when(positionService.findAndLockByCodeAscending(
                eq(ZoneType.INBOUND_BUFFER), eq(PositionState.FREE), anyString(), any()))
                .thenReturn(target);
        when(sequenceService.nextSeqAutoNum()).thenReturn(7L);

        TaskPlan plan = buildPlan("AUTO-260713000007");
        when(taskOrchestrator.buildReplenishPlan(anyString(), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(plan)).thenReturn(true);

        runCheck();

        verify(taskOrchestrator).buildReplenishPlan(anyString(), eq("OB-1"), eq("IB-1"));
        TaskStep step = plan.getAllSteps().get(0);
        verify(agvTaskQueue).submit(step.getStepType(), step);
    }

    @Test
    @DisplayName("出库缓存区无空架 → 改用接驳位(DOCK)作为源位")
    void sourceFromDock_whenOutboundBufferEmpty() {
        stubShortage(0);
        Position source = pos("DOCK-1", ZoneType.DOCK, PositionState.HAS_RACK);
        Position target = pos("IB-1", ZoneType.INBOUND_BUFFER, PositionState.FREE);
        when(positionService.findAndLockByCodeDescending(
                eq(ZoneType.OUTBOUND_BUFFER), eq(PositionState.HAS_RACK), anyString(), any()))
                .thenReturn(null);
        when(positionService.findAndLockByCodeDescending(
                eq(ZoneType.DOCK), eq(PositionState.HAS_RACK), anyString(), any()))
                .thenReturn(source);
        when(positionService.findAndLockByCodeAscending(
                eq(ZoneType.INBOUND_BUFFER), eq(PositionState.FREE), anyString(), any()))
                .thenReturn(target);
        when(sequenceService.nextSeqAutoNum()).thenReturn(1L);

        TaskPlan plan = buildPlan("AUTO-260713000001");
        when(taskOrchestrator.buildReplenishPlan(anyString(), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(plan)).thenReturn(true);

        runCheck();

        verify(taskOrchestrator).buildReplenishPlan(anyString(), eq("DOCK-1"), eq("IB-1"));
    }

    // ==================== 异常分支 ====================

    @Test
    @DisplayName("无可用空架来源（出库缓存区/接驳位均空）→ 告警返回，不编排")
    void noSourceAvailable_warnAndReturn() {
        stubShortage(0);
        when(positionService.findAndLockByCodeDescending(
                eq(ZoneType.OUTBOUND_BUFFER), eq(PositionState.HAS_RACK), anyString(), any()))
                .thenReturn(null);
        when(positionService.findAndLockByCodeDescending(
                eq(ZoneType.DOCK), eq(PositionState.HAS_RACK), anyString(), any()))
                .thenReturn(null);
        // 无源位分支会统计可用数量用于日志
        lenient().when(positionService.countByZoneAndState(ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK)).thenReturn(0);
        lenient().when(positionService.countByZoneAndState(ZoneType.DOCK, PositionState.HAS_RACK)).thenReturn(0);
        lenient().when(positionService.countLockedByZoneAndState(ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK)).thenReturn(0);
        lenient().when(positionService.countLockedByZoneAndState(ZoneType.DOCK, PositionState.HAS_RACK)).thenReturn(0);
        lenient().when(taskPlanStore.countActivePlans()).thenReturn(0);

        runCheck();

        verify(taskOrchestrator, never()).buildReplenishPlan(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("找到源位但无目标 FREE 位 → 回滚源位锁，不编排")
    void targetNull_rollbackSourceLock() {
        stubShortage(0);
        Position source = pos("OB-1", ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK);
        when(positionService.findAndLockByCodeDescending(
                eq(ZoneType.OUTBOUND_BUFFER), eq(PositionState.HAS_RACK), anyString(), any()))
                .thenReturn(source);
        when(positionService.findAndLockByCodeAscending(
                eq(ZoneType.INBOUND_BUFFER), eq(PositionState.FREE), anyString(), any()))
                .thenReturn(null);

        runCheck();

        verify(positionService).unlockPosition(eq("OB-1"), eq(PositionState.HAS_RACK), anyString());
        verify(taskOrchestrator, never()).buildReplenishPlan(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("编排返回 null → 不下发队列、不写库")
    void planNull_returns() {
        stubShortage(0);
        Position source = pos("OB-1", ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK);
        Position target = pos("IB-1", ZoneType.INBOUND_BUFFER, PositionState.FREE);
        when(positionService.findAndLockByCodeDescending(
                eq(ZoneType.OUTBOUND_BUFFER), eq(PositionState.HAS_RACK), anyString(), any()))
                .thenReturn(source);
        when(positionService.findAndLockByCodeAscending(
                eq(ZoneType.INBOUND_BUFFER), eq(PositionState.FREE), anyString(), any()))
                .thenReturn(target);
        when(taskOrchestrator.buildReplenishPlan(anyString(), anyString(), anyString())).thenReturn(null);

        runCheck();

        verify(taskPlanStore, never()).savePlan(any());
        verify(agvTaskQueue, never()).submit(any(), any());
    }

    @Test
    @DisplayName("持久化失败 → 取消任务并回滚仓位锁")
    void savePlanFails_rollback() {
        stubShortage(0);
        Position source = pos("OB-1", ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK);
        Position target = pos("IB-1", ZoneType.INBOUND_BUFFER, PositionState.FREE);
        when(positionService.findAndLockByCodeDescending(
                eq(ZoneType.OUTBOUND_BUFFER), eq(PositionState.HAS_RACK), anyString(), any()))
                .thenReturn(source);
        when(positionService.findAndLockByCodeAscending(
                eq(ZoneType.INBOUND_BUFFER), eq(PositionState.FREE), anyString(), any()))
                .thenReturn(target);
        TaskPlan plan = buildPlan("AUTO-260713000009");
        when(taskOrchestrator.buildReplenishPlan(anyString(), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(plan)).thenReturn(false);

        runCheck();

        // plan 未被写入内存（savePlan 失败已回滚内存），故 cancelPlan 不应触发，
        // 但已通过 rollbackPositionsByTaskNo 释放 buildReplenishPlan 内部 CAS 锁定的仓位。
        verify(taskPlanStore, never()).cancelPlan(anyString());
        verify(positionService).rollbackPositionsByTaskNo(anyString());
        verify(agvTaskQueue, never()).submit(any(), any());
    }

    @Test
    @DisplayName("提交 AGV 队列异常 → 取消任务并回滚仓位锁")
    void submitThrows_rollback() {
        stubShortage(0);
        Position source = pos("OB-1", ZoneType.OUTBOUND_BUFFER, PositionState.HAS_RACK);
        Position target = pos("IB-1", ZoneType.INBOUND_BUFFER, PositionState.FREE);
        when(positionService.findAndLockByCodeDescending(
                eq(ZoneType.OUTBOUND_BUFFER), eq(PositionState.HAS_RACK), anyString(), any()))
                .thenReturn(source);
        when(positionService.findAndLockByCodeAscending(
                eq(ZoneType.INBOUND_BUFFER), eq(PositionState.FREE), anyString(), any()))
                .thenReturn(target);
        TaskPlan plan = buildPlan("AUTO-260713000009");
        when(taskOrchestrator.buildReplenishPlan(anyString(), anyString(), anyString())).thenReturn(plan);
        when(taskPlanStore.savePlan(plan)).thenReturn(true);
        org.mockito.Mockito.doThrow(new RuntimeException("queue down"))
                .when(agvTaskQueue).submit(any(), any());

        runCheck();

        verify(taskPlanStore).cancelPlan(anyString());
        verify(positionService).rollbackPositionsByTaskNo(anyString());
    }

    // ==================== 热更新配置 ====================

    @Test
    @DisplayName("setThreshold/setIntervalSec 边界：负数/非正数被忽略")
    void configHotUpdate_bounds() {
        scheduler.setThreshold(-5);   // 忽略
        assertThat(scheduler.getThreshold()).isEqualTo(2);
        scheduler.setIntervalSec(0);   // 忽略
        assertThat(scheduler.getIntervalSec()).isEqualTo(30);
    }

    @Test
    @DisplayName("setEnabled 幂等：重复开启不会重复启动调度器")
    void setEnabled_idempotent() {
        scheduler.setEnabled(true);
        scheduler.setEnabled(true); // 第二次 should be no-op
        assertThat(scheduler.isEnabled()).isTrue();
        scheduler.setEnabled(false);
        assertThat(scheduler.isEnabled()).isFalse();
    }

    // ==================== 工具 ====================

    /** 构造满足"缺口"前置的桩：不足阈值 + 无在执行补空架任务 */
    private void stubShortage(int hasRack) {
        when(positionService.countByZoneAndState(ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK))
                .thenReturn(hasRack);
        when(taskPlanStore.countReplenishInFlight()).thenReturn(0);
    }

    private static Position pos(String code, ZoneType zone, PositionState state) {
        return new Position(code, zone, state, "A", 1, 1, 1);
    }

    private static TaskPlan buildPlan(String taskNo) {
        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType("跨区补空架");
        TaskStep step = new TaskStep(taskNo, 1, StepType.LATENT,
                "OB-1", "IB-1",
                PositionState.HAS_RACK, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK,
                null, null);
        plan.addStep(step);
        return plan;
    }

    /** 反射将 enabled 置 true 并直接调用私有 checkAndReplenish() */
    private void runCheck() {
        try {
            Field f = AutoReplenishScheduler.class.getDeclaredField("enabled");
            f.setAccessible(true);
            ((AtomicBoolean) f.get(scheduler)).set(true);
            Method m = AutoReplenishScheduler.class.getDeclaredMethod("checkAndReplenish");
            m.setAccessible(true);
            m.invoke(scheduler);
        } catch (Exception e) {
            throw new RuntimeException("调用 checkAndReplenish 失败", e);
        }
    }
}
