package com.warehouse.wcs.sdk.dto.request;

/**
 * 出库任务请求
 *
 * <p>toCode 可选：不传则由 WCS 自动分配目标出库缓存位。</p>
 */
public class OutboundTaskRequest {
    /** 任务单号（由 WMS 生成，唯一） */
    private String taskNo;

    /** 源仓位编码（存储区，状态应为 HAS_RACK_GOODS） */
    private String fromCode;

    /** 目标出库缓存位编码（可选，不传则 WCS 自动分配） */
    private String toCode;

    public OutboundTaskRequest() {}

    public OutboundTaskRequest(String taskNo, String fromCode) {
        this.taskNo = taskNo;
        this.fromCode = fromCode;
    }

    public OutboundTaskRequest(String taskNo, String fromCode, String toCode) {
        this.taskNo = taskNo;
        this.fromCode = fromCode;
        this.toCode = toCode;
    }

    public String getTaskNo() { return taskNo; }
    public void setTaskNo(String taskNo) { this.taskNo = taskNo; }

    public String getFromCode() { return fromCode; }
    public void setFromCode(String fromCode) { this.fromCode = fromCode; }

    public String getToCode() { return toCode; }
    public void setToCode(String toCode) { this.toCode = toCode; }
}