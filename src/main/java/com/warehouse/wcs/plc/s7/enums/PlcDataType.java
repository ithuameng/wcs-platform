package com.warehouse.wcs.plc.s7.enums;

/**
 * PLC 数据类型枚举
 *
 * 与 iot-communication 的 S7PLC 读写方法一一对应：
 *   BOOL  → readBoolean / writeBoolean
 *   INT   → readInt16  / writeInt16   (有符号 16 位)
 *   UINT  → readUInt16 / writeUInt16  (无符号 16 位)
 *   DINT  → readInt32  / writeInt32   (有符号 32 位)
 *   UDINT → readUInt32 / writeUInt32  (无符号 32 位)
 *   REAL  → readFloat32/ writeFloat32 (32 位浮点)
 *   LREAL → readFloat64/ writeFloat64 (64 位浮点)
 *   BYTE  → readByte   / writeByte
 *   STRING→ readString / writeString
 */
public enum PlcDataType {
    BOOL,
    INT,
    UINT,
    DINT,
    UDINT,
    REAL,
    LREAL,
    BYTE,
    STRING;

    public static PlcDataType of(String s) {
        if (s == null || s.trim().isEmpty()) {
            throw new IllegalArgumentException("数据类型不能为空");
        }
        return valueOf(s.trim().toUpperCase());
    }
}
