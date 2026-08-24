package com.warehouse.wcs.sdk.exception;

/**
 * WCS 客户端异常
 *
 * <p>当请求失败、响应异常或业务错误时抛出。</p>
 */
public class WcsException extends RuntimeException {

    /** HTTP 状态码（-1 表示非 HTTP 错误） */
    private final int httpStatus;

    /** WCS 返回的错误信息 */
    private final String wcsMessage;

    public WcsException(String message) {
        super(message);
        this.httpStatus = -1;
        this.wcsMessage = null;
    }

    public WcsException(String message, Throwable cause) {
        super(message, cause);
        this.httpStatus = -1;
        this.wcsMessage = null;
    }

    public WcsException(int httpStatus, String wcsMessage) {
        super("WCS 请求失败: HTTP " + httpStatus + (wcsMessage != null ? ", " + wcsMessage : ""));
        this.httpStatus = httpStatus;
        this.wcsMessage = wcsMessage;
    }

    public int getHttpStatus() { return httpStatus; }
    public String getWcsMessage() { return wcsMessage; }
}