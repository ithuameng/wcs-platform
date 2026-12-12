package com.warehouse.wcs.model;

/**
 * 异常单状态（P2-1）。
 *
 * <ul>
 *   <li>{@link #OPEN} — 待处置，任务停在 FAILED，直到人工选择处置动作</li>
 *   <li>{@link #RESOLVED} — 已处置（处置动作执行成功）</li>
 *   <li>{@link #CLOSED} — 已关闭（人工确认无需处置/重复单合并）</li>
 * </ul>
 */
public enum ExceptionStatus {

    /** 待处置 */
    OPEN("待处置"),

    /** 已处置 */
    RESOLVED("已处置"),

    /** 已关闭 */
    CLOSED("已关闭");

    private final String desc;

    ExceptionStatus(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }

    public boolean isOpen() {
        return this == OPEN;
    }

    /** 安全解析，空值/非法值兜底到 OPEN（最保守：不丢待办） */
    public static ExceptionStatus fromOrDefault(String value) {
        if (value != null) {
            for (ExceptionStatus s : values()) {
                if (s.name().equalsIgnoreCase(value.trim())) {
                    return s;
                }
            }
        }
        return OPEN;
    }
}
