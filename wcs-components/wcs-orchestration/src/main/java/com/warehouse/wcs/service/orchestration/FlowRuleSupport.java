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

    /** 从场景配置获取入库流向规则 */
    public TaskFlowRules.FlowRule getInboundFlowRule(SceneConfig scene) {
        TaskFlowRules rules = parseFlowRules(scene);
        return rules.getInbound();
    }

    /** 从场景配置获取出库流向规则 */
    public TaskFlowRules.FlowRule getOutboundFlowRule(SceneConfig scene) {
        TaskFlowRules rules = parseFlowRules(scene);
        return rules.getOutbound();
    }

    /** 从场景配置获取补空架流向规则 */
    public TaskFlowRules.FlowRule getReplenishFlowRule(SceneConfig scene) {
        TaskFlowRules rules = parseFlowRules(scene);
        return rules.getReplenish();
    }

    /** 从场景配置获取移库流向规则 */
    public TaskFlowRules.FlowRule getMoveFlowRule(SceneConfig scene) {
        TaskFlowRules rules = parseFlowRules(scene);
        return rules.getMove();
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

    /** 安全解析 PositionState，空字符串返回 null 表示跳过状态校验 */
    public PositionState parseState(String stateName, PositionState defaultState) {
        if (stateName == null || stateName.isEmpty()) return null;
        try {
            return PositionState.valueOf(stateName);
        } catch (IllegalArgumentException e) {
            log.warn("未知状态: {}，使用默认值 {}", stateName, defaultState.name());
            return defaultState;
        }
    }
}
