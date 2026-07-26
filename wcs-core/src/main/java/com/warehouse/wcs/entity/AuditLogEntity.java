package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作审计日志实体 — 映射 t_audit_log 表
 *
 * 记录关键操作的变更轨迹（谁、何时、对什么对象、做了什么、变更内容）。
 * 通过 @AuditOperation 注解 + AOP 自动采集。
 */
@Data
@TableName("t_audit_log")
public class AuditLogEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作人 */
    private String operator;

    /** 操作类型：CREATE / UPDATE / DELETE / CONNECT / DISCONNECT / WRITE_VAR / TOGGLE 等 */
    private String operateType;

    /** 目标对象类型：DEVICE / VARIABLE / RULE / PRODUCT */
    private String targetType;

    /** 目标对象标识（如设备编码、变量名等业务 key） */
    private String targetKey;

    /** 目标对象ID */
    private Long targetId;

    /** 操作描述 */
    private String description;

    /** 请求参数（JSON） */
    private String requestParams;

    /** 变更前数据（JSON），UPDATE/DELETE 时记录 */
    private String beforeData;

    /** 变更后数据（JSON），CREATE/UPDATE 时记录 */
    private String afterData;

    /** 操作IP */
    private String clientIp;

    /** 是否成功：0=失败 1=成功 */
    private Integer success;

    /** 错误信息（失败时填充） */
    private String errorMessage;

    /** 耗时（毫秒） */
    private Integer durationMs;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
