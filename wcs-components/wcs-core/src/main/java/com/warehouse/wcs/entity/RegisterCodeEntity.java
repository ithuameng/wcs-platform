package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 注册码 — 映射 t_register_code
 *
 * 一次性 + 限时：由 admin 生成，注册成功即刻作废；超过 expireAt 未使用同样作废。
 * 是否可用不看独立状态字段，由 usedAt / expireAt 实时推导，避免状态冗余不一致。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_register_code")
public class RegisterCodeEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 注册码（唯一，8 位大写字母数字，已剔除 I/L/O/0/1 等易混淆字符） */
    private String code;

    /** 过期时间 */
    private LocalDateTime expireAt;

    /** 使用者用户名（null=未使用） */
    private String usedBy;

    /** 使用时间（null=未使用） */
    private LocalDateTime usedAt;
}
