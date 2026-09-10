package com.warehouse.wcs.websocket;

import com.warehouse.wcs.event.PositionStateChangedEvent;
import com.wcs.websocket.manage.SubscriptionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 库位状态 WebSocket 桥接
 * <p>
 * 监听 {@link PositionStateChangedEvent}，推送到 {@code ops:location} 主题，
 * 前端 PositionGrid / DigitalTwin3D 订阅此主题后调用 HTTP 重新加载库位数据。
 */
@Component
public class LocationWsBridge {

    private static final Logger log = LoggerFactory.getLogger(LocationWsBridge.class);

    public static final String TOPIC = "ops:location";

    @Autowired(required = false)
    private SubscriptionManager subscriptionManager;

    @EventListener
    public void onPositionStateChanged(PositionStateChangedEvent event) {
        if (subscriptionManager == null) return;
        try {
            subscriptionManager.publish(TOPIC, "UPDATE", event);
        } catch (Exception e) {
            log.warn("[LocationWsBridge] 推送失败: action={}, code={}", event.getAction(), event.getPositionCode(), e.getMessage());
        }
    }
}