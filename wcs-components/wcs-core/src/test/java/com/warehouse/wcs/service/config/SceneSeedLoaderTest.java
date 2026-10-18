package com.warehouse.wcs.service.config;

import com.warehouse.wcs.model.DockStrategy;
import com.warehouse.wcs.model.SceneConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link SceneSeedLoader} 单测。验证 classpath 资源 scene-config-seed.json
 * 正确映射为 {@link SceneConfig} 列表，并且未提供的字段回退为默认值。
 */
class SceneSeedLoaderTest {

    @Test
    void load_parsesAllScenesAndAppliesDefaults() throws Exception {
        List<SceneConfig> scenes = SceneSeedLoader.load();
        assertThat(scenes).hasSize(2);

        SceneConfig a = scenes.get(0);
        assertThat(a.getSceneCode()).isEqualTo("SCENE_A");
        assertThat(a.isLatentEnabled()).isTrue();
        assertThat(a.isCarryEnabled()).isTrue();
        assertThat(a.isInboundEnabled()).isTrue();
        assertThat(a.isOutboundEnabled()).isFalse();
        assertThat(a.getInboundStrategyChain()).containsExactly("DirectCarryStrategy", "NormalInboundStrategy");
        assertThat(a.getReplenishThreshold()).isEqualTo(5);
        assertThat(a.getDockStrategy()).isEqualTo(DockStrategy.SKIP);
        // 未提供的字段使用默认值
        assertThat(a.getReplenishIntervalSec()).isEqualTo(30);
        assertThat(a.isReplenishAutoStart()).isFalse();

        SceneConfig b = scenes.get(1);
        assertThat(b.getSceneCode()).isEqualTo("SCENE_B");
        assertThat(b.isLatentEnabled()).isFalse();            // 默认 false
        assertThat(b.getReplenishThreshold()).isEqualTo(3);   // 默认 3
        assertThat(b.getDockStrategy()).isEqualTo(DockStrategy.NORMAL); // 默认 NORMAL
    }

    @Test
    void getDefaultTaskFlowRules_returnsSeedValue() {
        assertThat(SceneSeedLoader.getDefaultTaskFlowRules()).contains("INBOUND");
    }
}
