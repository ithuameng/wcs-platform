package com.warehouse.simulator.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 自定义策略实体 — 映射 t_custom_strategy 表
 *
 * 支持用户在前端通过组合已有 step 原子来定义新策略（低代码编排）。
 * 自定义策略可在场景配置的策略链中引用，与内置 Java 策略平级使用。
 */
@Data
@TableName("t_custom_strategy")
public class CustomStrategyEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 策略唯一名称（如 "MyFastInboundStrategy"），在策略链中引用 */
    private String strategyName;

    /** 策略显示名称 */
    private String displayName;

    /** 策略描述 */
    private String description;

    /** 适用任务类型：INBOUND / OUTBOUND / REPLENISH / MOVE */
    private String taskType;

    /** Step 定义列表（JSON 数组），每个元素包含 stepType/fromZone/fromExpect/fromAfter/toZone/toExpect/toAfter 等 */
    private String stepDefinitions;

    /** 是否启用 */
    private Boolean enabled;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
