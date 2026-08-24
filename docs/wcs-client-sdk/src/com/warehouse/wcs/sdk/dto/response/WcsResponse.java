package com.warehouse.wcs.sdk.dto.response;

/**
 * WCS 通用响应
 *
 * <p>所有 WCS 接口的基础响应结构。</p>
 */
public class WcsResponse {

    /** 是否成功 */
    private boolean success;

    /** 提示信息 */
    private String message;

    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}