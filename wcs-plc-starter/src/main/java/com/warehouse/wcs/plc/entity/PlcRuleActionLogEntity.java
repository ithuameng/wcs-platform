package com.warehouse.wcs.plc.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 规则动作执行日志 — 映射 t_plc_rule_action_log 表
 *
 * <p>记录每次规则触发时各动作的执行结果（成功/失败、耗时、错误原因），
 * 用于排查 Webhook 未送达、WRITE 写失败等问题。
 */
@Data
@TableName("t_plc_rule_action_log")
public class PlcRuleActionLogEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 关联的触发历史 id（t_plc_rule_fire_history.id） */
    private Long historyId;

    /** 规则编码 */
    private String ruleCode;

    /** 动作类型：WEBHOOK / EVENT / WRITE / ALARM_NATIVE */
    private String actionType;

    /** 是否成功 */
    private Boolean success;

    /** 执行耗时(ms) */
    private Long durationMs;

    /** 错误信息（成功时为空） */
    private String errorMessage;

    /** 动作参数摘要（截取关键信息，便于排查） */
    private String actionSummary;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}