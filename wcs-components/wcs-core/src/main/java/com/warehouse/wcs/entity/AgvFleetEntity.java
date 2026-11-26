package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** AGV 车队配置实体 — 映射 t_agv_fleet 表 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_agv_fleet")
public class AgvFleetEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** AGV 唯一编号 */
    private String agvId;

    /** 车辆品类（大写） */
    private String vehicleClass;

    /** 显示名称 */
    private String agvName;

    /** 是否启用 */
    private Boolean enabled;

    /** 同品类内排序 */
    private Integer sortNo;

    /** 备注 */
    private String remark;
}
