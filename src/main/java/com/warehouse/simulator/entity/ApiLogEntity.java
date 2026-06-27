package com.warehouse.simulator.entity;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDateTime;

/**
 * 接口调用日志实体 — 映射 t_api_log 表（记录 WMS 和 RCS 接口调用）
 */
@TableName("t_api_log")
public class ApiLogEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 接口路径，如 /api/wms/tasks/inbound 或 /rcsTaskResultBack */
    private String apiPath;

    /** 接口描述，如 "接收入库任务" */
    private String apiDesc;

    /** 请求体 JSON */
    private String requestBody;

    /** 响应体 JSON */
    private String responseBody;

    /** 是否成功：0=失败 1=成功 */
    private Integer success;

    /** 错误信息（失败时填充） */
    private String errorMessage;

    /** 耗时（毫秒） */
    private Integer durationMs;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    // ========== Getter / Setter ==========

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getApiPath() { return apiPath; }
    public void setApiPath(String apiPath) { this.apiPath = apiPath; }

    public String getApiDesc() { return apiDesc; }
    public void setApiDesc(String apiDesc) { this.apiDesc = apiDesc; }

    public String getRequestBody() { return requestBody; }
    public void setRequestBody(String requestBody) { this.requestBody = requestBody; }

    public String getResponseBody() { return responseBody; }
    public void setResponseBody(String responseBody) { this.responseBody = responseBody; }

    public Integer getSuccess() { return success; }
    public void setSuccess(Integer success) { this.success = success; }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }

    public Integer getDurationMs() { return durationMs; }
    public void setDurationMs(Integer durationMs) { this.durationMs = durationMs; }

    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
}
