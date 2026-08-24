package com.warehouse.wcs.sdk.dto.response;

/**
 * 任务操作响应
 *
 * <p>下发任务/取消任务接口的响应。</p>
 */
public class TaskResponse extends WcsResponse {

    /** 任务单号 */
    private String taskNo;

    /** 任务类型（如"入库"、"出库"、"出库(含补空架)"等） */
    private String taskType;

    /** AGV 步骤总数 */
    private Integer totalSteps;

    /** 目标位置编码（系统分配或 WMS 指定的值，出库任务自动分配时返回） */
    private String toCode;

    /** 取消原因（取消失败时返回） */
    private String reason;

    public String getTaskNo() { return taskNo; }
    public void setTaskNo(String taskNo) { this.taskNo = taskNo; }

    public String getTaskType() { return taskType; }
    public void setTaskType(String taskType) { this.taskType = taskType; }

    public Integer getTotalSteps() { return totalSteps; }
    public void setTotalSteps(Integer totalSteps) { this.totalSteps = totalSteps; }

    public String getToCode() { return toCode; }
    public void setToCode(String toCode) { this.toCode = toCode; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}