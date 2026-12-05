package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.*;

/**
 * 库位实体 — 映射 t_location 表
 */
@TableName("t_location")
public class LocationEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 库位编码，如 A010101 */
    private String locationCode;

    /** 区域类型: STORAGE / INBOUND_BUFFER / OUTBOUND_BUFFER / DOCK */
    private String zoneType;

    /** 巷道编号: A ~ P */
    private String aisleCode;

    /** 排（沿巷道纵深序号） */
    private Integer rowNo;

    /** 列: 1=左侧, 2=右侧 */
    private Integer columnNo;

    /** 层: 1=底层, 2=高层 */
    private Integer layerNo;

    /** 物理通道/列号（地堆 LIFO 场景使用） */
    private String laneCode;

    /** LIFO栈编码；一个物理列可拆多个独立栈，缺省可等于 laneCode */
    private String stackCode;

    /** 栈内深度：1=最里，数字越大越外 */
    private Integer depthIndex;

    /** 当前状态: FREE / HAS_RACK / HAS_RACK_GOODS / LOCKED */
    private String state;

    /** 锁定任务编号（NULL=未锁） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String lockedByTask;

    /** 锁定时间戳（毫秒） */
    private Long lockedAt;

    /** 锁前状态（超时恢复用） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String preLockState;

    /** 托盘条码（HAS_RACK_GOODS 时记录当前承载的托盘编码） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String palletCode;

    // ========== Getter / Setter ==========

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getLocationCode() { return locationCode; }
    public void setLocationCode(String locationCode) { this.locationCode = locationCode; }

    public String getZoneType() { return zoneType; }
    public void setZoneType(String zoneType) { this.zoneType = zoneType; }

    public String getAisleCode() { return aisleCode; }
    public void setAisleCode(String aisleCode) { this.aisleCode = aisleCode; }

    public Integer getRowNo() { return rowNo; }
    public void setRowNo(Integer rowNo) { this.rowNo = rowNo; }

    public Integer getColumnNo() { return columnNo; }
    public void setColumnNo(Integer columnNo) { this.columnNo = columnNo; }

    public Integer getLayerNo() { return layerNo; }
    public void setLayerNo(Integer layerNo) { this.layerNo = layerNo; }

    public String getLaneCode() { return laneCode; }
    public void setLaneCode(String laneCode) { this.laneCode = laneCode; }

    public String getStackCode() { return stackCode; }
    public void setStackCode(String stackCode) { this.stackCode = stackCode; }

    public Integer getDepthIndex() { return depthIndex; }
    public void setDepthIndex(Integer depthIndex) { this.depthIndex = depthIndex; }

    public String getState() { return state; }
    public void setState(String state) { this.state = state; }

    public String getLockedByTask() { return lockedByTask; }
    public void setLockedByTask(String lockedByTask) { this.lockedByTask = lockedByTask; }

    public Long getLockedAt() { return lockedAt; }
    public void setLockedAt(Long lockedAt) { this.lockedAt = lockedAt; }

    public String getPreLockState() { return preLockState; }
    public void setPreLockState(String preLockState) { this.preLockState = preLockState; }

    public String getPalletCode() { return palletCode; }
    public void setPalletCode(String palletCode) { this.palletCode = palletCode; }

    @Override
    public String toString() {
        return "LocationEntity{" +
                "id=" + id +
                ", locationCode='" + locationCode + '\'' +
                ", zoneType='" + zoneType + '\'' +
                ", aisleCode='" + aisleCode + '\'' +
                ", rowNo=" + rowNo +
                ", columnNo=" + columnNo +
                ", layerNo=" + layerNo +
                ", state='" + state + '\'' +
                ", lockedByTask='" + lockedByTask + '\'' +
                '}';
    }
}
