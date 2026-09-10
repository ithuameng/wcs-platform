package com.warehouse.wcs.event;

/**
 * 任务状态变更事件（由 TaskPlanStore.notifyStatus() 发布，
 * wcs-app 中的 WsBridge 监听后推送到 WebSocket 前端）
 */
public class TaskStatusChangedEvent {

    private final String taskNo;
    private final String taskType;
    private final String status;
    private final long timestamp;

    public TaskStatusChangedEvent(String taskNo, String taskType, String status) {
        this.taskNo = taskNo;
        this.taskType = taskType;
        this.status = status;
        this.timestamp = System.currentTimeMillis();
    }

    public String getTaskNo() { return taskNo; }
    public String getTaskType() { return taskType; }
    public String getStatus() { return status; }
    public long getTimestamp() { return timestamp; }
}