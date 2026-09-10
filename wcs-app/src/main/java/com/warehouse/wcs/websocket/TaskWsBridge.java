package com.warehouse.wcs.websocket;

import com.warehouse.wcs.event.TaskStatusChangedEvent;
import com.wcs.websocket.manage.SubscriptionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 任务状态 WebSocket 桥接。
 * 监听 TaskStatusChangedEvent（由 TaskPlanStore.notifyStatus() 发布），
 * 将任务状态变更实时推送到 ops:tasks 主题。
 */
@Component
public class TaskWsBridge {

    private static final Logger log = LoggerFactory.getLogger(TaskWsBridge.class);

    private final SubscriptionManager subscriptionManager;

    public TaskWsBridge(SubscriptionManager subscriptionManager) {
        this.subscriptionManager = subscriptionManager;
    }

    @EventListener
    public void onTaskStatusChanged(TaskStatusChangedEvent event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("taskNo", event.getTaskNo());
        payload.put("taskType", event.getTaskType());
        payload.put("status", event.getStatus());
        payload.put("timestamp", event.getTimestamp());
        payload.put("event", "status_changed");

        subscriptionManager.publish("ops:tasks", "UPDATE", payload);

        log.debug("[WsBridge] 任务状态推送: taskNo={}, status={}", event.getTaskNo(), event.getStatus());
    }
}