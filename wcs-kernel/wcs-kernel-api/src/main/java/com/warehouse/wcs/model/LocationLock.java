package com.warehouse.wcs.model;

/**
 * 库位业务锁（P4-3）。
 *
 * <p>不可变对象：加锁/解锁都是「新建一条 + 从列表移除一条」，
 * 不存在原地修改导致的可见性问题。内存中以不可变列表挂在 {@link Position} 上，
 * 数据库 {@code t_location_lock} 为真相源（重启后据此恢复）。</p>
 */
public class LocationLock {

    /** 锁唯一标识（业务主键，解锁按它定位；不用自增 id，便于跨库迁移） */
    private final String lockId;

    /** 库位编码 */
    private final String locationCode;

    /** 锁类型 */
    private final LocationLockType lockType;

    /** 锁原因（现场可读，如"质检待判定"/"客户退货待处理"） */
    private final String lockReason;

    /** 释放方式 */
    private final LockReleaseMode releaseMode;

    /** 到期时间（epoch millis）；releaseMode=TIME 时必填，其余可空 */
    private final Long releaseAt;

    /** 关联业务单号（质检单/异常单等），用于外部事件释放与幂等去重 */
    private final String lockRef;

    /** 加锁人（登录用户名，系统自动加锁为 system） */
    private final String lockedBy;

    /** 加锁时间（epoch millis） */
    private final long createdAt;

    public LocationLock(String lockId, String locationCode, LocationLockType lockType, String lockReason,
                        LockReleaseMode releaseMode, Long releaseAt, String lockRef,
                        String lockedBy, long createdAt) {
        this.lockId = lockId;
        this.locationCode = locationCode;
        this.lockType = lockType;
        this.lockReason = lockReason;
        this.releaseMode = releaseMode;
        this.releaseAt = releaseAt;
        this.lockRef = lockRef;
        this.lockedBy = lockedBy;
        this.createdAt = createdAt;
    }

    /**
     * 是否已到期（仅 TIME 模式参与自动释放）。
     *
     * <p>MANUAL/EVENT 即使填了 releaseAt 也不会自动放行 —— 那种锁的语义是
     * "必须有人确认"，时间只是个提醒。
     */
    public boolean isExpired(long now) {
        return releaseMode == LockReleaseMode.TIME && releaseAt != null && releaseAt <= now;
    }

    /** 释放条件的人类可读描述（前端展示 / 阻塞原因用） */
    public String releaseDesc() {
        if (releaseMode == null) {
            return "未知";
        }
        switch (releaseMode) {
            case TIME:
                return releaseAt != null ? "到期自动释放（" + releaseAt + "）" : "到期自动释放（未设时间）";
            case EVENT:
                return lockRef != null && !lockRef.isEmpty()
                        ? "外部事件释放（" + lockRef + "）" : "外部事件释放";
            case MANUAL:
            default:
                return "人工释放";
        }
    }

    /** 阻塞原因摘要，如 "质检扣留(QC)" */
    public String brief() {
        String type = lockType != null ? lockType.getDesc() + "(" + lockType.name() + ")" : "未知锁";
        return lockReason != null && !lockReason.isEmpty() ? type + "：" + lockReason : type;
    }

    public String getLockId() { return lockId; }
    public String getLocationCode() { return locationCode; }
    public LocationLockType getLockType() { return lockType; }
    public String getLockReason() { return lockReason; }
    public LockReleaseMode getReleaseMode() { return releaseMode; }
    public Long getReleaseAt() { return releaseAt; }
    public String getLockRef() { return lockRef; }
    public String getLockedBy() { return lockedBy; }
    public long getCreatedAt() { return createdAt; }

    @Override
    public String toString() {
        return "LocationLock{id=" + lockId + ", location=" + locationCode
                + ", type=" + lockType + ", mode=" + releaseMode + ", releaseAt=" + releaseAt + "}";
    }
}
