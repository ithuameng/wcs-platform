package com.warehouse.wcs.plc.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * PLC 告警记录实体 — 映射 t_plc_alarm_record 表
 *
 * 告警全生命周期管理：
 *   ACTIVE(活动) → ACK(已确认) → CLOSED(已恢复)
 *                  ACTIVE(活动) → SHELVED(已静默)
 *   ACK auto-close 时 write back CLOSED
 *
 * 业务约束：
 *   - alarm_key = ruleCode + deviceCode + varName 在同一时间只有一个 ACTIVE 记录
 *   - 确认人、确认时间留痕
 *   - snapshot_value 保存触发瞬间的 PLC 值快照，便于原因分析
 */
@Data
@TableName("t_plc_alarm_record")
public class PlcAlarmRecordEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 规则编码（关联 t_plc_rule.rule_code） */
    private String ruleCode;

    /** 设备编码 */
    private String deviceCode;

    /** 变量名 */
    private String varName;

    /** 告警级别：CRITICAL / MAJOR / MINOR / INFO */
    private String alarmLevel;

    /** 告警类型：OVER_LIMIT / COMM_FAIL / STUCK / CUSTOM */
    private String alarmType;

    /** 告警状态：ACTIVE / ACK / CLOSED / SHELVED */
    private String alarmStatus;

    /** 告警消息 */
    private String alarmMessage;

    /** 触发时的 PLC 值快照（JSON） */
    private String snapshotValue;

    /** 触发时的载荷（JSON） */
    private String payload;

    /** 确认人 */
    private String ackBy;

    /** 确认时间 */
    private LocalDateTime ackTime;

    /** 确认备注 */
    private String ackRemark;

    /** 恢复时间 */
    private LocalDateTime recoveredAt;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
