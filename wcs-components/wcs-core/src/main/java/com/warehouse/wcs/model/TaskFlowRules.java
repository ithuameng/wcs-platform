package com.warehouse.wcs.model;

import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.service.config.SceneSeedLoader;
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
        /** 允许的源位区域列表（ZoneType 名称） */
        List<String> sourceZones;
        /** 允许的目标位区域列表（ZoneType 名称），支持逗号分隔配置多个 */
        List<String> targetZones;
        /** 源位期望状态（PositionState 名称，空字符串表示不校验） */
        String sourceExpect;
        /** 目标位期望状态（PositionState 名称，空字符串表示不校验） */
        String targetExpect;
        /** 源位区域 → 任务类型标签 映射 */
        Map<String, String> taskLabels;

        /** 向后兼容：取第一个目标区域（单区域场景） */
        public String getTargetZone() {
            return (targetZones != null && !targetZones.isEmpty()) ? targetZones.get(0) : null;
        }
    }

    /**
     * 从 JSON 字符串解析任务流向规则
     */
    public static TaskFlowRules parse(String json) {
        if (json != null && !json.isEmpty() && !"{}".equals(json)) {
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
            }
        }
        return buildDefaults();
    }

    /**
     * 默认规则的唯一真相源：scene-config-seed.json 的 defaultTaskFlowRules。
     * 不再硬编码（旧版 buildDefaults 的重复副本已移除），避免与 seed 漂移。
     */
    public static TaskFlowRules buildDefaults() {
        return parseNoFallback(SceneSeedLoader.getDefaultTaskFlowRules());
    }

    /**
     * 解析 JSON 但不回退到 buildDefaults，仅用于从 seed 取默认规则，
     * 防止与 parse() 相互递归导致栈溢出。
     * 仅当 seed 资源缺失/损坏时返回全空的规则对象。
     */
    private static TaskFlowRules parseNoFallback(String json) {
        if (json == null || json.isEmpty() || "{}".equals(json)) {
            return TaskFlowRules.builder().build();
        }
        try {
            Map<String, Object> raw = JSONUtil.toBean(json, Map.class);
            return TaskFlowRules.builder()
                    .inbound(parseRule(raw.get("INBOUND")))
                    .outbound(parseRule(raw.get("OUTBOUND")))
                    .replenish(parseRule(raw.get("REPLENISH")))
                    .move(parseRule(raw.get("MOVE")))
                    .build();
        } catch (Exception e) {
            log.error("解析默认 taskFlowRules 失败，请检查 scene-config-seed.json: {}", e.getMessage());
            return TaskFlowRules.builder().build();
        }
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
            // 目标区域：兼容 targetZones(数组) 和 targetZone(单字符串) 两种格式
            List<String> targetZones = null;
            if (map.containsKey("targetZones")) {
                targetZones = (List<String>) map.get("targetZones");
            } else if (map.containsKey("targetZone")) {
                targetZones = Arrays.asList((String) map.get("targetZone"));
            }
            String sourceExpect = (String) map.get("sourceExpect");
            String targetExpect = (String) map.get("targetExpect");

            Map<String, String> labels = new LinkedHashMap<>();
            Object labelsObj = map.get("taskLabels");
            if (labelsObj instanceof Map) {
                ((Map<String, Object>) labelsObj).forEach((k, v) -> labels.put(k, String.valueOf(v)));
            }

            return FlowRule.builder()
                    .sourceZones(sourceZones)
                    .targetZones(targetZones)
                    .sourceExpect(sourceExpect)
                    .targetExpect(targetExpect)
                    .taskLabels(labels)
                    .build();
        } catch (Exception e) {
            log.warn("解析流向规则失败: {}", e.getMessage());
            return null;
        }
    }
}
