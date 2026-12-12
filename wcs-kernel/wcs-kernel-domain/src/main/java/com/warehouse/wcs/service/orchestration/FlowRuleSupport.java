package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 场景流向规则读取支持（无状态 Spring Bean）。
 *
 * <p>从 {@link SceneConfig#taskFlowRules} 解析各任务类型的流向规则与任务标签，
 * 替代旧版硬编码；供策略链编排与出库目标位分配共用。</p>
 */
@Component
public class FlowRuleSupport {

    private static final Logger log = LoggerFactory.getLogger(FlowRuleSupport.class);

    /**
     * 按方向编码获取流向规则（统一入口，替代旧版 getInboundFlowRule 等四连方法）。
     *
     * @param scene         场景配置（null 时使用默认规则）
     * @param directionCode 方向编码（见 {@link com.warehouse.wcs.constant.DirectionRegistry}，忽略大小写）
     */
    public TaskFlowRules.FlowRule getFlowRule(SceneConfig scene, String directionCode) {
        return parseFlowRules(scene).getRule(directionCode);
    }

    /** 解析流向规则（带缓存避免重复解析） */
    public TaskFlowRules parseFlowRules(SceneConfig scene) {
        if (scene == null) return TaskFlowRules.buildDefaults();
        return TaskFlowRules.parse(scene.getTaskFlowRules());
    }

    /** 根据源位区域编码获取入库任务标签 */
    public String getInboundTaskLabel(SceneConfig scene, String sourceZoneCode) {
        TaskFlowRules rules = parseFlowRules(scene);
        return rules.getInboundTaskLabel(sourceZoneCode);
    }

    /** 安全获取 ZoneType，兜底到默认值 */
    public ZoneType getZoneType(String code, ZoneType defaultZone) {
        if (code == null) return defaultZone;
        ZoneType zt = ZoneType.tryFromCode(code);
        return zt != null ? zt : defaultZone;
    }

    /** 安全解析 PositionState，空字符串返回 null 表示跳过状态校验（defaultState 可为 null） */
    public PositionState parseState(String stateName, PositionState defaultState) {
        if (stateName == null || stateName.trim().isEmpty()) return null;
        try {
            return PositionState.valueOf(stateName.trim());
        } catch (IllegalArgumentException e) {
            log.warn("未知状态: {}，使用默认值 {}", stateName, defaultState == null ? "null" : defaultState.name());
            return defaultState;
        }
    }

    /**
     * 解析「作业后状态」（sourceAfter / targetAfter），供图策略的 {@code $sourceAfter} / {@code $targetAfter} 使用。
     *
     * <p>优先取场景流向规则；存量场景的任务流向 JSON 尚未配置该新字段时，
     * 回退到 seed 默认规则（{@link TaskFlowRules#defaults()}）同方向的取值，
     * 使旧库无需迁移数据即可让图策略正常工作。</p>
     *
     * @param rule          场景中当前方向的流向规则（可为 null）
     * @param directionCode 方向编码（INBOUND / OUTBOUND / REPLENISH / MOVE）
     * @return 长度 2 的数组：[源位作业后状态, 目标位作业后状态]；null 表示不改变
     */
    public PositionState[] afterStates(TaskFlowRules.FlowRule rule, String directionCode) {
        TaskFlowRules.FlowRule fallback = null;
        if (rule == null || isBlank(rule.getSourceAfter()) || isBlank(rule.getTargetAfter())) {
            TaskFlowRules defaults = TaskFlowRules.defaults();
            fallback = defaults != null ? defaults.getRule(directionCode) : null;
        }
        PositionState sourceAfter = parseState(rule != null ? rule.getSourceAfter() : null, null);
        if (sourceAfter == null && fallback != null) {
            sourceAfter = parseState(fallback.getSourceAfter(), null);
        }
        PositionState targetAfter = parseState(rule != null ? rule.getTargetAfter() : null, null);
        if (targetAfter == null && fallback != null) {
            targetAfter = parseState(fallback.getTargetAfter(), null);
        }
        return new PositionState[]{sourceAfter, targetAfter};
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
