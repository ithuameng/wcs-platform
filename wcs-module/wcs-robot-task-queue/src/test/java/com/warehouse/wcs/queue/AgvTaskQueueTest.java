package com.warehouse.wcs.queue;

import com.warehouse.wcs.config.AgvFleetConfig;
import com.warehouse.wcs.config.AgvFleetConfig.AgvInfo;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * AgvTaskQueue 多 AGV 并发调度单测（纯 mock，不启 Spring）。
 *
 * 覆盖核心：
 *  - 空闲 AGV 立即执行 / 全忙入共享队列
 *  - onAgvIdle 从队列取下一个并执行（Double-check 防丢失唤醒）
 *  - 巷道优先调度（多数巷道优先）
 *  - 防饥饿（等待超时的步骤强制出队）
 *  - removeByTaskNo / clearAll / forceIdle / getFleetStatus
 *  - 非法入参（null）安全拒绝
 */
class AgvTaskQueueTest {

    private AgvFleetConfig fleetConfig;
    private AgvTaskQueue queue;
    private final java.util.List<TaskStep> executed =
            Collections.synchronizedList(new java.util.ArrayList<>());

    @BeforeEach
    void setUp() {
        fleetConfig = mock(AgvFleetConfig.class);
        when(fleetConfig.getByType(StepType.LATENT))
                .thenReturn(Collections.singletonList(new AgvInfo("LATENT-01")));
        when(fleetConfig.getByType(StepType.CARRY))
                .thenReturn(Collections.singletonList(new AgvInfo("CARRY-01")));
        queue = new AgvTaskQueue(fleetConfig, false, 30000, false);
        queue.setExecutor(executed::add);
    }

    private TaskStep step(String taskNo, int stepNo, StepType type, String aisle) {
        return new TaskStep(taskNo, stepNo, type, "FROM", "TO",
                PositionState.FREE, PositionState.FREE, PositionState.FREE, PositionState.FREE,
                "{}", aisle);
    }

    private void waitExecuted(int n) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (executed.size() < n && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
    }

    @Test
    void submitToIdleAgv_executesImmediately() throws InterruptedException {
        queue.submit(StepType.LATENT, step("T1", 1, StepType.LATENT, "A"));
        waitExecuted(1);

        assertThat(executed).hasSize(1);
        assertThat(executed.get(0).getAssignedAgvId()).isEqualTo("LATENT-01");
        assertThat(queue.isBusy("LATENT-01")).isTrue();
    }

    @Test
    void submitWhenBusy_enqueuesAndDrainsOnIdle() throws InterruptedException {
        // 占用唯一潜伏 AGV
        queue.submit(StepType.LATENT, step("T1", 1, StepType.LATENT, "A"));
        waitExecuted(1);

        TaskStep s2 = step("T2", 1, StepType.LATENT, "B");
        queue.submit(StepType.LATENT, s2);
        assertThat(queue.getQueueSize(StepType.LATENT)).isEqualTo(1);
        assertThat(queue.isBusy("LATENT-01")).isTrue();

        int before = executed.size();
        queue.onAgvIdle("LATENT-01");
        waitExecuted(before + 1);

        assertThat(queue.getQueueSize(StepType.LATENT)).isEqualTo(0);
        assertThat(executed).contains(s2);
    }

    @Test
    void onAgvIdle_unknownAgvId_isIgnored() {
        // 不应抛异常
        queue.onAgvIdle("UNKNOWN-99");
        assertThat(queue.isBusy("UNKNOWN-99")).isFalse();
    }

    @Test
    void aislePriority_picksMajorityAisleEarliest() throws InterruptedException {
        // 开启巷道优先调度
        queue = new AgvTaskQueue(fleetConfig, true, 30000, false);
        queue.setExecutor(executed::add);
        queue.submit(StepType.LATENT, step("T0", 1, StepType.LATENT, "Z")); // 占用
        waitExecuted(1);

        // 入队顺序：B1, A1, A2  → 巷道 A 有 2 个（多数），B 有 1 个
        queue.submit(StepType.LATENT, step("TB", 1, StepType.LATENT, "B"));
        queue.submit(StepType.LATENT, step("TA1", 1, StepType.LATENT, "A"));
        queue.submit(StepType.LATENT, step("TA2", 1, StepType.LATENT, "A"));
        assertThat(queue.getQueueSize(StepType.LATENT)).isEqualTo(3);

        int before = executed.size();
        queue.onAgvIdle("LATENT-01");
        waitExecuted(before + 1);

        TaskStep picked = executed.get(executed.size() - 1);
        // FIFO 会取 B1，巷道优先应取多数巷道 A 中最早入队的 TA1
        assertThat(picked.getStorageAisleCode()).isEqualTo("A");
        assertThat(picked.getTaskNo()).isEqualTo("TA1");
    }

