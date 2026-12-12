package com.warehouse.wcs.dto;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.Data;

import java.io.Serializable;

/**
 * 入站「任务状态回传」规范化事件。
 *
 * <p>由 {@code AgvDriver#parseCallback} 从各厂商原始报文解析产出，屏蔽厂商字段差异，
 * 供上层统一处理。内置 legacy 协议字段为 {@code batchNumber / status / loadCompleted}。</p>
 *
 * <p>状态语义：0=init 1=已分解 2=已派发 3=任务中 4=已完成 5=已取消 6=异常。</p>
 *
 * @author wcs
 */
@Data
public class RcsCallbackEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 批次号（任务唯一标识） */
    private String batchNumber;

    /** 任务状态 */
    private Integer status;

    /** 是否已完成取/放货（1=是 0=否），可为空 */
    private Integer loadCompleted;

    /**
     * 按内置 legacy 协议解析回传报文。
     *
     * @param rawBody 原始 JSON 报文
     * @return 规范化事件
     * @throws IllegalArgumentException 报文为空或非法 JSON
     */
    public static RcsCallbackEvent fromLegacy(String rawBody) {
        if (StrUtil.isBlank(rawBody)) {
            throw new IllegalArgumentException("回调报文为空");
        }
        JSONObject obj = JSONUtil.parseObj(rawBody);
        RcsCallbackEvent event = new RcsCallbackEvent();
        event.setBatchNumber(obj.getStr("batchNumber"));
        event.setStatus(obj.getInt("status"));
        event.setLoadCompleted(obj.getInt("loadCompleted"));
        return event;
    }

    /** 报文是否包含必要字段（batchNumber + status） */
    public boolean isComplete() {
        return StrUtil.isNotBlank(batchNumber) && status != null;
    }
}
