package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 库位编码映射实体 — 映射 t_location_code_mapping 表
 *
 * 记录外部系统（WMS / RCS）的库位码或点位码与 WCS 内部库位编码的对应关系。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_location_code_mapping")
public class LocationCodeMappingEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 外部系统类型: WMS / RCS */
    private String systemType;

    /** 外部系统库位编码 / 点位编码 */
    private String externalCode;

    /** WCS 内部库位编码（t_location.location_code） */
    private String locationCode;

    /** 是否启用 */
    private Boolean enabled;

    /** 备注 */
    private String remark;
}
