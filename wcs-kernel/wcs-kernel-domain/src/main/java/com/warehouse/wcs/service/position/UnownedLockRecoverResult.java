package com.warehouse.wcs.service.position;

import com.warehouse.wcs.model.PositionState;

/**
 * 无主锁恢复结果。
 *
 * <p>巡检执行恢复后返回，用于日志与运维端点展示：
 * 区分「已恢复」与「主动跳过（附原因）」，
 * 便于在巡检未生效时快速判断是没检测到、还是检测到了但拒绝处理。
 */
public class UnownedLockRecoverResult {

    private final String code;
    private final boolean recovered;
    private final PositionState target;
    private final String reason;

    private UnownedLockRecoverResult(String code, boolean recovered, PositionState target, String reason) {
        this.code = code;
        this.recovered = recovered;
        this.target = target;
        this.reason = reason;
    }

    /** 构造「已恢复」结果 */
    public static UnownedLockRecoverResult recovered(String code, PositionState target) {
        return new UnownedLockRecoverResult(code, true, target, null);
    }

    /** 构造「跳过」结果，附跳过原因 */
    public static UnownedLockRecoverResult skip(String code, String reason) {
        return new UnownedLockRecoverResult(code, false, null, reason);
    }

    public String getCode() { return code; }

    /** true=已恢复，false=跳过 */
    public boolean isRecovered() { return recovered; }

    /** 恢复到的目标状态（跳过时为 null） */
    public PositionState getTarget() { return target; }

    /** 跳过原因（恢复成功时为 null） */
    public String getReason() { return reason; }

    @Override
    public String toString() {
        return recovered
                ? "recovered[" + code + " → " + target + "]"
                : "skip[" + code + ", " + reason + "]";
    }
}
