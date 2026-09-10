package com.warehouse.wcs.websocket;

import com.warehouse.wcs.event.PoolStatusChangedEvent;
import com.wcs.websocket.manage.SubscriptionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 蓄单池状态 WebSocket 桥接。
 * 监听 PoolStatusChangedEvent（由 OrderPoolService 在订单入池/取消时发布），
 * 将状态变更实时推送到 ops:pool 主题。
 */
@Component
public class PoolWsBridge {

    private static final Logger log = LoggerFactory.getLogger(PoolWsBridge.class);

    private final SubscriptionManager subscriptionManager;

    public PoolWsBridge(SubscriptionManager subscriptionManager) {
        this.subscriptionManager = subscriptionManager;
    }

    @EventListener
    public void onPoolStatusChanged(PoolStatusChangedEvent event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", event.getAction().name());
        payload.put("taskNo", event.getTaskNo());
        payload.put("aisleCode", event.getAisleCode());
        payload.put("currentPoolSize", event.getCurrentPoolSize());
        payload.put("timestamp", event.getTimestamp());

        subscriptionManager.publish("ops:pool", "UPDATE", payload);

        log.debug("[WsBridge] 蓄单池状态推送: action={}, poolSize={}",
                event.getAction(), event.getCurrentPoolSize());
    }
}