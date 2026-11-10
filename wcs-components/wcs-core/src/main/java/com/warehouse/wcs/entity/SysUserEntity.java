package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 系统用户实体 — 映射 t_sys_user 表
 *
 * 仅登录认证用（无权限体系），密码存 BCrypt 哈希。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_sys_user")
public class SysUserEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 登录名（唯一） */
    private String username;

    /** 密码（BCrypt 哈希），任何接口不得返回该字段 */
    private String password;

    /** 显示名 */
    private String displayName;

    /** 是否启用：0=禁用 1=启用 */
    private Boolean enabled;
}
