package com.warehouse.wcs.plc.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * PLC 规则写回动作实体 — 映射 t_plc_rule_write 表
 *
 * 当规则 action_type 含 WRITE 且条件满足触发时，引擎按 seq 顺序将 write_value（支持 ${别名} 模板）
 * 写入目标设备（device_code + 点表 var_name 或裸 var_address）。一条规则可配多个写回动作，实现闭环控制。
 */
@Data
@TableName("t_plc_rule_write")
public class PlcRuleWriteEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属规则(t_plc_rule.id) */
    private Long ruleId;

    /** 目标设备编码（写回哪台 PLC） */
    private String deviceCode;

    /** 点表变量名（填了则地址/类型取自点表） */
    private String varName;

    /** PLC 地址（未填 var_name 时直接指定；Modbus 用 0x/1x/3x/4x + 偏移，如 4x100） */
    private String varAddress;

    /** 写入数据类型：BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING */
    private String dataType;

    /** 写入值模板（支持 ${别名} 引用捕获值，如 1 / ${agvId} / true） */
    private String writeValue;

    /** 执行顺序 */
    private Integer seq;

    /** 备注 */
    private String description;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;
}
