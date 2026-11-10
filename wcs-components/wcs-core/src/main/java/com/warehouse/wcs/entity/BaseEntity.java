package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 实体公共审计字段基类：创建/更新时间 + 操作人。
 *
 * - 时间由 {@link com.warehouse.wcs.config.MyMetaObjectHandler} 自动填充；
 * - 操作人取自 {@link com.warehouse.wcs.context.UserContext}（登录用户名，系统内部操作回退 system）。
 *
 * 业务/配置实体继承本类即可获得完整审计字段；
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

    /** 创建人（登录用户名，系统内部操作为 system） */
    @TableField(fill = FieldFill.INSERT)
    private String createBy;

    /** 更新人（登录用户名，系统内部操作为 system） */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private String updateBy;
}
