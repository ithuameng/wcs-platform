package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 车辆品类配置实体 — 映射 t_rcs_vehicle_class 表。
 *
 * <p>取代原 {@code application.yml} 的 {@code rcs.vehicle-classes.*}：
 * robotTag / 启用开关 / 区域限制 / 所属 RCS 实例全部入库，配置页可视化维护。</p>
 */
@Data
@TableName("t_rcs_vehicle_class")
public class RcsVehicleClassEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 品类编码（LATENT / CARRY / CTU...），唯一，统一大写 */
    private String classCode;

    /** 品类显示名（页面展示用） */
    private String className;

    /** RCS 机器人标签（下发 RCS 区分车型） */
    private String robotTag;

    /** 是否启用（false 时该品类步骤拒绝派发） */
    private Boolean enabled;

    /** 区域限制（预留，如巷道编码前缀） */
    private String areaLimit;

    /** 所属 RCS 实例 key（对应 t_rcs_instance.instance_key）；空 = default 实例 */
    private String rcsInstance;

    /** 备注（现场可读） */
    private String remark;

    /** 排序权重（页面列表顺序） */
    private Integer sortNo;
}
