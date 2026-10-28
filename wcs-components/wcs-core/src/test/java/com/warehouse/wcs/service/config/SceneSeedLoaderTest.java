package com.warehouse.wcs.service.config;

import com.warehouse.wcs.model.SceneConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link SceneSeedLoader} 单测。验证 classpath 资源 scene-config-seed.json
 * 正确映射为 {@link SceneConfig} 列表。
 *
 * <p>产品框架化后 seed 已清空（场景由用户在初始化向导中创建），
 * 此处断言内置场景列表为空、默认任务流/入库标签仍可用。
 */
class SceneSeedLoaderTest {

    @Test
    void load_returnsEmptyBuiltinScenes() throws Exception {
        List<SceneConfig> scenes = SceneSeedLoader.load();
        assertThat(scenes).isEmpty();
    }

    @Test
    void getDefaultTaskFlowRules_returnsSeedValue() {
        assertThat(SceneSeedLoader.getDefaultTaskFlowRules()).contains("INBOUND");
    }

    @Test
    void getDefaultInboundTaskLabels_returnsSeedValue() {
        assertThat(SceneSeedLoader.getDefaultInboundTaskLabels()).contains("INBOUND_BUFFER");
    }
}
