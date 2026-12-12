package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.warehouse.wcs.spi.DirectionDefinition;
import lombok.Data;

/**
 * 任务方向字典 — 映射 t_direction 表
 */
@Data
@TableName("t_direction")
public class DirectionEntity extends BaseEntity implements DirectionDefinition {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 方向编码（全大写，作为 taskFlowRules 顶级键与 TaskPlan.taskType 的规范值） */
    private String code;

    /** 展示名 */
    private String displayName;

    /** 是否允许页面手工建单 */
    private Boolean userCreatable;

    /** 是否允许开放接口按方向码建单 */
    private Boolean apiCreatable;

    /** 是否参与按区域自动判定方向 */
    private Boolean autoResolvable;

    /** 兼容旧字段：与 autoResolvable 同步 */
    private Boolean wmsResolvable;

    /** 建单是否必须提供 toCode */
    private Boolean requiresTargetCode;

    /** toCode 为空时是否自动分配目标位 */
    private Boolean supportsAutoTarget;

    /** 蓄单池巷道推断来源：FROM/TO/NONE */
    private String aisleSource;

    /** 是否允许直运巷道优化 */
    private Boolean supportsDirectAisle;

    /** 自动判定优先级（小者优先） */
    private Integer resolveOrder;

    /** 是否启用 */
    private Boolean enabled;

    /** 说明 */
    private String description;
}
