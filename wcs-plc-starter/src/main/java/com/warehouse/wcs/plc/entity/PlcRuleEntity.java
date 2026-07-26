package com.warehouse.wcs.plc.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * PLC 复合条件规则头 — 映射 t_plc_rule 表
 *
 * 一条规则包含多个条件（t_plc_rule_condition，AND 组合）。
 * 当所有条件同时满足时，按 trigger_mode 触发一次动作（action_type 决定动作出口）。
 */
@Data
@TableName("t_plc_rule")
public class PlcRuleEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 规则编码（唯一，业务侧引用） */
    private String ruleCode;

    /** 规则名称 */
    private String ruleName;

    /** 是否启用（1启用 0停用） */
    private Boolean enabled;

    /** 触发方式：EDGE(跳变触发一次) / LEVEL(持续满足按间隔重发) */
    private String triggerMode;

    /** 防抖/最小触发间隔(ms)，仅 LEVEL 模式生效 */
    private Integer debounceMs;

    /** 逻辑表达式：引用条件 alias，支持 AND/OR/NOT/括号；为空=全部 AND */
    private String logicExpr;

    /** 持续满足毫秒数：条件成立后需持续该时长才真正触发（0=立即） */
    private Integer holdMs;

    /** 触发后冷却毫秒：触发后静默该时长（0=无） */
    private Integer cooldownMs;

    /** 读失败策略：FAIL(视为不满足) / SKIP(本拍跳过，保留状态) */
    private String errorPolicy;

    /** 动作类型：WEBHOOK / EVENT，可逗号分隔多动作（如 EVENT,WEBHOOK） */
    private String actionType;

    /** 动作配置(JSON)，如 {"url":"http://...","method":"POST"} */
    private String actionConfig;

    /** 动作载荷模板(JSON)，用 ${别名} 引用捕获到的 PLC 值 */
    private String payloadTemplate;

    /** 备注 */
    private String description;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;
}
