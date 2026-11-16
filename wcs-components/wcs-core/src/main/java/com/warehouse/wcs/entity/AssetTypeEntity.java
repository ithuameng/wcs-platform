package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 载具类型实体 — 映射 t_asset_type 表（P4-4）。
 *
 * <p>类型字典可配（托盘/货架/笼车…），不写死在代码里；台账只引用 type_code。</p>
 */
@TableName("t_asset_type")
public class AssetTypeEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 类型编码（唯一，如 PALLET / RACK / CAGE） */
    private String typeCode;

    /** 类型名称（如 托盘 / 货架） */
    private String typeName;

    /** 该类型载具的标准高度(mm)，供上架限高校验参考，可空 */
    private Integer heightMm;

    /** 是否启用（0 停用 / 1 启用） */
    private Integer enabled;

    /** 排序号（小的在前） */
    private Integer sortNo;

    /** 备注 */
    private String remark;

    // ========== Getter / Setter ==========

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTypeCode() { return typeCode; }
    public void setTypeCode(String typeCode) { this.typeCode = typeCode; }

    public String getTypeName() { return typeName; }
    public void setTypeName(String typeName) { this.typeName = typeName; }

    public Integer getHeightMm() { return heightMm; }
    public void setHeightMm(Integer heightMm) { this.heightMm = heightMm; }

    public Integer getEnabled() { return enabled; }
    public void setEnabled(Integer enabled) { this.enabled = enabled; }

    public Integer getSortNo() { return sortNo; }
    public void setSortNo(Integer sortNo) { this.sortNo = sortNo; }

    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}
