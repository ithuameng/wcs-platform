package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作审计日志实体 — 映射 t_audit_log 表
 *
 * 记录所有人工写操作（POST/PUT/DELETE），由 AuditLogAspect 自动写入。
 * 纯日志表：只有操作时间（create_time），无 update 语义。
 */
@Data
@TableName("t_audit_log")
public class AuditLogEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作人（登录名，系统内部操作为 system） */
    private String username;

    /** 业务模块（如 库区类型 / 规则引擎） */
    private String module;

    /** 操作类型：CREATE / UPDATE / DELETE / EXEC */
    private String action;

    /** HTTP 方法 */
    private String method;

    /** 请求路径 */
    private String path;

    /** 请求参数 JSON（截断至 4000） */
    private String params;

    /** 结果摘要 */
    private String result;

    /** 是否成功：0=失败 1=成功 */
    private Integer success;

    /** 失败原因 */
    private String errorMessage;

    /** 客户端 IP */
    private String ip;

    /** 耗时（毫秒） */
    private Integer durationMs;

    /** 操作时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
