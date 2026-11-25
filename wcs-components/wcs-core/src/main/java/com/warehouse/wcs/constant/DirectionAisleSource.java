package com.warehouse.wcs.constant;

/**
 * 蓄单池入池时巷道推断来源
 */
public enum DirectionAisleSource {
    /** 从起点推断 */
    FROM,
    /** 从终点推断 */
    TO,
    /** 不参与蓄单池巷道编排 */
    NONE;

    public static DirectionAisleSource fromOrDefault(String value) {
        if (value == null || value.trim().isEmpty()) {
            return NONE;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return NONE;
        }
    }
}
