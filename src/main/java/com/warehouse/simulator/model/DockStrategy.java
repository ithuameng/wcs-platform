package com.warehouse.simulator.model;

/**
 * 接驳位策略枚举
 * <p>
 * 替代原先分散在代码中的裸字符串 "NORMAL"/"SKIP"/"NO_DOCK"。
 * <ul>
 *   <li>{@link #NORMAL}  — 正常使用接驳位（潜伏+搬运两段式调度）</li>
 *   <li>{@link #SKIP}    — 有接驳位但跳过（搬运AGV直达，如全域直运场景）</li>
 *   <li>{@link #NO_DOCK} — 无接驳位（仅潜伏AGV顶升搬运直达存储区）</li>
 * </ul>
 */
public enum DockStrategy {

    /** 正常使用接驳位：潜伏AGV + 搬运AGV 两段式调度 */
    NORMAL,

    /** 跳过接驳位：搬运AGV 直接从缓存区到存储区 */
    SKIP,

    /** 无接驳位：仅潜伏AGV 顶升搬运直达存储区 */
    NO_DOCK;

    /**
     * 从字符串解析（兼容旧数据，大小写不敏感）
     */
    public static DockStrategy from(String value) {
        if (value == null || value.isEmpty()) {
            return NORMAL;
        }
        for (DockStrategy ds : values()) {
            if (ds.name().equalsIgnoreCase(value)) {
                return ds;
            }
        }
        throw new IllegalArgumentException("未知的接驳位策略: " + value + "，合法值: NORMAL / SKIP / NO_DOCK");
    }

    /**
     * 安全解析，非法值兜底到 NORMAL
     */
    public static DockStrategy fromOrDefault(String value) {
        try {
            return from(value);
        } catch (IllegalArgumentException e) {
            return NORMAL;
        }
    }

    /** 是否跳过接驳位（SKIP 或 NO_DOCK） */
    public boolean isSkipDock() {
        return this == SKIP;
    }

    /** 是否无接驳位 */
    public boolean isNoDock() {
        return this == NO_DOCK;
    }

    /** 是否正常使用接驳位 */
    public boolean isNormalDock() {
        return this == NORMAL;
    }
}
