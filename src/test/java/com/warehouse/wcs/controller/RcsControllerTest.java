package com.warehouse.wcs.controller;

import com.warehouse.wcs.dto.RcsPickPermissionDto;
import com.warehouse.wcs.dto.RcsPickPermissionResponse;
import com.warehouse.wcs.dto.RcsResultDto;
import com.warehouse.wcs.dto.RcsTaskReturnDto;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * RcsController 测试（缺口 B 一部分）：取卸货权限比对与 RCS 任务回传入口。
 */
class RcsControllerTest {

    private StepExecutor stepExecutor;
    private TaskPlanStore taskPlanStore;
    private PositionService positionService;
    private RcsController controller;

    @BeforeEach
    void setUp() {
        stepExecutor = mock(StepExecutor.class);
        taskPlanStore = mock(TaskPlanStore.class);
        positionService = mock(PositionService.class);
        controller = new RcsController(stepExecutor, taskPlanStore, positionService);
    }

    private TaskStep step(String from, String to,
                          PositionState expectFrom, PositionState expectTo) {
        TaskStep s = new TaskStep("T1", 1, StepType.LATENT, from, to,
                expectFrom, expectTo, PositionState.FREE, PositionState.HAS_RACK_GOODS, "{}", "A");
        s.setStatus(StepStatus.EXECUTING);
        return s;
    }

    private RcsPickPermissionDto pickDto(String batch, String type) {
        RcsPickPermissionDto dto = new RcsPickPermissionDto();
        dto.setBatchNumber(batch);
        dto.setTaskType(type);
        return dto;
    }

    @Test
    @DisplayName("取卸货权限：stepId 不存在 → code=1")
    void pickPermission_stepNotFound() {
        when(taskPlanStore.findStepByStepId("X")).thenReturn(null);

        RcsPickPermissionResponse resp = controller.rcsPickPlacePermission(pickDto("X", "PICK"));

        assertThat(resp.getCode()).isEqualTo(1);
        assertThat(resp.getMsg()).contains("未找到");
    }

    @Test
    @DisplayName("取卸货权限：PICK 仓位为空 → code=2")
    void pickPermission_fromNull() {
        when(taskPlanStore.findStepByStepId("S1")).thenReturn(step(null, "TO", PositionState.HAS_RACK_GOODS, null));

        RcsPickPermissionResponse resp = controller.rcsPickPlacePermission(pickDto("S1", "PICK"));

        assertThat(resp.getCode()).isEqualTo(2);
    }

    @Test
    @DisplayName("取卸货权限：PLACE 无期望状态约束 → 直接允许")
    void pickPermission_placeNoExpectedState() {
        when(taskPlanStore.findStepByStepId("S1")).thenReturn(step("FROM", "TO", PositionState.HAS_RACK_GOODS, null));

        RcsPickPermissionResponse resp = controller.rcsPickPlacePermission(pickDto("S1", "PLACE"));

        assertThat(resp.getAllowed()).isTrue();
        assertThat(resp.getPositionCode()).isEqualTo("TO");
    }

    @Test
    @DisplayName("取卸货权限：PICK 实际状态与期望一致 → 允许")
    void pickPermission_pickMatch() {
        when(taskPlanStore.findStepByStepId("S1")).thenReturn(step("FROM", "TO", PositionState.HAS_RACK_GOODS, null));
        when(positionService.getPosition("FROM")).thenReturn(
                new Position("FROM", ZoneType.INBOUND_BUFFER, PositionState.HAS_RACK_GOODS, "A", 1, 1, 1));

        RcsPickPermissionResponse resp = controller.rcsPickPlacePermission(pickDto("S1", "PICK"));

        assertThat(resp.getAllowed()).isTrue();
        assertThat(resp.getPositionCode()).isEqualTo("FROM");
    }

    @Test
    @DisplayName("取卸货权限：PICK 实际状态与期望不一致 → 拒绝")
    void pickPermission_pickMismatch() {
        when(taskPlanStore.findStepByStepId("S1")).thenReturn(step("FROM", "TO", PositionState.HAS_RACK_GOODS, null));
        when(positionService.getPosition("FROM")).thenReturn(
                new Position("FROM", ZoneType.INBOUND_BUFFER, PositionState.FREE, "A", 1, 1, 1));

        RcsPickPermissionResponse resp = controller.rcsPickPlacePermission(pickDto("S1", "PICK"));

        assertThat(resp.getAllowed()).isFalse();
        assertThat(resp.getReason()).contains("期望状态");
    }

    @Test
    @DisplayName("取卸货权限：PLACE 仓位不存在 → code=3")
    void pickPermission_placePositionNotFound() {
        when(taskPlanStore.findStepByStepId("S1")).thenReturn(step("FROM", "TO", null, PositionState.FREE));
        when(positionService.getPosition("TO")).thenReturn(null);

        RcsPickPermissionResponse resp = controller.rcsPickPlacePermission(pickDto("S1", "PLACE"));

        assertThat(resp.getCode()).isEqualTo(3);
        assertThat(resp.getMsg()).contains("仓位不存在");
    }

    @Test
    @DisplayName("RCS 任务回传：透传调用 StepExecutor.handleRcsCallback 并返回 code=0")
    void rcsTaskResultBack() {
        RcsResultDto dto = new RcsResultDto();
        dto.setBatchNumber("B1");
        dto.setStatus(4);
        dto.setPickupCompleted(true);

        RcsTaskReturnDto resp = controller.rcsTaskResultBack(dto);

        assertThat(resp.getCode()).isEqualTo(0);
        verify(stepExecutor).handleRcsCallback("B1", 4, true);
    }
}
