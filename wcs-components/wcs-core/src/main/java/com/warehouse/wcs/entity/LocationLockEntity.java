package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 库位业务锁实体 — 映射 t_location_lock 表（P4-3）。
 *
 * <p>一个库位可同时有多条锁（如既被质检扣留又被人工挂起），
 * 唯一索引 uk_location_type_ref 只保证「同一业务单号不重复加同一类型的锁」。</p>
 */
@TableName("t_location_lock")
public class LocationLockEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 锁业务主键（唯一） */
    private String lockId;

    /** 库位编码 */
    private String locationCode;

    /** 锁类型：TASK / QC / HOLD / ISOLATION */
    private String lockType;

    /** 锁原因 */
    private String lockReason;

    /** 释放方式：TIME / MANUAL / EVENT */
    private String releaseMode;

    /** 到期时间（epoch millis） */
    private Long releaseAt;

    /** 关联业务单号（用于外部事件释放与幂等） */
    private String lockRef;

    /** 加锁人 */
    private String lockedBy;

    // ========== Getter / Setter ==========

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getLockId() { return lockId; }
    public void setLockId(String lockId) { this.lockId = lockId; }

    public String getLocationCode() { return locationCode; }
    public void setLocationCode(String locationCode) { this.locationCode = locationCode; }

    public String getLockType() { return lockType; }
    public void setLockType(String lockType) { this.lockType = lockType; }

    public String getLockReason() { return lockReason; }
    public void setLockReason(String lockReason) { this.lockReason = lockReason; }

    public String getReleaseMode() { return releaseMode; }
    public void setReleaseMode(String releaseMode) { this.releaseMode = releaseMode; }

    public Long getReleaseAt() { return releaseAt; }
    public void setReleaseAt(Long releaseAt) { this.releaseAt = releaseAt; }

    public String getLockRef() { return lockRef; }
    public void setLockRef(String lockRef) { this.lockRef = lockRef; }

    public String getLockedBy() { return lockedBy; }
    public void setLockedBy(String lockedBy) { this.lockedBy = lockedBy; }

    @Override
    public String toString() {
        return "LocationLockEntity{" +
                "lockId='" + lockId + '\'' +
                ", locationCode='" + locationCode + '\'' +
                ", lockType='" + lockType + '\'' +
                ", releaseMode='" + releaseMode + '\'' +
                ", releaseAt=" + releaseAt +
                '}';
    }
}
