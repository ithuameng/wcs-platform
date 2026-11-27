package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 系统运行时配置实体 — 映射 t_sys_config 表。
 *
 * <p>存放需要「运行期热切换 + 持久化」的全局开关，取代只能改 {@code application.yml}
 * 后重启的方式。当前用于 RCS 全局开关 {@code rcs.global.enabled}；
 * 后续同类运行时开关可直接复用本表。</p>
 */
@Data
@TableName("t_sys_config")
public class SysConfigEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 配置键（唯一，如 rcs.global.enabled） */
    private String configKey;

    /** 配置值（字符串，按 key 语义解析） */
    private String configValue;

    /** 备注（现场可读） */
    private String remark;
}
