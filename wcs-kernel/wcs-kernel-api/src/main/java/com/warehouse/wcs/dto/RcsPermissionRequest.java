package com.warehouse.wcs.dto;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.Data;

import java.io.Serializable;

/**
 * 入站「取/卸货权限申请」规范化请求。
 *
 * <p>由 {@code AgvDriver#parsePermission} 从各厂商原始报文解析产出，
 * 内置 legacy 协议字段为 {@code batchNumber / taskType}。</p>
 *
 * @author wcs
 */
@Data
public class RcsPermissionRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 批次号（任务唯一标识） */
    private String batchNumber;

    /** 取货类型：LOAD=取货 UNLOAD=卸货 */
    private String taskType;

    /**
     * 按内置 legacy 协议解析权限申请报文。taskType 统一转为大写。
     *
     * @param rawBody 原始 JSON 报文
     * @return 规范化请求
     * @throws IllegalArgumentException 报文为空或非法 JSON
     */
    public static RcsPermissionRequest fromLegacy(String rawBody) {
        if (StrUtil.isBlank(rawBody)) {
            throw new IllegalArgumentException("权限申请报文为空");
        }
        JSONObject obj = JSONUtil.parseObj(rawBody);
        RcsPermissionRequest request = new RcsPermissionRequest();
        request.setBatchNumber(obj.getStr("batchNumber"));
        String taskType = obj.getStr("taskType");
        request.setTaskType(StrUtil.isBlank(taskType) ? null : taskType.trim().toUpperCase());
        return request;
    }
}
