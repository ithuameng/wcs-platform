package com.warehouse.wcs.websocket;

import com.warehouse.wcs.event.SimulationStatusChangedEvent;
import com.wcs.websocket.manage.SubscriptionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 仿真状态 WebSocket 桥接。
 * 监听 SimulationStatusChangedEvent，将仿真倍速/故障/聚合状态推送到 sim:status 主题。
 */
@Component
public class SimulationWsBridge {

    private static final Logger log = LoggerFactory.getLogger(SimulationWsBridge.class);

    private final SubscriptionManager subscriptionManager;

    public SimulationWsBridge(SubscriptionManager subscriptionManager) {
        this.subscriptionManager = subscriptionManager;
    }

    @EventListener
    public void onSimulationStatusChanged(SimulationStatusChangedEvent event) {
        subscriptionManager.publish("sim:status", "UPDATE", event.getStatusSnapshot());

        log.debug("[WsBridge] 仿真状态推送");
    }
}