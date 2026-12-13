package com.warehouse.wcs.service.task.gate;

import com.warehouse.wcs.model.LockReleaseMode;
import com.warehouse.wcs.model.LocationLock;
import com.warehouse.wcs.model.LocationLockType;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.exception.ExceptionService;
import com.warehouse.wcs.service.position.LocationLockService;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.spi.DeviceOnlineProvider;
import com.warehouse.wcs.spi.DispatchGuardProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * 派单门禁第五证（P4-3）：库位无业务锁。
 *
 * <p>业务锁不改变库位状态，门禁若不单独拦它，就会出现"库位看起来完全正常、
 * 派单照发"的情况 —— 那"库位无业务锁"这条证就是空的。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DispatchGateTest {

    private static final String FROM = "B01-02-03-01";
    private static final String TO = "B01-02-03-02";

    @Mock
    private PositionService positionService;

    @Mock
    private ExceptionService exceptionService;

    @Mock
    private LocationLockService locationLockService;

    @Mock
    private ObjectProvider<DeviceOnlineProvider> deviceOnlineProvider;

    @Mock
    private ObjectProvider<DispatchGuardProvider> guardProvider;

    private DispatchGate gate;

    @BeforeEach
    void setUp() {
        gate = new DispatchGate(positionService, exceptionService, locationLockService,
                deviceOnlineProvider, guardProvider);
        ReflectionTestUtils.setField(gate, "enabled", true);
        stubPosition(FROM, PositionState.FREE);
        stubPosition(TO, PositionState.FREE);
    }

    private void stubPosition(String code, PositionState state) {
        Position position = new Position(code, "TEST", state, "A", 1, 1, 1);
        when(positionService.getPosition(code)).thenReturn(position);
    }

    private void stubBusinessLock(String code, LocationLockType type) {
        LocationLock lock = new LocationLock("L-" + code, code, type, "锁定原因",
                LockReleaseMode.MANUAL, null, "REF-1", "admin", System.currentTimeMillis());
        when(locationLockService.hasLock(code)).thenReturn(true);
        when(locationLockService.summary(code)).thenReturn(type.getDesc());
        when(locationLockService.listByLocation(code)).thenReturn(Collections.singletonList(lock));
    }

    private static TaskStep step(PositionState expectFrom, PositionState expectTo) {
        TaskStep step = new TaskStep("T1", 1, null, FROM, TO,
                expectFrom, expectTo, null, null, null, null);
        step.setStatus(StepStatus.PENDING);
        return step;
    }

    @Test
    @DisplayName("源位有业务锁 → 阻塞，原因可读并含锁类型")
    void blocksWhenSourceHasBusinessLock() {
        stubBusinessLock(FROM, LocationLockType.QC);

        String reason = gate.check(step(null, null));

        assertThat(reason)
                .isNotNull()
                .contains("源位被业务锁占用")
                .contains(FROM)
                .contains(LocationLockType.QC.getDesc());
    }

    @Test
    @DisplayName("目标位有业务锁 → 阻塞")
    void blocksWhenTargetHasBusinessLock() {
        stubBusinessLock(TO, LocationLockType.ISOLATION);

        String reason = gate.check(step(null, null));

        assertThat(reason)
                .isNotNull()
                .contains("目标位被业务锁占用")
                .contains(TO);
    }

    @Test
    @DisplayName("无任何锁、状态匹配 → 放行")
    void passesWhenNoLock() {
        assertThat(gate.check(step(null, null))).isNull();
    }

    @Test
    @DisplayName("业务锁优先于状态不符：报锁而不是报状态，避免现场误判")
    void businessLockTakesPrecedenceOverStateMismatch() {
        stubPosition(FROM, PositionState.HAS_RACK_GOODS);
        stubBusinessLock(FROM, LocationLockType.HOLD);

        String reason = gate.check(step(PositionState.FREE, null));

        assertThat(reason).isNotNull().contains("业务锁");
        assertThat(reason).doesNotContain("期望");
    }

    @Test
    @DisplayName("他人任务占用优先于业务锁：先报占用，指向真正该处理的问题")
    void otherTaskLockTakesPrecedenceOverBusinessLock() {
        Position occupied = new Position(FROM, "TEST", PositionState.FREE, "A", 1, 1, 1);
        assertThat(occupied.casLock(PositionState.FREE, "OTHER-TASK")).isTrue();
        when(positionService.getPosition(FROM)).thenReturn(occupied);
        stubBusinessLock(FROM, LocationLockType.HOLD);

        String reason = gate.check(step(null, null));

        assertThat(reason).isNotNull().contains("被其他任务占用");
    }

    @Test
    @DisplayName("总开关关闭 → 完全放行（现场联调退路）")
    void disabledGateLetsEverythingThrough() {
        ReflectionTestUtils.setField(gate, "enabled", false);
        stubBusinessLock(FROM, LocationLockType.QC);

        assertThat(gate.check(step(null, null))).isNull();
    }

    @Test
    @DisplayName("终态步骤不再校验（重启恢复路径不被二次拦截）")
    void terminalStepSkipsCheck() {
        stubBusinessLock(FROM, LocationLockType.QC);
        TaskStep step = step(null, null);
        step.setStatus(StepStatus.DONE);

        assertThat(gate.check(step)).isNull();
    }

    @Test
    @DisplayName("就绪守卫无实现 → 跳过该证，放行（缺 Bean 不阻断派单）")
    void guardAbsentSkipsCheck() {
        assertThat(gate.check(step(null, null))).isNull();
    }

    @Test
    @DisplayName("就绪守卫返回原因 → 阻塞并原样展示（输送线运行中等运行期条件）")
    void guardBlocksWithReason() {
        DispatchGuardProvider guard = ctx -> "输送线正在运行，暂不可取货";
        when(guardProvider.getIfAvailable()).thenReturn(guard);

        String reason = gate.check(step(null, null));

        assertThat(reason).isEqualTo("输送线正在运行，暂不可取货");
    }
}
