package com.warehouse.wcs.plc.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * PLC 复合条件规则 - 条件行 — 映射 t_plc_rule_condition 表
 *
 * 同一 rule_id 下的多条条件以 AND 组合。
 * 取值方式二选一：
 *   1. 填 var_name → 从点表(PlcVariableEntity)取地址与类型；
 *   2. 填 var_address + data_type → 直接读取。
 * alias 作为该条件当前值的输出名，供 payload_template 的 ${别名} 引用。
 */
@Data
@TableName("t_plc_rule_condition")
public class PlcRuleConditionEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属规则 id */
    private Long ruleId;

    /** 设备编码 */
    private String deviceCode;

    /** 点表变量名（填了则从点表取地址+类型） */
    private String varName;

    /** PLC 地址（未填 var_name 时直接指定） */
    private String varAddress;

    /** 数据类型：BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING */
    private String dataType;

    /** 运算符：EQ/NE/GT/GE/LT/LE/TRUE/FALSE */
    private String operator;

    /** 期望值（按类型解析） */
    private String expectedValue;

    /** 该条件值的输出名，用于 ${别名} 替换 */
    private String alias;

    /** 位提取：整型有效，取该 bit 作为 BOOL(0/1) 再比较 */
    private Integer bitIndex;

    /** 排序 */
    private Integer seq;

    /** 备注 */
    private String description;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;
}
