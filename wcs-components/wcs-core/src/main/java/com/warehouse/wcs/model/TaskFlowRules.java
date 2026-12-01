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
     * 额外方向的流向规则（自定义方向编码 → 规则）。
     *
     * <p>由 parse() 从 taskFlowRules JSON 顶级键中未识别的键收集，
     * 使新增方向的流向规则只需在 JSON 中加一个键（键名 = {@link com.warehouse.wcs.constant.DirectionRegistry}
     * 注册的方向编码），无需改动本类字段或数据库结构。</p>
     */
    @Builder.Default
    Map<String, FlowRule> extraRules = new LinkedHashMap<>();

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
        /**
         * 源位作业后状态（PositionState 名称，空字符串表示不改变）。
         * 供图策略用 {@code $sourceAfter} 引用（如入库源位保留空架 = HAS_RACK、出库源位清空 = FREE）。
         */
        String sourceAfter;
        /**
         * 目标位作业后状态（PositionState 名称，空字符串表示不改变）。
         * 供图策略用 {@code $targetAfter} 引用（如入库存储位 = HAS_RACK_GOODS、补空架目标 = HAS_RACK）。
         */
        String targetAfter;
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
                return parseTopLevel(JSONUtil.toBean(json, Map.class));
            } catch (Exception e) {
                log.warn("解析 taskFlowRules 失败，使用默认值: {}", e.getMessage());
            }
        }
        return buildDefaults();
    }

    /**
     * 解析 taskFlowRules JSON 顶级键：内置四键映射到对应字段（行为与旧版一致），
     * 其余键（自定义方向编码）收入 extraRules，供 getRule 统一查表。
     */
    private static TaskFlowRules parseTopLevel(Map<String, Object> raw) {
        TaskFlowRulesBuilder builder = TaskFlowRules.builder();
        Map<String, FlowRule> extras = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : raw.entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey().trim().toUpperCase(Locale.ROOT);
            FlowRule rule = parseRule(entry.getValue());
            switch (key) {
                case "INBOUND":
                    builder.inbound(rule);
                    break;
                case "OUTBOUND":
                    builder.outbound(rule);
                    break;
                case "REPLENISH":
                    builder.replenish(rule);
                    break;
                case "MOVE":
                    builder.move(rule);
                    break;
                default:
                    if (rule != null && !key.isEmpty()) {
                        extras.put(key, rule);
                    }
            }
        }
        return builder.extraRules(extras).build();
    }

    /** 默认规则缓存（进程内不变，避免每次解析都读 classpath 资源） */
    private static volatile TaskFlowRules DEFAULTS;

    /**
     * 默认规则的唯一真相源：scene-config-seed.json 的 defaultTaskFlowRules。
     * 不再硬编码（旧版 buildDefaults 的重复副本已移除），避免与 seed 漂移。
     */
    public static TaskFlowRules buildDefaults() {
        return defaults();
    }

    /**
     * 带缓存的默认规则访问（与 {@link #buildDefaults()} 等价）。
     * 供存量场景缺失新字段时的回退使用。
     */
    public static TaskFlowRules defaults() {
        TaskFlowRules d = DEFAULTS;
        if (d == null) {
            synchronized (TaskFlowRules.class) {
                d = DEFAULTS;
                if (d == null) {
                    d = parseNoFallback(SceneSeedLoader.getDefaultTaskFlowRules());
                    DEFAULTS = d;
                }
            }
        }
        return d;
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
            return parseTopLevel(JSONUtil.toBean(json, Map.class));
        } catch (Exception e) {
            log.error("解析默认 taskFlowRules 失败，请检查 scene-config-seed.json: {}", e.getMessage());
            return TaskFlowRules.builder().build();
        }
    }

    /**
     * 根据方向编码获取流向规则（统一查表，不再 switch 硬编码）。
     *
     * <p>内置四方向查对应字段；自定义方向查 extraRules（JSON 顶级键 = 方向编码）。
     * 编码忽略大小写与首尾空白。</p>
     */
    public FlowRule getRule(String taskType) {
        if (taskType == null) {
            return null;
        }
        String code = taskType.trim().toUpperCase(Locale.ROOT);
        Map<String, FlowRule> index = new HashMap<>();
        index.put("INBOUND", inbound);
        index.put("OUTBOUND", outbound);
        index.put("REPLENISH", replenish);
        index.put("MOVE", move);
        if (extraRules != null) {
            for (Map.Entry<String, FlowRule> e : extraRules.entrySet()) {
                if (e.getKey() != null) {
                    index.put(e.getKey().trim().toUpperCase(Locale.ROOT), e.getValue());
                }
            }
        }
        return index.get(code);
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
            String sourceAfter = (String) map.get("sourceAfter");
            String targetAfter = (String) map.get("targetAfter");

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
                    .sourceAfter(sourceAfter)
                    .targetAfter(targetAfter)
                    .taskLabels(labels)
                    .build();
        } catch (Exception e) {
            log.warn("解析流向规则失败: {}", e.getMessage());
            return null;
        }
    }
}
