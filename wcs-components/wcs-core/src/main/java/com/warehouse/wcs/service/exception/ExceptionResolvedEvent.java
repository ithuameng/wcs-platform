package com.warehouse.wcs.service.exception;

import com.warehouse.wcs.entity.TaskExceptionEntity;

/**
 * 异常单处置/关闭事件 —— ExceptionService 的 markResolved / markClosed 落库成功后发布。
 *
 * <p>订阅方式：{@code @EventListener} 监听本类。
 * 系统内置订阅者：NotificationSseBridge（转 SSE 实时推送顶栏铃铛）。
 */
public class ExceptionResolvedEvent {

    private final TaskExceptionEntity exception;
    private final long timestamp;

    public ExceptionResolvedEvent(TaskExceptionEntity exception) {
        this.exception = exception;
        this.timestamp = System.currentTimeMillis();
    }

    public TaskExceptionEntity getException() {
        return exception;
    }

    public long getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return "ExceptionResolvedEvent{exceptionNo='" + exception.getExceptionNo()
                + "', status=" + exception.getStatus() + ", action=" + exception.getResolveAction() + "'}";
    }
}
