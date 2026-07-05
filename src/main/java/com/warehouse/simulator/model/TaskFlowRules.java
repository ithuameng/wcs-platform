package com.warehouse.simulator.model;

import cn.hutool.json.JSONUtil;
import lombok.Builder;
import lombok.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * 任务流向规则 — 从 SceneConfig.taskFlowRules JSON 解析
 *
 * 替代 TaskOrchestrator 中的硬编码 ZoneType 判断，所有区域映射可配置。
 */
@Value
@Builder
public class TaskFlowRules {

    private static final Logger log = LoggerFactory.getLogger(TaskFlowRules.class);

    /** 入库规则 */
    FlowRule inbound;
    /** 出库规则 */
    FlowRule outbound;
    /** 补空架规则 */
    FlowRule replenish;
    /** 移库规则 */
    FlowRule move;

    /**
     * 单个流向规则
     */
    @Value
    @Builder
    public static class FlowRule {
        /** 允许的源位区域列表 */
        List<String> sourceZones;
        /** 目标位区域 */
        String targetZone;
        /** 源位期望状态 */
        String sourceExpect;
        /** 目标位期望状态 */
        String targetExpect;
        /** 源位区域 → 任务类型标签 映射 */
        Map<String, String> taskLabels;
    }

    /**
     * 从 JSON 字符串解析任务流向规则
     */
    public static TaskFlowRules parse(String json) {
        if (json == null || json.isEmpty() || "{}".equals(json)) {
            return buildDefaults();
        }
        try {
            // 解析四个顶级键
            Map<String, Object> raw = JSONUtil.toBean(json, Map.class);
            return TaskFlowRules.builder()
                    .inbound(parseRule(raw.get("INBOUND")))
                    .outbound(parseRule(raw.get("OUTBOUND")))
                    .replenish(parseRule(raw.get("REPLENISH")))
                    .move(parseRule(raw.get("MOVE")))
                    .build();
        } catch (Exception e) {
            log.warn("解析 taskFlowRules 失败，使用默认值: {}", e.getMessage());
            return buildDefaults();
        }
    }

    /**
     * 构建默认规则（兼容旧版硬编码行为）
     */
    public static TaskFlowRules buildDefaults() {
        return TaskFlowRules.builder()
                .inbound(FlowRule.builder()
                        .sourceZones(Arrays.asList("INBOUND_BUFFER", "OUTBOUND_BUFFER", "OUTBOUND_RACK_BUFFER"))
                        .targetZone("STORAGE")
                        .sourceExpect("HAS_RACK_GOODS")
                        .targetExpect("FREE")
                        .taskLabels(new LinkedHashMap<String, String>() {{
                            put("INBOUND_BUFFER", "入库");
                            put("OUTBOUND_BUFFER", "余料回库");
                            put("OUTBOUND_RACK_BUFFER", "余料回库");
                        }})
                        .build())
                .outbound(FlowRule.builder()
                        .sourceZones(Arrays.asList("STORAGE"))
                        .targetZone("OUTBOUND_BUFFER")
                        .sourceExpect("HAS_RACK_GOODS")
                        .targetExpect("FREE")
                        .taskLabels(buildMap("STORAGE", "出库"))
                        .build())
                .replenish(FlowRule.builder()
                        .sourceZones(Arrays.asList("DOCK", "OUTBOUND_BUFFER"))
                        .targetZone("INBOUND_BUFFER")
                        .sourceExpect("HAS_RACK")
                        .targetExpect("FREE")
                        .taskLabels(buildMap("DOCK", "跨区补空架", "OUTBOUND_BUFFER", "跨区补空架"))
                        .build())
                .move(FlowRule.builder()
                        .sourceZones(Arrays.asList("STORAGE"))
                        .targetZone("STORAGE")
                        .sourceExpect("HAS_RACK_GOODS")
                        .targetExpect("FREE")
                        .taskLabels(buildMap("STORAGE", "移库"))
                        .build())
                .build();
    }

    /**
     * 根据任务类型获取流向规则
     */
    public FlowRule getRule(String taskType) {
        switch (taskType.toUpperCase()) {
            case "INBOUND": return inbound;
            case "OUTBOUND": return outbound;
            case "REPLENISH": return replenish;
            case "MOVE": return move;
            default: return null;
        }
    }

    /**
     * 根据源位 ZoneCode 获取入库任务标签
     */
    public String getInboundTaskLabel(String sourceZoneCode) {
        if (inbound != null && inbound.taskLabels != null) {
            String label = inbound.taskLabels.get(sourceZoneCode);
            if (label != null) return label;
        }
        return "入库"; // 兜底
    }

    /**
     * 解析单个流向规则
     */
    @SuppressWarnings("unchecked")
    private static FlowRule parseRule(Object obj) {
        if (obj == null) return null;
        try {
            Map<String, Object> map = (Map<String, Object>) obj;
            List<String> sourceZones = map.containsKey("sourceZones")
                    ? (List<String>) map.get("sourceZones")
                    : (map.containsKey("sourceZone") ? Arrays.asList((String) map.get("sourceZone")) : null);
            String targetZone = (String) map.get("targetZone");
            String sourceExpect = (String) map.get("sourceExpect");
            String targetExpect = (String) map.get("targetExpect");

            Map<String, String> labels = new LinkedHashMap<>();
            Object labelsObj = map.get("taskLabels");
            if (labelsObj instanceof Map) {
                ((Map<String, Object>) labelsObj).forEach((k, v) -> labels.put(k, String.valueOf(v)));
            }

            return FlowRule.builder()
                    .sourceZones(sourceZones)
                    .targetZone(targetZone)
                    .sourceExpect(sourceExpect)
                    .targetExpect(targetExpect)
                    .taskLabels(labels)
                    .build();
        } catch (Exception e) {
            log.warn("解析流向规则失败: {}", e.getMessage());
            return null;
        }
    }

    private static <K, V> Map<K, V> buildMap(K k1, V v1) {
        Map<K, V> map = new LinkedHashMap<>();
        map.put(k1, v1);
        return map;
    }

    private static <K, V> Map<K, V> buildMap(K k1, V v1, K k2, V v2) {
        Map<K, V> map = new LinkedHashMap<>();
        map.put(k1, v1);
        map.put(k2, v2);
        return map;
    }
}
