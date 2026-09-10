package com.warehouse.wcs.service.task;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.step.DispatchHandler;
import com.warehouse.wcs.service.task.step.LockHandler;
import com.warehouse.wcs.service.task.step.ValidateHandler;
import com.warehouse.wcs.spi.AgvDriver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 执行引擎运行期状态机（AGV 回调）单元测试 —— 覆盖最复杂的容错逻辑：
 *   - RCS 回调中间状态（继续等待 / 取货完成提前释放 FROM 位、暂存托盘码）
 *   - RCS 回调完成（status=4 → 步骤 DONE、palletCode 转移、释放仓位）
 *   - RCS 回调异常（status=5/6 → 步骤 FAILED）
 *   - 状态一致性补偿（FROM 释放成功但 TO 释放失败时回锁 FROM）
 *
 * 通过 executeStep（agvDriver.isEnabled()=false 跳过真实 RCS 下发）将步骤送入 EXECUTING，
 * 再驱动 handleRcsCallback 验证运行期状态转换。
 */
class StepExecutorRuntimeTest {

    @Mock
    private PositionService ps;
    @Mock
    private AgvTaskQueue queue;
    @Mock
    private TaskPlanStore store;

    private StepExecutor executor;

    private AgvDriver agvDriver;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        agvDriver = mock(AgvDriver.class);
        when(agvDriver.isEnabled()).thenReturn(false); // 关闭真实 RCS 下发

        ValidateHandler validateHandler = new ValidateHandler(ps, store);
        LockHandler lockHandler = new LockHandler(ps, store);
        DispatchHandler dispatchHandler = new DispatchHandler(agvDriver, store);

