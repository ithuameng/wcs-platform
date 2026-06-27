package com.warehouse.simulator.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 库位区域类型配置实体 — 映射 t_zone_type 表
 */
@Data
@TableName("t_zone_type")
public class ZoneTypeEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 区域编码 */
    private String zoneCode;

    /** 区域显示名称 */
    private String zoneName;

    /** 区域大类：BUFFER / DOCK / STORAGE */
    private String zoneCategory;

    /** 允许的状态列表（逗号分隔） */
    private String allowedStates;

    /** 排序权重 */
    private Integer sortOrder;

    /** 是否启用 */
    private Boolean enabled;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
