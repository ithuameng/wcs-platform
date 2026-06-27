package com.warehouse.simulator.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.io.Serializable;

/**
 * 取卸货权限申请响应
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RcsPickPermissionResponse implements Serializable {

    /**
     * 0=处理成功，非0=系统异常
     */
    private Integer code;

    /**
     * 响应消息
     */
    private String msg;

    /**
     * 是否允许取/卸货
     */
    private Boolean allowed;

    /**
     * 校验的仓位编码（方便 RCS 日志追踪）
     */
    private String positionCode;

    /**
     * 拒绝原因（仅 allowed=false 时返回）
     */
    private String reason;

    /**
     * 工厂方法：允许
     */
    public static RcsPickPermissionResponse allowed(String positionCode) {
        RcsPickPermissionResponse resp = new RcsPickPermissionResponse();
        resp.setCode(0);
        resp.setMsg("success");
        resp.setAllowed(true);
        resp.setPositionCode(positionCode);
        return resp;
    }

    /**
     * 工厂方法：不允许
     */
    public static RcsPickPermissionResponse denied(String positionCode, String reason) {
        RcsPickPermissionResponse resp = new RcsPickPermissionResponse();
        resp.setCode(0);
        resp.setMsg("success");
        resp.setAllowed(false);
        resp.setPositionCode(positionCode);
        resp.setReason(reason);
        return resp;
    }

    /**
     * 工厂方法：系统异常
     */
    public static RcsPickPermissionResponse error(int code, String msg) {
        RcsPickPermissionResponse resp = new RcsPickPermissionResponse();
        resp.setCode(code);
        resp.setMsg(msg);
        return resp;
    }
}
