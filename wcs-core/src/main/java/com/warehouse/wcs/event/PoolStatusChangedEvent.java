package com.warehouse.wcs.event;

/**
 * 蓄单池状态变更事件（由 OrderPoolService 在订单入池/出池/取消时发布，
 * wcs-app 中的 WsBridge 监听后推送到 WebSocket 前端）
 */
public class PoolStatusChangedEvent {

    public enum Action { ORDER_ADDED, ORDER_REMOVED, ORDER_CANCELLED }

    private final Action action;
    private final String taskNo;
    private final String aisleCode;
    private final int currentPoolSize;
    private final long timestamp;

    public PoolStatusChangedEvent(Action action, String taskNo, String aisleCode, int currentPoolSize) {
        this.action = action;
        this.taskNo = taskNo;
        this.aisleCode = aisleCode;
        this.currentPoolSize = currentPoolSize;
        this.timestamp = System.currentTimeMillis();
    }

    public Action getAction() { return action; }
    public String getTaskNo() { return taskNo; }
    public String getAisleCode() { return aisleCode; }
    public int getCurrentPoolSize() { return currentPoolSize; }
    public long getTimestamp() { return timestamp; }
}