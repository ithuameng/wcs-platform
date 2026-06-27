package com.warehouse.simulator.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * WMS 回调失败重试记录 — 映射 t_wms_callback_retry 表
 *
 * 当 WMS 回调发送失败时写入此表，由定时任务扫描重发。
 * 状态流转：PENDING → (重试成功) → SUCCESS / (超过最大次数) → ABANDONED
 */
@Data
@TableName("t_wms_callback_retry")
public class WmsCallbackRetryEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 任务编号 */
    private String taskNo;

    /** 任务状态: CREATED / EXECUTING / DONE / FAILED / CANCELLED */
    private String taskStatus;

    /** 回调请求体 JSON（仅含 taskNo 和 status） */
    private String payloadJson;

    /** 已重试次数 */
    private Integer retryCount;

    /** 最大重试次数，默认 3 */
    private Integer maxRetries;

    /** 最近一次失败的错误信息 */
    private String lastError;

    /** 重试状态: PENDING / SUCCESS / ABANDONED */
    private String retryStatus;

    /** 下次重试时间 */
    private LocalDateTime nextRetryTime;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    // -- 便捷常量 --

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_ABANDONED = "ABANDONED";
}
