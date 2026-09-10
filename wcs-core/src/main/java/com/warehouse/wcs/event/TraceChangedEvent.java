package com.warehouse.wcs.event;

/**
 * 编排追踪变更事件
 * <p>
 * 当 OrchestrationTraceStore 写入新追踪记录时发布，
 * 由 TraceWsBridge 桥接到 WebSocket {@code ops:trace} 主题。
 * 前端收到事件后重新 HTTP 拉取全量追踪数据。
 */
public class TraceChangedEvent {

    private final String traceId;
    private final String taskNo;
    private final boolean success;

    public TraceChangedEvent(String traceId, String taskNo, boolean success) {
        this.traceId = traceId;
        this.taskNo = taskNo;
        this.success = success;
    }

    public String getTraceId() { return traceId; }
    public String getTaskNo() { return taskNo; }
    public boolean isSuccess() { return success; }
}