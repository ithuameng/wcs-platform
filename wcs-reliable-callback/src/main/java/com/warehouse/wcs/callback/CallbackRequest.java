package com.warehouse.wcs.callback;

import lombok.Getter;
import lombok.Setter;

/**
 * 一次出站回调请求的通用载体（与具体业务解耦）
 *
 * 调用方只需提供业务主键（taskNo）、状态（status）与需要回写的字段，
 * 由 {@link ReliableCallbackService} 负责序列化、幂等占位、异步发送与重试。
 */
@Getter
@Setter
public class CallbackRequest {

    /** 业务主键，例如任务号 */
    private String taskNo;

    /** 状态标识，例如 CREATED / DONE / FAILED */
    private String status;

    /** 业务类型（可选，进入回写报文） */
    private String taskType;

    /** 起始位置编码（可选） */
    private String fromCode;

    /** 目标位置编码（可选） */
    private String toCode;

    /** 本次请求的最大重试次数覆盖（为空则用全局配置） */
    private Integer maxRetries;
}
