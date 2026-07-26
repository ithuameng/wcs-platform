package com.warehouse.wcs.plc.enums;

/**
 * 变量读写方向
 */
public enum PlcReadWrite {
    READ,
    WRITE,
    READ_WRITE;

    public static PlcReadWrite of(String s) {
        if (s == null || s.trim().isEmpty()) {
            return READ;
        }
        return valueOf(s.trim().toUpperCase());
    }
}
