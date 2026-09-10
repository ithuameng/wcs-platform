package com.warehouse.wcs.event;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 仿真状态变更事件（由 SimulationController 在倍速/故障注入等操作时发布，
 * wcs-app 中的 WsBridge 监听后推送到 WebSocket 前端）
 */
public class SimulationStatusChangedEvent {

    public enum Action {
        SPEED_CHANGED,
        FAULT_INJECTED,
        RESET
    }

    private final Action action;
    private final double speedMultiplier;
    private final boolean faultInjectEnabled;
    private final String message;
    private final long timestamp;

    public SimulationStatusChangedEvent(Action action, double speedMultiplier,
                                         boolean faultInjectEnabled, String message) {
        this.action = action;
        this.speedMultiplier = speedMultiplier;
        this.faultInjectEnabled = faultInjectEnabled;
        this.message = message;
        this.timestamp = System.currentTimeMillis();
    }

    /** 供 WsBridge 推送的完整状态快照 */
    public Object getStatusSnapshot() {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("action", action.name());
        snapshot.put("speedMultiplier", speedMultiplier);
        snapshot.put("faultInjectEnabled", faultInjectEnabled);
        snapshot.put("message", message);
        snapshot.put("timestamp", timestamp);
        return snapshot;
    }

    public Action getAction() { return action; }
    public double getSpeedMultiplier() { return speedMultiplier; }
    public boolean isFaultInjectEnabled() { return faultInjectEnabled; }
    public String getMessage() { return message; }
    public long getTimestamp() { return timestamp; }
}