package com.warehouse.wcs.websocket;

import com.warehouse.wcs.plc.core.PlcDataEvent;
import com.wcs.websocket.manage.SubscriptionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * PLC 数据 WebSocket 桥接。
 * 监听 PlcDataEvent（由 PlcPollEngine 在变量值变化时发布），
 * 将更新推送到 plc:data 主题的全量订阅者和 plc:var:{deviceCode}:{varName} 主题的精订阅者。
 */
@Component
public class PlcDataWsBridge {

    private static final Logger log = LoggerFactory.getLogger(PlcDataWsBridge.class);

    private final SubscriptionManager subscriptionManager;

    public PlcDataWsBridge(SubscriptionManager subscriptionManager) {
        this.subscriptionManager = subscriptionManager;
    }

    @EventListener
    public void onPlcData(PlcDataEvent event) {
        // 构建精简推送数据
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("deviceCode", event.getDeviceCode());
        payload.put("varName", event.getVarName());
        payload.put("address", event.getAddress());
        payload.put("dataType", event.getDataType());
        payload.put("value", event.getValue());
        payload.put("previousValue", event.getPreviousValue());
        payload.put("timestamp", event.getTimestamp());

        // 1. 推送给全量订阅者
        subscriptionManager.publish("plc:data", "UPDATE", payload);

        // 2. 按设备+变量维度精推（前端精订阅时可用）
        subscriptionManager.publish("plc:var:" + event.getDeviceCode() + ":" + event.getVarName(), "UPDATE", payload);

        log.trace("[WsBridge] PLC 数据推送: device={}, var={}, value={}",
                event.getDeviceCode(), event.getVarName(), event.getValue());
    }
}