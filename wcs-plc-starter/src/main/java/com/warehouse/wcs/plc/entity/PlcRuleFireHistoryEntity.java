package com.warehouse.wcs.plc.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 规则触发历史记录 — 映射 t_plc_rule_fire_history 表
 *
 * <p>记录每次规则评估的结果（无论是否触发动作），
 * 用于「规则触发历史」时间线展示和问题排查。
 * 每次 {@link com.warehouse.wcs.plc.engine.PlcRuleEngine#evaluate} 调用写入一条记录。
 */
@Data
@TableName("t_plc_rule_fire_history")
public class PlcRuleFireHistoryEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 规则编码 */
    private String ruleCode;

    /** 规则名称（冗余，便于查询时一目了然） */
    private String ruleName;

    /** 设备编码（该规则涉及的主要设备，取第一个条件所属设备） */
    private String deviceCode;

    /** 逻辑是否满足（true=条件成立，false=不成立） */
    private Boolean satisfied;

    /** 是否实际触发了动作（满足 + 冷却/防抖/EDGE 条件通过） */
    private Boolean triggered;

    /** 捕获值快照（JSON，变量名/别名 → 值） */
    private String captured;

    /** 条件明细快照（JSON，每个条件的设备、地址、实测值、比较结果） */
    private String detail;

    /** 动作类型（触发时实际执行的 action_type，逗号分隔） */
    private String actionType;

    /** 载荷（实际发送的 payload） */
    private String payload;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}