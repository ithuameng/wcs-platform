package com.warehouse.simulator.constant;

/**
 * 任务类型枚举 — 替代散落在各处的 "入库"/"出库"/"移库" 硬编码字符串。
 */
public enum TaskType {
    INBOUND("入库", "INBOUND"),
    OUTBOUND("出库", "OUTBOUND"),
    MOVE("移库", "MOVE");

    private final String displayName;
    private final String poolCode;

    TaskType(String displayName, String poolCode) {
        this.displayName = displayName;
        this.poolCode = poolCode;
    }

    public String getDisplayName() {
        return displayName;
    }

    /** 蓄单池编码 */
    public String getPoolCode() {
        return poolCode;
    }

    /** 根据中文名查找，未匹配返回 null */
    public static TaskType fromDisplayName(String displayName) {
        for (TaskType t : values()) {
            if (t.displayName.equals(displayName)) {
                return t;
            }
        }
        return null;
    }

    /** 根据蓄单池编码查找 */
    public static TaskType fromPoolCode(String poolCode) {
        for (TaskType t : values()) {
            if (t.poolCode.equalsIgnoreCase(poolCode)) {
                return t;
            }
        }
        return null;
    }
}
