package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcRuleEntity;
import lombok.Getter;

import java.util.Map;

/**
 * PLC 规则触发事件
 *
 * 当规则的复合条件满足并触发动作（action_type=EVENT）时由 {@link EventActionExecutor} 发布。
 * 业务侧用 @EventListener(PlcRuleFiredEvent.class) 订阅即可，例如在其中调用
 * rabbitTemplate.convertAndSend(...) 把消息发往下游系统。
 */
@Getter
public class PlcRuleFiredEvent {

    /** 触发规则 */
    private final PlcRuleEntity rule;

    /** 已解析好的 JSON 载荷（${别名} 已替换） */
    private final String payload;

    /** 本次捕获到的 PLC 值（alias → 值） */
    private final Map<String, Object> captured;

    /** 触发时间戳(ms) */
    private final long timestamp;

    public PlcRuleFiredEvent(PlcRuleEntity rule, String payload, Map<String, Object> captured, long timestamp) {
        this.rule = rule;
        this.payload = payload;
        this.captured = captured;
        this.timestamp = timestamp;
    }
}
