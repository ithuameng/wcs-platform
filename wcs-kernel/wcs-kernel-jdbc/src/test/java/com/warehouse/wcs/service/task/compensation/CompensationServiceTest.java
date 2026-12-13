package com.warehouse.wcs.service.task.compensation;

import com.warehouse.wcs.model.CompensationMode;
import com.warehouse.wcs.model.CompensationTarget;
import com.warehouse.wcs.model.ExceptionType;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.config.spi.SceneConfigProvider;
import com.warehouse.wcs.service.exception.ExceptionService;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.CompensationService;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.service.task.TaskStepRuntimeStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 步骤失败补偿单测（P2-3）。
 *
 * <p>补偿是"物理已改变"之后的唯一兜底，出错代价远高于普通逻辑错误：
 * 多补一次会让 AGV 空跑、少补一次会让货留在车上没人管、补错落点会让账实彻底错位。
 * 因此每条分支都按"会不会把货搞丢"来验证。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CompensationServiceTest {

    private static final String TASK_NO = "TSK202611160001";
    private static final String FROM = "B01-02-03-01";
    private static final String TO = "B01-02-03-02";
    private static final String ABNORMAL = "EX-01-01-01";
    private static final String PALLET = "PLT-0001";

    @Mock
    private ObjectProvider<SceneConfigProvider> providerHolder;
    @Mock
    private SceneConfigProvider sceneProvider;
    @Mock
    private PositionService positionService;
    @Mock
    private TaskPlanStore taskPlanStore;
    @Mock
    private ExceptionService exceptionService;
    @Mock
    private TaskStepRuntimeStore runtimeStore;

    private CompensationService service;

    @BeforeEach
    void setUp() {
        service = new CompensationService(providerHolder, positionService, taskPlanStore, exceptionService, runtimeStore);
        when(providerHolder.getIfAvailable()).thenReturn(sceneProvider);
    }

    // ==================== 夹具 ====================

    private void config(CompensationMode mode, CompensationTarget target) {
        when(sceneProvider.getActiveScene()).thenReturn(
                SceneConfig.builder().compensationMode(mode).compensationTarget(target).build());
    }

    /** 普通车辆搬运步骤：FROM 位是 FREE（空位），说明车上装的是带托盘货物 */
    private static TaskStep vehicleStep() {
        return new TaskStep("STEP-1", TASK_NO, 1, StepKind.VEHICLE_MOVE, "LATENT", null,
                FROM, TO, PositionState.FREE, PositionState.HAS_RACK_GOODS,
                PositionState.FREE, PositionState.HAS_RACK_GOODS, "{}", null, 5, null);
    }

    private static TaskStep failedStep() {
        TaskStep step = vehicleStep();
        step.setStatus(StepStatus.FAILED);
        step.setFailReason("RCS返回失败 status=5");
        step.setPalletCode(PALLET);
        return step;
    }

    private static TaskStep compensationStep(String to) {
        return new TaskStep("COMP-1", TASK_NO, 1, StepKind.VEHICLE_MOVE, "LATENT", null,
                TO, to, null, null, null, PositionState.HAS_RACK_GOODS, "{}", null, 4, null);
    }

    private static Position position(String code, PositionState state) {
        return new Position(code, ZoneType.ABNORMAL_AREA, state, "A", 1, 1, 1);
    }

    // ==================== 配置读取：任何异常都不能阻断主流程 ====================

    @Test
    @DisplayName("无 Provider 实现 → NONE / ORIGIN（老部署零影响）")
    void defaultsWhenProviderAbsent() {
        when(providerHolder.getIfAvailable()).thenReturn(null);

        assertThat(service.currentMode()).isEqualTo(CompensationMode.NONE);
        assertThat(service.currentTarget()).isEqualTo(CompensationTarget.ORIGIN);
    }

    @Test
    @DisplayName("无激活场景 → NONE / ORIGIN")
    void defaultsWhenNoActiveScene() {
        when(sceneProvider.getActiveScene()).thenReturn(null);

        assertThat(service.currentMode()).isEqualTo(CompensationMode.NONE);
        assertThat(service.currentTarget()).isEqualTo(CompensationTarget.ORIGIN);
    }

    @Test
    @DisplayName("场景字段为 null → 兜底 NONE / ORIGIN，不抛 NPE")
    void defaultsWhenFieldsNull() {
        when(sceneProvider.getActiveScene()).thenReturn(
                SceneConfig.builder().compensationMode(null).compensationTarget(null).build());

        assertThat(service.currentMode()).isEqualTo(CompensationMode.NONE);
        assertThat(service.currentTarget()).isEqualTo(CompensationTarget.ORIGIN);
    }

    // ==================== 接管判定 ====================

    @Test
    @DisplayName("NONE：即使货在车上也不接管（老行为完全不变）")
    void notInterceptWhenDisabled() {
        config(CompensationMode.NONE, CompensationTarget.ORIGIN);

        assertThat(service.shouldIntercept(vehicleStep(), true)).isFalse();
    }

    @Test
    @DisplayName("取货未完成 → 不接管（没有物理位移，补偿是空跑）")
    void notInterceptWhenPickupNotDone() {
        config(CompensationMode.AUTO, CompensationTarget.ORIGIN);

        assertThat(service.shouldIntercept(vehicleStep(), false)).isFalse();
    }

    @Test
    @DisplayName("AUTO + 货在车上 + 车辆步骤 → 接管")
    void interceptAutoWhenPickupDone() {
        config(CompensationMode.AUTO, CompensationTarget.ORIGIN);

        assertThat(service.shouldIntercept(vehicleStep(), true)).isTrue();
    }

    @Test
    @DisplayName("MANUAL 同样接管（挂起等人工，货不能丢）")
    void interceptManualWhenPickupDone() {
        config(CompensationMode.MANUAL, CompensationTarget.HOLD);

        assertThat(service.shouldIntercept(vehicleStep(), true)).isTrue();
    }

    @Test
    @DisplayName("非车辆步骤（信号等待）→ 不接管")
    void notInterceptForNonVehicleStep() {
        config(CompensationMode.AUTO, CompensationTarget.ORIGIN);
        TaskStep step = new TaskStep("SIG-1", TASK_NO, 1, StepKind.SIGNAL_WAIT, null, "{}",
                FROM, TO, null, null, null, null, "{}", null, null, null);

        assertThat(service.shouldIntercept(step, true)).isFalse();
    }

    @Test
    @DisplayName("无车型（不占车辆资源）→ 不接管")
    void notInterceptWithoutVehicleClass() {
        config(CompensationMode.AUTO, CompensationTarget.ORIGIN);
        TaskStep step = new TaskStep("STEP-2", TASK_NO, 1, StepKind.VEHICLE_MOVE, null, null,
                FROM, TO, null, null, null, null, "{}", null, 5, null);

        assertThat(service.shouldIntercept(step, true)).isFalse();
    }

    @Test
    @DisplayName("源位或目标位缺失 → 不接管（构造不出反向搬运）")
    void notInterceptWithoutPositions() {
        config(CompensationMode.AUTO, CompensationTarget.ORIGIN);

        TaskStep noFrom = new TaskStep("STEP-3", TASK_NO, 1, StepKind.VEHICLE_MOVE, "LATENT", null,
                null, TO, null, null, null, null, "{}", null, 5, null);
        TaskStep noTo = new TaskStep("STEP-4", TASK_NO, 1, StepKind.VEHICLE_MOVE, "LATENT", null,
                FROM, null, null, null, null, null, "{}", null, 5, null);

        assertThat(service.shouldIntercept(noFrom, true)).isFalse();
        assertThat(service.shouldIntercept(noTo, true)).isFalse();
    }

    @Test
    @DisplayName("RCS 状态=6（异常可自动恢复）→ 不接管，避免与 RCS 自恢复抢跑导致搬两次")
    void notInterceptWhenRcsCanSelfRecover() {
        config(CompensationMode.AUTO, CompensationTarget.ORIGIN);
        TaskStep step = vehicleStep();
        step.setAgvStatus(6);

        assertThat(service.shouldIntercept(step, true)).isFalse();
    }

    @Test
    @DisplayName("RCS 状态=5（明确失败/取消）→ 接管")
    void interceptWhenRcsFailed() {
        config(CompensationMode.AUTO, CompensationTarget.ORIGIN);
        TaskStep step = vehicleStep();
        step.setAgvStatus(5);

        assertThat(service.shouldIntercept(step, true)).isTrue();
    }

    // ==================== 补偿步骤构造 ====================

    @Test
    @DisplayName("落点=原地待处理 → 不构造搬运步骤")
    void buildReturnsNullForHold() {
        assertThat(service.build(null, failedStep(), CompensationTarget.HOLD)).isNull();
    }

    @Test
    @DisplayName("落点=退回原货位 → 方向反向（to→from），车型沿用，落点状态按原货位形态推断")
    void buildOriginReverseMove() {
        config(CompensationMode.AUTO, CompensationTarget.ORIGIN);

        TaskStep comp = service.build(null, failedStep(), CompensationTarget.ORIGIN);

        assertThat(comp).isNotNull();
        assertThat(comp.getFromPosition()).isEqualTo(TO);
        assertThat(comp.getToPosition()).isEqualTo(FROM);
        assertThat(comp.getVehicleClass()).isEqualTo("LATENT");
        assertThat(comp.getKind()).isEqualTo(StepKind.VEHICLE_MOVE);
        assertThat(comp.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(comp.getRequestData()).isNotBlank();
    }

    @Test
    @DisplayName("原货位是空架位 → 补偿落点状态记为 HAS_RACK，不会把空架记成货物")
    void buildInfersEmptyRackPayload() {
        TaskStep step = new TaskStep("STEP-5", TASK_NO, 1, StepKind.VEHICLE_MOVE, "LATENT", null,
                FROM, TO, PositionState.HAS_RACK, PositionState.FREE,
                PositionState.FREE, PositionState.FREE, "{}", null, 5, null);

        TaskStep comp = service.build(null, step, CompensationTarget.ORIGIN);

        assertThat(comp.getAfterToState()).isEqualTo(PositionState.HAS_RACK);
    }

    @Test
    @DisplayName("落点=异常区：锁定异常区空闲位并作为目标位")
    void buildToAbnormalArea() {
        when(positionService.findAndLock(ZoneType.ABNORMAL_AREA, PositionState.FREE, TASK_NO))
                .thenReturn(position(ABNORMAL, PositionState.FREE));

        TaskStep comp = service.build(null, failedStep(), CompensationTarget.ABNORMAL_AREA);

        assertThat(comp).isNotNull();
        assertThat(comp.getToPosition()).isEqualTo(ABNORMAL);
        assertThat(comp.getFromPosition()).isEqualTo(TO);
        verify(positionService).findAndLock(ZoneType.ABNORMAL_AREA, PositionState.FREE, TASK_NO);
    }

    @Test
    @DisplayName("异常区已满 → 返回 null，由调用方降级人工（不能凭空指定落点）")
    void buildReturnsNullWhenAbnormalAreaFull() {
        when(positionService.findAndLock(ZoneType.ABNORMAL_AREA, PositionState.FREE, TASK_NO))
                .thenReturn(null);

        assertThat(service.build(null, failedStep(), CompensationTarget.ABNORMAL_AREA)).isNull();
    }

    // ==================== 待补偿登记 ====================

    @Test
    @DisplayName("登记/判定/移除；重复登记幂等（同一步骤只挂一次）")
    void pendingRegistration() {
        TaskStep step = failedStep();

        assertThat(service.isPending(step.getStepId())).isFalse();
        service.registerPending(step);
        service.registerPending(step);
        assertThat(service.isPending(step.getStepId())).isTrue();

        TaskStep removed = service.removePending(step.getStepId());
        assertThat(removed).isSameAs(step);
        assertThat(service.isPending(step.getStepId())).isFalse();
        assertThat(service.removePending(step.getStepId())).isNull();
    }

    // ==================== 收口：补偿送达 ====================

    @Test
    @DisplayName("补偿送达：落点记账 + 托盘回写 + 释放落点锁 + 原步骤 COMPENSATED + 对外回传")
    void completeLandsCargoAndSettles() {
        TaskStep origin = failedStep();
        TaskStep comp = compensationStep(ABNORMAL);
        Position slot = position(ABNORMAL, PositionState.FREE);
        assertThat(slot.casLock(PositionState.FREE, TASK_NO)).isTrue();
        when(positionService.getPosition(ABNORMAL)).thenReturn(slot);
        service.registerPending(origin);

        service.complete(comp, origin);

        verify(positionService).updateState(ABNORMAL, PositionState.HAS_RACK_GOODS, false);
        verify(positionService).setPalletCode(ABNORMAL, PALLET);
        verify(positionService).unlockPosition(ABNORMAL, PositionState.HAS_RACK_GOODS, TASK_NO, false);
        verify(taskPlanStore).onStepCompensated(origin);
        assertThat(origin.getStatus()).isEqualTo(StepStatus.COMPENSATED);
        assertThat(origin.getFailReason()).contains("已补偿至 " + ABNORMAL);
        assertThat(service.isPending(origin.getStepId())).isFalse();
    }

    @Test
    @DisplayName("落点被其他任务锁定：仍然记账（货已经在物理上送达），但不去抢别人的锁")
    void completeKeepsBookkeepingWhenLandedByOtherTask() {
        TaskStep origin = failedStep();
        TaskStep comp = compensationStep(ABNORMAL);
        Position slot = position(ABNORMAL, PositionState.FREE);
        assertThat(slot.casLock(PositionState.FREE, "OTHER-TASK")).isTrue();
        when(positionService.getPosition(ABNORMAL)).thenReturn(slot);

        service.complete(comp, origin);

        verify(positionService).updateState(ABNORMAL, PositionState.HAS_RACK_GOODS, false);
        verify(positionService, never()).unlockPosition(anyString(), any(), anyString(), anyBoolean());
        assertThat(origin.getStatus()).isEqualTo(StepStatus.COMPENSATED);
    }

    @Test
    @DisplayName("落点记账抛异常：不外抛，步骤仍按 COMPENSATED 收口（异常不能再升级成线程崩溃）")
    void completeSwallowsPositionFailure() {
        TaskStep origin = failedStep();
        TaskStep comp = compensationStep(ABNORMAL);
        when(positionService.getPosition(ABNORMAL)).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> service.complete(comp, origin)).doesNotThrowAnyException();
        assertThat(origin.getStatus()).isEqualTo(StepStatus.COMPENSATED);
        verify(taskPlanStore).onStepCompensated(origin);
    }

    @Test
    @DisplayName("无托盘码 → 不写托盘（避免把 null 覆盖到落点已有托盘）")
    void completeSkipsPalletWhenAbsent() {
        TaskStep origin = failedStep();
        origin.setPalletCode(null);
        TaskStep comp = compensationStep(ABNORMAL);
        when(positionService.getPosition(ABNORMAL)).thenReturn(position(ABNORMAL, PositionState.FREE));

        service.complete(comp, origin);

        verify(positionService, never()).setPalletCode(anyString(), any());
        assertThat(origin.getStatus()).isEqualTo(StepStatus.COMPENSATED);
    }

    // ==================== 收口：补偿失败 ====================

    @Test
    @DisplayName("补偿失败：释放落点锁 + 原步骤保持 FAILED + 回传 WMS + 落补偿异常单")
    void degradeReleasesSlotAndReports() {
        TaskStep origin = failedStep();
        TaskStep comp = compensationStep(ABNORMAL);
        Position slot = position(ABNORMAL, PositionState.FREE);
        assertThat(slot.casLock(PositionState.FREE, TASK_NO)).isTrue();
        when(positionService.getPosition(ABNORMAL)).thenReturn(slot);
        service.registerPending(origin);

        service.degrade(comp, origin, "AGV路过障碍物");

        verify(positionService).unlockPosition(ABNORMAL, PositionState.FREE, TASK_NO);
        verify(taskPlanStore).onStepFailed(origin, true);
        verify(exceptionService).reportCompensationFailed(eq(origin), contains("AGV路过障碍物"));
        assertThat(origin.getStatus()).isEqualTo(StepStatus.FAILED);
        assertThat(origin.getFailReason()).contains("补偿失败，需人工处理");
        assertThat(service.isPending(origin.getStepId())).isFalse();
    }

    @Test
    @DisplayName("补偿失败时落点锁不属本任务 → 不误释放他人锁")
    void degradeDoesNotReleaseForeignLock() {
        TaskStep origin = failedStep();
        TaskStep comp = compensationStep(ABNORMAL);
        Position slot = position(ABNORMAL, PositionState.FREE);
        assertThat(slot.casLock(PositionState.FREE, "OTHER-TASK")).isTrue();
        when(positionService.getPosition(ABNORMAL)).thenReturn(slot);

        service.degrade(comp, origin, "下发超时");

        verify(positionService, never()).unlockPosition(anyString(), any(), anyString());
        verify(exceptionService).reportCompensationFailed(eq(origin), anyString());
    }

    @Test
    @DisplayName("补偿步骤为 null（下发给合前就失败）也不能抛 NPE")
    void degradeWithoutCompensationStep() {
        TaskStep origin = failedStep();

        assertThatCode(() -> service.degrade(null, origin, "构建失败")).doesNotThrowAnyException();
        assertThat(origin.getStatus()).isEqualTo(StepStatus.FAILED);
        verify(exceptionService).reportCompensationFailed(eq(origin), anyString());
    }

    // ==================== 收口：无需搬运 ====================

    @Test
    @DisplayName("原地待处理：步骤 FAILED + 回传 WMS + 落人工异常单（保证异常不被日志淹没）")
    void settleAsFailedReportsManual() {
        TaskStep origin = failedStep();
        service.registerPending(origin);

        service.settleAsFailed(origin, "落地=原地待处理，等待人工");

        verify(taskPlanStore).onStepFailed(origin, true);
        verify(exceptionService).report(eq(ExceptionType.MANUAL), eq(TASK_NO), eq(1),
                eq(origin.getStepId()), anyString(), anyString(), anyString(), contains("原地待处理"));
        assertThat(origin.getStatus()).isEqualTo(StepStatus.FAILED);
        assertThat(origin.getFailReason()).contains("原地待处理");
        assertThat(service.isPending(origin.getStepId())).isFalse();
    }

    @Test
    @DisplayName("原始失败原因保留，补充说明追加在后（现场要能同时看到首因与处置结果）")
    void failReasonIsAppendedNotOverwritten() {
        TaskStep origin = failedStep();
        String firstCause = origin.getFailReason();

        service.settleAsFailed(origin, "无可用的补偿落点，等待人工");

        assertThat(origin.getFailReason())
                .startsWith(firstCause)
                .contains(" | ")
                .contains("无可用的补偿落点");
    }
}