        executor = new StepExecutor(ps, queue, store, agvDriver,
                validateHandler, lockHandler, dispatchHandler);
    }

    private Position pos(String code, ZoneType zone, PositionState state) {
        return new Position(code, zone, state, "A", 1, 1, 1);
    }

    /** 让步骤走完 Phase1/2 进入 EXECUTING（注册到待回调映射） */
    private TaskStep enterExecuting(String taskNo, StepType type, String from, String to,
                                    PositionState expFrom, PositionState expTo,
                                    PositionState aftFrom, PositionState aftTo,
                                    Position fromPos, Position toPos) {
        TaskStep step = new TaskStep(taskNo, 1, type, from, to, expFrom, expTo, aftFrom, aftTo, "{}", "A");
        step.setAssignedAgvId("AGV1");
        when(ps.getPosition(from)).thenReturn(fromPos);
        when(ps.getPosition(to)).thenReturn(toPos);
        when(ps.lockPosition(anyString(), any(), anyString())).thenReturn(true);
        executor.executeStep(step);
        assertThat(step.getStatus()).isEqualTo(StepStatus.EXECUTING);
        return step;
    }

    // ==================== 完成回调：palletCode 转移 ====================

    @Test
    void callback_status4_completesStepAndTransfersPallet() {
        TaskStep step = enterExecuting("T1", StepType.CARRY, "B1", "ST1",
                PositionState.HAS_RACK_GOODS, null, PositionState.HAS_RACK, PositionState.HAS_RACK_GOODS,
                pos("B1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS),
                pos("ST1", ZoneType.STORAGE, PositionState.FREE));
        step.setPalletCode("P1"); // 模拟取货已完成、托盘码已暂存到步骤上

        executor.handleRcsCallback(step.getStepId(), 4, null);

        assertThat(step.getStatus()).isEqualTo(StepStatus.DONE);
        // 完成回调：TO 位变为 HAS_RACK_GOODS，托盘码从 FROM 转移到 TO
        verify(ps).setPalletCode("ST1", "P1");
    }

    // ==================== 中间状态：取货完成，继续等待 ====================

    @Test
    void callback_status3_pickupCompleted_keepsWaitingAndReleasesFrom() {
        Position fromPos = pos("B1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS);
        fromPos.setPalletCode("P9"); // FROM 位当前承载托盘

        TaskStep step = enterExecuting("T2", StepType.CARRY, "B1", "ST1",
                PositionState.HAS_RACK_GOODS, null, PositionState.HAS_RACK, PositionState.HAS_RACK_GOODS,
                fromPos, pos("ST1", ZoneType.STORAGE, PositionState.FREE));

        executor.handleRcsCallback(step.getStepId(), 3, 3);

        // 取货完成：步骤仍在等待后续回调（未完成）
        assertThat(step.getStatus()).isEqualTo(StepStatus.EXECUTING);
        assertThat(executor.isPickupCompleted(step.getStepId())).isTrue();
        // 取货完成时提前释放 FROM 位并暂存托盘码（清空 FROM 位上的托盘码）
        verify(ps).setPalletCode("B1", null);
    }

    // ==================== 异常回调：步骤失败 ====================

    @Test
    void callback_status5_marksStepFailedAndReleasesAgv() {
        TaskStep step = enterExecuting("T3", StepType.CARRY, "B1", "ST1",
                PositionState.HAS_RACK_GOODS, null, PositionState.HAS_RACK, PositionState.HAS_RACK_GOODS,
                pos("B1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS),
                pos("ST1", ZoneType.STORAGE, PositionState.FREE));

        executor.handleRcsCallback(step.getStepId(), 5, null);

        assertThat(step.getStatus()).isEqualTo(StepStatus.FAILED);
        verify(queue).onAgvIdle("AGV1");
    }


    // ==================== 人工强制完成：异常兜底 ====================

    @Test
    void forceComplete_failedStep_completesWithoutDoubleReleasingAgv() {
        TaskStep step = enterExecuting("T5", StepType.CARRY, "B1", "ST1",
                PositionState.HAS_RACK_GOODS, null, PositionState.HAS_RACK, PositionState.HAS_RACK_GOODS,
                pos("B1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS),
                pos("ST1", ZoneType.STORAGE, PositionState.FREE));

        executor.handleRcsCallback(step.getStepId(), 6, null); // 异常 → FAILED（已释放一次 AGV）
        assertThat(step.getStatus()).isEqualTo(StepStatus.FAILED);
        assertThat(step.isAgvReleased()).isTrue();

        assertThat(executor.forceCompleteFailedStep(step)).isTrue();

        assertThat(step.getStatus()).isEqualTo(StepStatus.DONE);
        assertThat(step.getFailReason()).isNull();
        // 已释放过的 AGV 不再二次释放（旧槽位模式下会导致同一台车重复分派）
        verify(queue, times(1)).onAgvIdle("AGV1");
    }

    @Test
    void forceComplete_failedStepWithPickupDone_doesNotTouchFromPosition() {
        Position fromPos = pos("B1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS);
        fromPos.setPalletCode("P9"); // FROM 位承载托盘

        TaskStep step = enterExecuting("T7", StepType.CARRY, "B1", "ST1",
                PositionState.HAS_RACK_GOODS, null, PositionState.HAS_RACK, PositionState.HAS_RACK_GOODS,
                fromPos, pos("ST1", ZoneType.STORAGE, PositionState.FREE));
        when(store.findStepByStepId(step.getStepId())).thenReturn(step); // 步骤在 planMap 中（生产实际）

        executor.handleRcsCallback(step.getStepId(), 3, 3); // 取货完成：释放 FROM 位、暂存托盘码 P9
        assertThat(step.isPickupCompleted()).isTrue();

        executor.handleRcsCallback(step.getStepId(), 5, null); // 后续失败 → FAILED（内存标记被清理）
        assertThat(step.getStatus()).isEqualTo(StepStatus.FAILED);
        assertThat(executor.isPickupCompleted(step.getStepId())).isTrue(); // 内存标记已丢，但持久化标记仍在

        assertThat(executor.forceCompleteFailedStep(step)).isTrue();

        assertThat(step.getStatus()).isEqualTo(StepStatus.DONE);
        // 取货已完成 → FROM 位严格保持取货后的结果：不得二次解锁、不得改写状态、不得再次清托盘码
        verify(ps, times(1)).unlockPosition(eq("B1"), any(), anyString());
        verify(ps, never()).updateState(eq("B1"), any());
        verify(ps, times(1)).setPalletCode(eq("B1"), any());
        // TO 位照常落位 + 托盘码转移
        verify(ps).updateState("ST1", PositionState.HAS_RACK_GOODS);
        verify(ps).setPalletCode("ST1", "P9");
    }

    @Test
    void forceComplete_nonFailedStep_rejected() {
        TaskStep step = enterExecuting("T6", StepType.CARRY, "B1", "ST1",
                PositionState.HAS_RACK_GOODS, null, PositionState.HAS_RACK, PositionState.HAS_RACK_GOODS,
                pos("B1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS),
                pos("ST1", ZoneType.STORAGE, PositionState.FREE));

        assertThat(executor.forceCompleteFailedStep(step)).isFalse();
        assertThat(step.getStatus()).isEqualTo(StepStatus.EXECUTING);
        assertThat(executor.isPickupCompleted(step.getStepId())).isFalse();
    }

    // ==================== 状态一致性：TO 释放失败不阻断步骤完成 ====================

    @Test
    void callback_status4_toReleaseFails_stepStillCompletes() {
        TaskStep step = enterExecuting("T4", StepType.LATENT, "B1", "D1",
                PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                pos("B1", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS),
                pos("D1", ZoneType.DOCK, PositionState.FREE));

        // FROM 位释放成功；TO 位释放失败（模拟并发被占用） → 部分失败需告警但不崩溃
        when(ps.unlockPosition("B1", PositionState.FREE, "T4")).thenReturn(true);
        when(ps.unlockPosition("D1", PositionState.HAS_RACK_GOODS, "T4")).thenReturn(false);

        executor.handleRcsCallback(step.getStepId(), 4, null);

        // 即便 TO 位解锁失败，步骤仍标记为完成；系统记录不一致并等待人工干预
        assertThat(step.getStatus()).isEqualTo(StepStatus.DONE);
        // TO 位的释放尝试确实被执行（失败被捕获，未抛异常）
        verify(ps).unlockPosition("D1", PositionState.HAS_RACK_GOODS, "T4");
    }
}
