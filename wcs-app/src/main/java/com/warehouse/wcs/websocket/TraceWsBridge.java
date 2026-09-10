package com.warehouse.wcs.websocket;

import com.warehouse.wcs.event.TraceChangedEvent;
import com.wcs.websocket.manage.SubscriptionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 编排追踪 WebSocket 桥接
 * <p>
 * 监听 {@link TraceChangedEvent}，推送到 {@code ops:trace} 主题，
 * 前端 StrategyTraceViewer 订阅此主题后调用 HTTP 重新加载追踪数据。
 */
@Component
public class TraceWsBridge {

    private static final Logger log = LoggerFactory.getLogger(TraceWsBridge.class);

    public static final String TOPIC = "ops:trace";

    @Autowired(required = false)
    private SubscriptionManager subscriptionManager;

    @EventListener
    public void onTraceChanged(TraceChangedEvent event) {
        if (subscriptionManager == null) return;
        try {
            subscriptionManager.publish(TOPIC, "UPDATE", event);
        } catch (Exception e) {
            log.warn("[TraceWsBridge] 推送失败: traceId={}", event.getTraceId(), e.getMessage());
        }
    }
}