package com.warehouse.wcs.entity;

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

    /** 任务状态: CREATED / EXECUTING / DONE / FAILED / CANCELLED
     *  与 task_no 组成唯一键 uk_taskno_status，保证每个 (taskNo, status) 只回调一次 */
    private String taskStatus;

    /** 回调请求体 JSON（含 taskNo/status 与附加业务字段） */
    private String payloadJson;

    /** 回调目标 URL（为空则用全局配置 url，用于多端点可靠回调） */
    private String url;

    /** 已重试次数 */
    private Integer retryCount;

    /** 最大重试次数，默认 3 */
    private Integer maxRetries;

    /** 最近一次失败的错误信息 */
    private String lastError;

    /** 重试状态: SENDING / PENDING / SUCCESS / FAILED / ABANDONED */
    private String retryStatus;

    /** 下次重试时间 */
    private LocalDateTime nextRetryTime;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    // -- 便捷常量 --

    /** 发送中（占位状态）：首次同步占位插入时使用，定时重试任务不会扫描此状态 */
    public static final String STATUS_SENDING = "SENDING";
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SUCCESS = "SUCCESS";
    /** WMS业务失败：发送成功但WMS返回success=false，可在页面手动重试 */
    public static final String STATUS_FAILED = "FAILED";
    /** 放弃：超过最大重试次数仍失败，不再重试 */
    public static final String STATUS_ABANDONED = "ABANDONED";
}
