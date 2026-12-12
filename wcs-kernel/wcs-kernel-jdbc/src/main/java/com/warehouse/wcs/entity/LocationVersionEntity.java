package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 库位版本实体 — 映射 t_location_version 表。
 *
 * <p>一条记录 = 一个仓库的库位布局快照。warehouse_code 为业务身份（唯一）。
 * 内部快照 {@code __PRE_SWITCH__} 不出现在版本列表，仅用于「切换前现场」一键回退。</p>
 */
@TableName("t_location_version")
public class LocationVersionEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 仓库编码（版本身份） */
    private String warehouseCode;

    /** 仓库名称 */
    private String warehouseName;

    /** 备注；内部快照中保存原仓库编码 */
    private String description;

    /** 库位布局快照 JSON */
    private String snapshotJson;

    /** 快照内库位数量 */
    private Integer locationCount;

    /** 是否当前生效版本 */
    private Boolean active;

    /** 当前生效版本是否有新上传待生效 */
    @TableField(updateStrategy = com.baomidou.mybatisplus.annotation.FieldStrategy.ALWAYS)
    private Boolean pending;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getWarehouseCode() { return warehouseCode; }
    public void setWarehouseCode(String warehouseCode) { this.warehouseCode = warehouseCode; }
    public String getWarehouseName() { return warehouseName; }
    public void setWarehouseName(String warehouseName) { this.warehouseName = warehouseName; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getSnapshotJson() { return snapshotJson; }
    public void setSnapshotJson(String snapshotJson) { this.snapshotJson = snapshotJson; }
    public Integer getLocationCount() { return locationCount; }
    public void setLocationCount(Integer locationCount) { this.locationCount = locationCount; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
    public Boolean getPending() { return pending; }
    public void setPending(Boolean pending) { this.pending = pending; }
}
