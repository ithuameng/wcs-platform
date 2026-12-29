package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 实体公共字段基类：创建/更新时间。
 *
 * 时间由 {@link com.warehouse.wcs.config.MyMetaObjectHandler} 自动填充；
 * 日志表（t_api_log 等，无 update 语义）与时序表不继承。
 */
@Data
public class BaseEntity {

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
