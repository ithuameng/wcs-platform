package com.warehouse.wcs.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Position 区域配置快照「配置优先、枚举兜底」判定测试。
 *
 * <p>核心场景：数据库 t_zone_type 的 allowedStates 配置可覆盖 ZoneType 枚举的默认口径，
 * 例如把存储区放开 HAS_RACK 以支持落地空架（无需改代码）。</p>
 */
class PositionZoneConfigTest {

    private static Position pos(String code, String zoneCode, PositionState state) {
        return new Position(code, zoneCode, state, "B", 1, 1, 1, null, null, null);
    }

    private static ZoneTypeConfig config(String zoneCode, String category, PositionState... states) {
        Set<PositionState> set = EnumSet.noneOf(PositionState.class);
        for (PositionState s : states) {
            set.add(s);
        }
        return ZoneTypeConfig.builder()
                .zoneCode(zoneCode)
                .zoneName(zoneCode)
                .zoneCategory(category)
                .allowedStates(set)
                .sortOrder(0)
                .enabled(true)
                .build();
    }

    @Test
    @DisplayName("配置放开后：STORAGE 库位允许 HAS_RACK（覆盖枚举默认禁止）")
    void configAllowsRackInStorage() {
        Position p = pos("B-L01-S01-D01-F01", "STORAGE", PositionState.FREE);
        // 无配置时按枚举口径：存储区默认禁止 HAS_RACK
        assertThat(p.isStateAllowed(PositionState.HAS_RACK)).isFalse();

        p.applyZoneConfig(config("STORAGE", "STORAGE", PositionState.FREE,
                PositionState.HAS_RACK, PositionState.HAS_RACK_GOODS, PositionState.LOCKED));

        // 配置优先：放行
        assertThat(p.isStateAllowed(PositionState.HAS_RACK)).isTrue();
        assertThat(p.updateState(PositionState.HAS_RACK)).isTrue();
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK);
    }

    @Test
    @DisplayName("配置未放开时：STORAGE 库位仍拒绝 HAS_RACK，且状态保持不变")
    void configKeepsRackRejectedInStorage() {
        Position p = pos("B-L01-S01-D01-F01", "STORAGE", PositionState.FREE);
        p.applyZoneConfig(config("STORAGE", "STORAGE", PositionState.FREE,
                PositionState.HAS_RACK_GOODS, PositionState.LOCKED));

        assertThat(p.isStateAllowed(PositionState.HAS_RACK)).isFalse();
        assertThat(p.updateState(PositionState.HAS_RACK)).isFalse();
        assertThat(p.getState()).isEqualTo(PositionState.FREE);
        // 配置内允许的状态不受影响
        assertThat(p.updateState(PositionState.HAS_RACK_GOODS)).isTrue();
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK_GOODS);
    }

    @Test
    @DisplayName("LIFO 豁免对配置型 STORAGE 仍然生效")
    void lifoExemptionAppliesToConfig() {
        Position p = pos("B-L01-S01-D01-F01", "STORAGE", PositionState.FREE);
        p.applyZoneConfig(config("STORAGE", "STORAGE", PositionState.FREE,
                PositionState.HAS_RACK_GOODS, PositionState.LOCKED));

        assertThat(p.isStateAllowed(PositionState.HAS_RACK, false)).isFalse();
        assertThat(p.isStateAllowed(PositionState.HAS_RACK, true)).isTrue();
        assertThat(p.updateState(PositionState.HAS_RACK, true)).isTrue();
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK);
    }

    @Test
    @DisplayName("LIFO 豁免只对 STORAGE 大类生效：BUFFER 配置不放行 HAS_RACK")
    void lifoExemptionOnlyForStorageCategory() {
        Position p = pos("IN-01", "INBOUND_BUFFER", PositionState.FREE);
        p.applyZoneConfig(config("INBOUND_BUFFER", "BUFFER", PositionState.FREE));

        assertThat(p.isStateAllowed(PositionState.HAS_RACK, true)).isFalse();
        assertThat(p.updateState(PositionState.HAS_RACK, true)).isFalse();
        assertThat(p.getState()).isEqualTo(PositionState.FREE);
    }

    @Test
    @DisplayName("无配置时回退枚举口径：写入被拒绝且状态不变")
    void fallsBackToEnumWhenNoConfig() {
        Position p = pos("B-L01-S01-D01-F01", "STORAGE", PositionState.FREE);

        assertThat(p.isZoneCheckable()).isTrue();          // 有枚举，可判定
        assertThat(p.isStateAllowed(PositionState.HAS_RACK)).isFalse();
        assertThat(p.updateState(PositionState.HAS_RACK)).isFalse();
        assertThat(p.getState()).isEqualTo(PositionState.FREE);
    }

    @Test
    @DisplayName("自定义库区（既无配置又无枚举）：写入放行，编排校验保守拒绝")
    void customZoneKeepsWriteOpenAndValidationClosed() {
        Position p = pos("T-01", "test2", PositionState.FREE);

        assertThat(p.isZoneCheckable()).isFalse();
        // 编排期口径：无法判定 → 拒绝
        assertThat(p.isStateAllowed(PositionState.HAS_RACK)).isFalse();
        // 写入闸门口径：无法判定 → 放行（保持既有自定义库区行为）
        assertThat(p.updateState(PositionState.HAS_RACK)).isTrue();
        assertThat(p.getState()).isEqualTo(PositionState.HAS_RACK);
    }
}
