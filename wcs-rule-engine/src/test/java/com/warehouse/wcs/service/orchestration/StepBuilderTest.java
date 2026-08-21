package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.position.PositionService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link StepBuilder} 工具类单测：步骤构建、区域校验、RCS 请求体拼装。
 */
class StepBuilderTest {

    private static final String AISLE = "A";

    @Test
    void generateStepId_hasCorrectPrefixAndLength() {
        String id1 = StepBuilder.generateStepId();
        String id2 = StepBuilder.generateStepId();
        assertThat(id1).startsWith("STEP_");
        // 雪花算法生成19位数字ID，加上"STEP_"前缀共24位
        assertThat(id1).hasSize(5 + 19);
        assertThat(id1).isNotEqualTo(id2);
    }

    @Test
    void buildRequestData_containsSourceTargetAndTransport() {
        String json = StepBuilder.buildRequestData("STEP_ABC", StepType.CARRY, "F1", "T1");
        assertThat(json).contains("F1").contains("T1");
    }

    @Test
    void buildRequestData_withMaxHeight_writesShelfLimit() {
        String json = StepBuilder.buildRequestData("STEP_ABC", StepType.CARRY, "F1", "T1", 2800);
        assertThat(json).contains("shelfHeightUpperLimit").contains("2800");
    }

    @Test
    void validateZone_nullState_noThrow() {
        PositionService ps = mock(PositionService.class);
        StepBuilder.validateZone(ps, "X1", null, 1, "afterFrom"); // 不应抛异常
    }

    @Test
    void validateZone_nullPosition_noThrow() {
        PositionService ps = mock(PositionService.class);
        when(ps.getPosition("X1")).thenReturn(null);
        StepBuilder.validateZone(ps, "X1", PositionState.FREE, 1, "afterFrom"); // 不应抛异常
    }

    @Test
    void validateZone_validStateForZone_noThrow() {
        PositionService ps = mock(PositionService.class);
        when(ps.getPosition("X1")).thenReturn(new Position("X1", ZoneType.STORAGE, PositionState.FREE, AISLE, 1, 1, 1));
        StepBuilder.validateZone(ps, "X1", PositionState.FREE, 1, "afterFrom"); // STORAGE 允许 FREE
    }

    @Test
    void validateZone_invalidStateForZone_throws() {
        PositionService ps = mock(PositionService.class);
        // STORAGE 永久禁止 HAS_RACK，因此该校验应抛异常
        when(ps.getPosition("X1")).thenReturn(new Position("X1", ZoneType.STORAGE, PositionState.FREE, AISLE, 1, 1, 1));
        assertThatThrownBy(() -> StepBuilder.validateZone(ps, "X1", PositionState.HAS_RACK, 3, "afterFrom"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("X1");
    }

    @Test
    void buildStep_assemblesTaskStepWithExpectedFields() {
        PositionService ps = mock(PositionService.class);
        when(ps.getPosition("F1")).thenReturn(new Position("F1", ZoneType.STORAGE, PositionState.FREE, AISLE, 1, 1, 1));
        when(ps.getPosition("T1")).thenReturn(new Position("T1", ZoneType.STORAGE, PositionState.FREE, AISLE, 1, 1, 1));

        TaskStep step = StepBuilder.buildStep(ps, "STEP_1", "TASK1", 1, StepType.CARRY,
                "F1", "T1", PositionState.HAS_RACK_GOODS, PositionState.FREE,
                PositionState.FREE, PositionState.HAS_RACK_GOODS, "{}", AISLE);

        assertThat(step.getStepId()).isEqualTo("STEP_1");
        assertThat(step.getTaskNo()).isEqualTo("TASK1");
        assertThat(step.getStepNo()).isEqualTo(1);
        assertThat(step.getStepType()).isEqualTo(StepType.CARRY);
        assertThat(step.getFromPosition()).isEqualTo("F1");
        assertThat(step.getToPosition()).isEqualTo("T1");
        assertThat(step.getAfterFromState()).isEqualTo(PositionState.FREE);
        assertThat(step.getAfterToState()).isEqualTo(PositionState.HAS_RACK_GOODS);
        assertThat(step.getStorageAisleCode()).isEqualTo(AISLE);
    }
}
