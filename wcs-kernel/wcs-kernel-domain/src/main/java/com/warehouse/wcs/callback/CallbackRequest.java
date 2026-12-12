package com.warehouse.wcs.callback;

import lombok.Getter;
import lombok.Setter;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 一次出站回调请求的通用载体（与具体业务解耦）
 *
 * 调用方只需提供业务主键（taskNo）、状态（status）与需要回写的字段，
 * 由 {@link ReliableCallbackService} 负责序列化、幂等占位、异步发送与重试。
 *
 * <p>扩展能力（保持向后兼容，旧调用不受影响）：
 * <ul>
 *   <li>{@link #url}：覆盖目标回调地址（为空则用全局 {@code wms.callback.url}），
 *       用于向多个不同宿主/端点发送可靠回调（如 RFID 过门校验转发 WMS）；</li>
 *   <li>{@link #extraPayload}：附加业务字段，随报文一并发送（如 RFID 过门的
 *       deviceCode/direction/epcList/edgeTime），键冲突时以附加字段为准。</li>
 * </ul>
 */
@Getter
@Setter
public class CallbackRequest {

    /** 业务主键，例如任务号 / RFID 过门事件ID(deviceCode_edgeTime) */
    private String taskNo;

    /** 状态标识，例如 CREATED / DONE / FAILED / GATE */
    private String status;

    /** 业务类型（可选，进入回写报文） */
    private String taskType;

    /** 起始位置编码（可选） */
    private String fromCode;

    /** 目标位置编码（可选） */
    private String toCode;

    /** 本次请求的最大重试次数覆盖（为空则用全局配置） */
    private Integer maxRetries;

    /** 回调目标 URL 覆盖（为空则用全局配置 url；重试时同样按此地址发送） */
    private String url;

    /** 附加业务字段（合并进回调报文；键冲突时覆盖框架默认字段） */
    private Map<String, Object> extraPayload;

    /** 便捷方法：追加一个附加业务字段 */
    public CallbackRequest addPayload(String key, Object value) {
        if (extraPayload == null) {
            extraPayload = new LinkedHashMap<>();
        }
        extraPayload.put(key, value);
        return this;
    }
}
