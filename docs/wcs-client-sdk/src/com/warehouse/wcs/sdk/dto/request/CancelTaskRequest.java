package com.warehouse.wcs.sdk.dto.request;

/** 取消任务请求 */
public class CancelTaskRequest {
    private String taskNo;
    public CancelTaskRequest() {}
    public CancelTaskRequest(String taskNo) { this.taskNo = taskNo; }
    public String getTaskNo() { return taskNo; }
    public void setTaskNo(String taskNo) { this.taskNo = taskNo; }
}