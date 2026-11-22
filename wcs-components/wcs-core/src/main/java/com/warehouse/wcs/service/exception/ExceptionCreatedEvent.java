package com.warehouse.wcs.service.exception;

import com.warehouse.wcs.entity.TaskExceptionEntity;

/**
 * 异常单新建事件 —— ExceptionService.report 落库成功后发布。
 *
 * <p>订阅方式：{@code @EventListener} 监听本类。
 * 系统内置订阅者：NotificationSseBridge（转 SSE 实时推送顶栏铃铛）。
 *
 * <p>注意：report 幂等去重（同 stepId 已有 OPEN 单）时<b>不</b>发布本事件。
 */
public class ExceptionCreatedEvent {

    private final TaskExceptionEntity exception;
    private final long timestamp;

    public ExceptionCreatedEvent(TaskExceptionEntity exception) {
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
        return "ExceptionCreatedEvent{exceptionNo='" + exception.getExceptionNo()
                + "', type=" + exception.getType() + ", taskNo='" + exception.getTaskNo() + "'}";
    }
}