    @Test
    void starvation_oldestStepForcedOutDespiteAisle() throws InterruptedException {
        // 极小 maxWaitMs（1ms）触发防饥饿
        queue = new AgvTaskQueue(fleetConfig, true, 1, false);
        queue.setExecutor(executed::add);
        queue.submit(StepType.LATENT, step("T0", 1, StepType.LATENT, "Z"));
        waitExecuted(1);

        // 入队：A_OLD(早), B1, B2（巷道 B 占多数）+ A_OLD 等待最久
        queue.submit(StepType.LATENT, step("A_OLD", 1, StepType.LATENT, "A"));
        queue.submit(StepType.LATENT, step("TB1", 1, StepType.LATENT, "B"));
        queue.submit(StepType.LATENT, step("TB2", 1, StepType.LATENT, "B"));
        Thread.sleep(15); // 让 A_OLD 等待超过 1ms

        int before = executed.size();
        queue.onAgvIdle("LATENT-01");
        waitExecuted(before + 1);

        TaskStep picked = executed.get(executed.size() - 1);
        // 防饥饿优先：等待最久的 A_OLD 即使巷道不占优也应被强制出队
        assertThat(picked.getTaskNo()).isEqualTo("A_OLD");
    }

    @Test
    void removeByTaskNo_removesAllMatchingSteps() throws InterruptedException {
        queue.submit(StepType.LATENT, step("TX", 1, StepType.LATENT, "A"));
        waitExecuted(1);
        queue.submit(StepType.LATENT, step("TX", 2, StepType.LATENT, "B"));
        queue.submit(StepType.LATENT, step("TX", 3, StepType.LATENT, "C"));

        assertThat(queue.getQueueSize(StepType.LATENT)).isEqualTo(2);
        int removed = queue.removeByTaskNo("TX");
        assertThat(removed).isEqualTo(2);
        assertThat(queue.getQueueSize(StepType.LATENT)).isEqualTo(0);
    }

    @Test
    void clearAll_andForceIdle_resetState() throws InterruptedException {
        queue.submit(StepType.LATENT, step("T1", 1, StepType.LATENT, "A"));
        waitExecuted(1);
        queue.submit(StepType.LATENT, step("T2", 1, StepType.LATENT, "B"));
        assertThat(queue.getQueueSize(StepType.LATENT)).isEqualTo(1);

        queue.clearAll();
        assertThat(queue.getQueueSize(StepType.LATENT)).isEqualTo(0);
        // clearAll 会重置所有 AGV 忙闲标记
        assertThat(queue.isBusy("LATENT-01")).isFalse();

        assertThat(queue.forceIdle("LATENT-01")).isTrue();
        assertThat(queue.isBusy("LATENT-01")).isFalse();
        assertThat(queue.forceIdle("UNKNOWN-99")).isFalse();
    }

    @Test
    void getFleetStatus_reportsAllAgvs() {
        List<AgvTaskQueue.AgvStatus> status = queue.getFleetStatus();
        assertThat(status).hasSize(2);
        assertThat(status).anyMatch(s -> s.type == StepType.LATENT && "LATENT-01".equals(s.agvId));
        assertThat(status).anyMatch(s -> s.type == StepType.CARRY && "CARRY-01".equals(s.agvId));
    }

    @Test
    void submit_nullArgs_rejectedSafely() throws InterruptedException {
        queue.submit(null, step("T1", 1, StepType.LATENT, "A"));
        queue.submit(StepType.LATENT, null);
        Thread.sleep(100);
        assertThat(executed).isEmpty();
        assertThat(queue.getQueueSize(StepType.LATENT)).isEqualTo(0);
    }

    @Test
    void hotUpdate_aislePrioritySwitch() throws InterruptedException {
        assertThat(queue.isLatentBusy()).isFalse();
        queue.setAislePriorityEnabled(true);
        queue.setAislePriorityMaxWaitMs(5000);
        // 仅验证热更新不抛异常且队列仍可用
        CountDownLatch latch = new CountDownLatch(1);
        queue.setExecutor(s -> latch.countDown());
        queue.submit(StepType.CARRY, step("C1", 1, StepType.CARRY, "A"));
        assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
    }
}
