package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcRuleEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 事件动作执行器（action_type=EVENT，默认）
 *
 * 发布 {@link PlcRuleFiredEvent}，由业务侧 @EventListener 订阅处理。
 * 这是最灵活的动作出口——例如订阅者内部调用 rabbitTemplate.convertAndSend(...) 发往下游。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class EventActionExecutor implements PlcRuleActionExecutor {

    private static final Logger log = LoggerFactory.getLogger(EventActionExecutor.class);

    private final ApplicationEventPublisher publisher;

    public EventActionExecutor(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public String getActionType() {
        return "EVENT";
    }

    @Override
    public void execute(PlcRuleEntity rule, String payload, Map<String, Object> captured) {
        publisher.publishEvent(new PlcRuleFiredEvent(rule, payload, captured, System.currentTimeMillis()));
        log.info("PLC 规则事件已发布 rule={}", rule.getRuleCode());
    }
}
