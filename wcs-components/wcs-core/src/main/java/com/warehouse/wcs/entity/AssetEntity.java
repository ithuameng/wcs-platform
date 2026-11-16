package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 载具台账实体 — 映射 t_asset 表（P4-4）。
 *
 * <p><b>真相源说明</b>：库位↔载具的绑定关系真相源仍是 {@code Position.palletCode}（内存 + t_location），
 * 本表是"台账视图 + 状态机 + 统计口径"。绑定/解绑/转移只能走 {@code PositionService}，
 * 本表由 {@code AssetLedgerHook} 被动同步，避免双写不一致。</p>
 */
@TableName("t_asset")
public class AssetEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 载具编码（= 库位上的托盘/货架码 region.palletCode，唯一） */
    private String assetCode;

    /** 载具类型编码（关联 t_asset_type.type_code；为空视为默认类型） */
    private String assetType;

    /** 状态：IDLE / IN_USE / MISSING */
    private String status;

    /** 当前所在库位编码（在途或未绑定为空；解绑时需要能写回 NULL，故用 ALWAYS 策略） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String positionCode;

    /** 所在区域编码（从库位带出，便于按区域统计，避免统计时反复 join；解绑时需要能写回 NULL） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String zoneCode;

    /** 占用中的任务号（status=IN_USE 时有值；任务释放时需要能写回 NULL） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String bindTaskNo;

    /** RCS/外部系统侧的载具号（如 AGV 读到的容器号，可与 assetCode 不同） */
    private String rcsCode;

    /** 是否启用（0 停用 / 1 启用），停用载具不参与分配 */
    private Integer enabled;

    /** 备注 */
    private String remark;

    // ========== Getter / Setter ==========

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getAssetCode() { return assetCode; }
    public void setAssetCode(String assetCode) { this.assetCode = assetCode; }

    public String getAssetType() { return assetType; }
    public void setAssetType(String assetType) { this.assetType = assetType; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getPositionCode() { return positionCode; }
    public void setPositionCode(String positionCode) { this.positionCode = positionCode; }

    public String getZoneCode() { return zoneCode; }
    public void setZoneCode(String zoneCode) { this.zoneCode = zoneCode; }

    public String getBindTaskNo() { return bindTaskNo; }
    public void setBindTaskNo(String bindTaskNo) { this.bindTaskNo = bindTaskNo; }

    public String getRcsCode() { return rcsCode; }
    public void setRcsCode(String rcsCode) { this.rcsCode = rcsCode; }

    public Integer getEnabled() { return enabled; }
    public void setEnabled(Integer enabled) { this.enabled = enabled; }

    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }

    @Override
    public String toString() {
        return "AssetEntity{code='" + assetCode + "', type='" + assetType + "', status='" + status
                + "', position='" + positionCode + "', taskNo='" + bindTaskNo + "'}";
    }
}
