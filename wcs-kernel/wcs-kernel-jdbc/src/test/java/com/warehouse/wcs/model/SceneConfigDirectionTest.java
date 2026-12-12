package com.warehouse.wcs.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 场景方向配置测试：新 Map 优先、旧四列兜底。
 */
class SceneConfigDirectionTest {

    @Test
    @DisplayName("方向启用与策略链优先读取新 Map")
    void readsDirectionMap() {
        Map<String, java.util.List<String>> chains = new LinkedHashMap<>();
        chains.put("RETURN", Arrays.asList("NormalMoveStrategy"));
        SceneConfig scene = SceneConfig.builder()
                .enabledDirections(Arrays.asList("RETURN"))
                .strategyChains(chains)
                .build();

        assertThat(scene.isDirectionEnabled("return")).isTrue();
        assertThat(scene.isDirectionEnabled("INBOUND")).isFalse();
        assertThat(scene.getStrategyChainFor("RETURN")).containsExactly("NormalMoveStrategy");
    }

    @Test
    @DisplayName("旧库无新列时按四方向列回退")
    void fallsBackToLegacyColumns() {
        SceneConfig scene = SceneConfig.builder()
                .inboundEnabled(true)
                .outboundEnabled(false)
                .inboundStrategyChain(Collections.singletonList("DirectCarryNoRackStrategy"))
                .build();

        assertThat(scene.isDirectionEnabled("INBOUND")).isTrue();
        assertThat(scene.isDirectionEnabled("OUTBOUND")).isFalse();
        assertThat(scene.getStrategyChainFor("INBOUND")).containsExactly("DirectCarryNoRackStrategy");
        assertThat(scene.getStrategyChainFor("RETURN")).isEmpty();
    }
}
