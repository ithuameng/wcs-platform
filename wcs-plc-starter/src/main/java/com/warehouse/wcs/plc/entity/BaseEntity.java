package com.warehouse.wcs.plc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * PLC 模块自有实体公共字段基类（创建/更新时间）。
 *
 * <p>刻意不复用内核持久层 BaseEntity，使 PLC starter 只依赖内核 API。
 */
@Data
public class BaseEntity {

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
