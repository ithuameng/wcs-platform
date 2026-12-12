package com.warehouse.wcs.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 区域类型的状态合法性校验（新增 CONVEYOR 输送线区）。
 *
 * <p>{@link ZoneType#isValidState(PositionState)} 是库位状态写入的实际闸门
 * （{@code Position} 的状态变更都要过这一关），所以新增区域必须在这里锁死口径。</p>
 */
class ZoneTypeTest {

    @Test
    @DisplayName("CONVEYOR 已注册，且可由编码反查")
    void conveyorRegistered() {
        assertThat(ZoneType.tryFromCode("CONVEYOR")).isEqualTo(ZoneType.CONVEYOR);
        assertThat(ZoneType.CONVEYOR.getDesc()).isEqualTo("输送线区");
    }

    @Test
    @DisplayName("CONVEYOR 允许全部四种状态（装卸/检测过程中状态会频繁切换）")
    void conveyorAllowsAllStates() {
        for (PositionState st : PositionState.values()) {
            assertThat(ZoneType.CONVEYOR.isValidState(st))
                    .as("CONVEYOR 应允许 %s", st)
                    .isTrue();
        }
    }

    @Test
    @DisplayName("回归：STORAGE 仍禁止 HAS_RACK（存储区无纯空架概念）")
    void storageStillRejectsRack() {
        assertThat(ZoneType.STORAGE.isValidState(PositionState.HAS_RACK)).isFalse();
        assertThat(ZoneType.STORAGE.isValidState(PositionState.HAS_RACK_GOODS)).isTrue();
    }

    @Test
    @DisplayName("LIFO 显式放行时 STORAGE 才接受 HAS_RACK，普通路径仍拒绝")
    void lifoOnlyStorageRackExemption() {
        assertThat(PositionState.isValidForZone(
                PositionState.HAS_RACK, ZoneType.STORAGE)).isFalse();
        assertThat(PositionState.isValidForZone(
                PositionState.HAS_RACK, ZoneType.STORAGE, false)).isFalse();
        assertThat(PositionState.isValidForZone(
                PositionState.HAS_RACK, ZoneType.STORAGE, true)).isTrue();
        assertThat(PositionState.isValidForZone(
                PositionState.HAS_RACK_GOODS, ZoneType.STORAGE, false)).isTrue();
    }
}
