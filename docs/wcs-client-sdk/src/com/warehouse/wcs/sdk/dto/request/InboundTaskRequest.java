package com.warehouse.wcs.sdk.dto.request;

/**
 * 入库任务请求
 */
public class InboundTaskRequest {
    /** 任务单号（由 WMS 生成，唯一） */
    private String taskNo;

    /** 源仓位编码（入库缓存区或出库缓存区，状态应为 HAS_RACK_GOODS） */
    private String fromCode;

    /** 目标仓位编码（存储区，状态应为 FREE） */
    private String toCode;

    /** 最大堆高（mm），可选 */
    private Integer maxHeight;

    public InboundTaskRequest() {}

    public InboundTaskRequest(String taskNo, String fromCode, String toCode) {
        this.taskNo = taskNo;
        this.fromCode = fromCode;
        this.toCode = toCode;
    }

    public InboundTaskRequest(String taskNo, String fromCode, String toCode, Integer maxHeight) {
        this.taskNo = taskNo;
        this.fromCode = fromCode;
        this.toCode = toCode;
        this.maxHeight = maxHeight;
    }

    public String getTaskNo() { return taskNo; }
    public void setTaskNo(String taskNo) { this.taskNo = taskNo; }

    public String getFromCode() { return fromCode; }
    public void setFromCode(String fromCode) { this.fromCode = fromCode; }

    public String getToCode() { return toCode; }
    public void setToCode(String toCode) { this.toCode = toCode; }

    public Integer getMaxHeight() { return maxHeight; }
    public void setMaxHeight(Integer maxHeight) { this.maxHeight = maxHeight; }
}