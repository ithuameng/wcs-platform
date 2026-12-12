package com.warehouse.wcs.dto;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.io.Serializable;

/**
 * 入站「取/卸货权限申请」规范化响应。
 *
 * <p>WCS 业务判定结果统一用本类型表达，随后由
 * {@code AgvDriver#formatPermissionResponse} 格式化为各厂商期望的响应报文。</p>
 *
 * @author wcs
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RcsPermissionResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 0=成功 非0=失败 */
    private Integer code;

    /** 提示信息 */
    private String msg;

    /** 是否允许动作 */
    private Boolean allowed;

    /** 允许动作时返回的货位/库位编码 */
    private String positionCode;

    /** 拒绝原因 */
    private String reason;

    /** 允许动作 */
    public static RcsPermissionResult allowed(String positionCode) {
        RcsPermissionResult result = new RcsPermissionResult();
        result.setCode(0);
        result.setMsg("success");
        result.setAllowed(true);
        result.setPositionCode(positionCode);
        return result;
    }

    /** 拒绝动作 */
    public static RcsPermissionResult denied(String positionCode, String reason) {
        RcsPermissionResult result = new RcsPermissionResult();
        result.setCode(0);
        result.setMsg("success");
        result.setAllowed(false);
        result.setPositionCode(positionCode);
        result.setReason(reason);
        return result;
    }

    /** 处理异常 */
    public static RcsPermissionResult error(int code, String msg) {
        RcsPermissionResult result = new RcsPermissionResult();
        result.setCode(code);
        result.setMsg(msg);
        return result;
    }

    /**
     * 序列化为 JSON（忽略 null 字段），供驱动默认格式化实现使用。
     */
    public String toJson() {
        JSONObject obj = JSONUtil.createObj();
        if (code != null) {
            obj.set("code", code);
        }
        if (msg != null) {
            obj.set("msg", msg);
        }
        if (allowed != null) {
            obj.set("allowed", allowed);
        }
        if (positionCode != null) {
            obj.set("positionCode", positionCode);
        }
        if (reason != null) {
            obj.set("reason", reason);
        }
        return obj.toString();
    }
}
