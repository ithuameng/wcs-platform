package com.warehouse.wcs.model;

/**
 * 补偿落点（故障货物去向）
 *
 * <ul>
 *   <li>{@link #ORIGIN} — 退回原货位（失败步骤的 from 位），事务闭环，WMS 账实不变</li>
 *   <li>{@link #ABNORMAL_AREA} — 送异常区，货物位置发生变化，回传 WMS 必须携带最终货位</li>
 *   <li>{@link #HOLD} — 原地不动，仅标记待人工处理（不下发任何搬运）</li>
 * </ul>
 */
public enum CompensationTarget {

    /** 退回原货位 */
    ORIGIN("退回原货位"),

    /** 送异常区 */
    ABNORMAL_AREA("送异常区"),

    /** 原地不动（等人工） */
    HOLD("原地待处理");

    private final String desc;

    CompensationTarget(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }

    /** 是否需要下发搬运（HOLD 不需要） */
    public boolean requiresMove() {
        return this != HOLD;
    }

    /** 是否改变了货物位置（影响对外回传的最终货位） */
    public boolean changesPosition() {
        return this == ABNORMAL_AREA;
    }

    /** 安全解析，空值/非法值兜底到 ORIGIN（最保守：把货放回原处） */
    public static CompensationTarget fromOrDefault(String value) {
        if (value != null) {
            for (CompensationTarget t : values()) {
                if (t.name().equalsIgnoreCase(value.trim())) {
                    return t;
                }
            }
        }
        return ORIGIN;
    }
}
