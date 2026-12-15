package com.warehouse.wcs.model;

/** 派单门禁首次命中的条件。只有任务锁提供持锁任务号，不从展示文案反推依赖。 */
public record DispatchBlock(Cause cause, String resource, String ownerTaskNo, String message) {
    public enum Cause {
        DEVICE_OFFLINE, TASK_LOCK, BUSINESS_LOCK, STATE_MISMATCH, OPEN_EXCEPTION, GUARD
    }

    /** 当前连续阻塞期的内存观测（毫秒）。重启后从首次重扫开始计时。 */
    public record Observation(DispatchBlock reason, long since, long checkedAt) {}
}
