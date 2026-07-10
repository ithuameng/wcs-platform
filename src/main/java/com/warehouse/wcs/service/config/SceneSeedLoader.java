package com.warehouse.wcs.service.config;

import cn.hutool.core.io.IoUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.model.DockStrategy;
import com.warehouse.wcs.model.SceneConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 场景 seed 加载器 — 从 classpath 的 scene-config-seed.json 读取内置场景定义。
 *
 * 该文件替代原先写死在 SceneConfig.java 中的 6 个 createXxx() 常量，
 * 使"初始场景数据"成为可外部编辑的配置：换一个类似项目只需修改该 JSON，无需改 Java。
 */
public final class SceneSeedLoader {

    private static final Logger log = LoggerFactory.getLogger(SceneSeedLoader.class);

    private static final String SEED_RESOURCE = "scene-config-seed.json";

    private SceneSeedLoader() {
    }

    public static List<SceneConfig> load() throws IOException {
        try (InputStream in = SceneSeedLoader.class.getClassLoader().getResourceAsStream(SEED_RESOURCE)) {
            if (in == null) {
                throw new IOException("未找到 classpath 资源: " + SEED_RESOURCE);
            }
            String json = IoUtil.read(in, StandardCharsets.UTF_8);
            JSONObject root = JSONUtil.parseObj(json);
            String defaultTaskFlowRules = root.getStr("defaultTaskFlowRules", "{}");
            String defaultInboundTaskLabels = root.getStr("defaultInboundTaskLabels", "{}");
            JSONArray scenes = root.getJSONArray("scenes");
            if (scenes == null) {
                return Collections.emptyList();
            }
            List<SceneConfig> result = new ArrayList<>();
            for (Object o : scenes) {
                JSONObject s = (JSONObject) o;
                SceneConfig scene = SceneConfig.builder()
                        .sceneCode(s.getStr("sceneCode"))
                        .sceneName(s.getStr("sceneName"))
                        .description(s.getStr("description", ""))
                        .latentEnabled(s.getBool("latentEnabled", false))
                        .carryEnabled(s.getBool("carryEnabled", false))
                        .inboundEnabled(s.getBool("inboundEnabled", false))
                        .outboundEnabled(s.getBool("outboundEnabled", false))
                        .moveEnabled(s.getBool("moveEnabled", false))
                        .replenishEnabled(s.getBool("replenishEnabled", false))
                        .inboundStrategyChain(toList(s, "inboundStrategyChain"))
                        .outboundStrategyChain(toList(s, "outboundStrategyChain"))
                        .replenishStrategyChain(toList(s, "replenishStrategyChain"))
                        .moveStrategyChain(toList(s, "moveStrategyChain"))
                        .directAisles(s.getStr("directAisles", ""))
                        .globalDirect(s.getBool("globalDirect", false))
                        .dockStrategy(DockStrategy.fromOrDefault(s.getStr("dockStrategy")))
                        .replenishAutoStart(s.getBool("replenishAutoStart", false))
                        .replenishThreshold(s.getInt("replenishThreshold", 3))
                        .replenishIntervalSec(s.getInt("replenishIntervalSec", 30))
                        .orderPoolEnabled(s.getBool("orderPoolEnabled", false))
                        .accumulationSeconds(s.getInt("accumulationSeconds", 300))
                        .maxActiveChannels(s.getInt("maxActiveChannels", 1))
                        .aislePriorityEnabled(s.getBool("aislePriorityEnabled", false))
                        .aislePriorityMaxWaitMs(s.getLong("aislePriorityMaxWaitMs", 600000L))
                        .hotAisleEnabled(s.getBool("hotAisleEnabled", false))
                        .highPriorityAisles(s.getStr("highPriorityAisles", ""))
                        .hotAisleBoostFactor(s.getInt("hotAisleBoostFactor", 2))
                        .taskFlowRules(s.getStr("taskFlowRules", defaultTaskFlowRules))
                        .inboundTaskLabels(s.getStr("inboundTaskLabels", defaultInboundTaskLabels))
                        .build();
                result.add(scene);
            }
            return result;
        }
    }

    /**
     * 读取 seed 中的 defaultTaskFlowRules（默认流向规则的唯一真相源）。
     * 供 TaskFlowRules.buildDefaults() 复用，避免规则在 Java 中硬编码双份、与 seed 漂移。
     *
     * @return 默认流向规则 JSON 字符串；资源缺失/损坏时返回 "{}"
     */
    public static String getDefaultTaskFlowRules() {
        try (InputStream in = SceneSeedLoader.class.getClassLoader().getResourceAsStream(SEED_RESOURCE)) {
            if (in == null) {
                log.warn("未找到 classpath 资源: {}，使用空默认规则", SEED_RESOURCE);
                return "{}";
            }
            String json = IoUtil.read(in, StandardCharsets.UTF_8);
            JSONObject root = JSONUtil.parseObj(json);
            return root.getStr("defaultTaskFlowRules", "{}");
        } catch (IOException e) {
            log.warn("读取默认流向规则失败: {}", e.getMessage());
            return "{}";
        }
    }

    private static List<String> toList(JSONObject s, String key) {
        JSONArray arr = s.getJSONArray(key);
        if (arr == null) {
            return new ArrayList<>();
        }
        return JSONUtil.toList(arr, String.class);
    }
}
