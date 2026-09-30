package com.warehouse.wcs.plc.modbus;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

/**
 * 自定义 Modbus TCP 帧编解码器（RTU 帧格式 + TCP 传输，CRC16 校验）。
 *
 * <p>帧格式：<code>[设备地址(1B)][功能码(1B)][数据(nB)][CRC低(1B)][CRC高(1B)]</code>
 *
 * <p>支持功能码：
 * <ul>
 *   <li>0x03 读保持寄存器</li>
 *   <li>0x06 写单个寄存器</li>
 *   <li>0x10 (16) 写多个寄存器</li>
 * </ul>
 *
 * <p>注意：本类面向 RFID 读写器的自定义帧（RTU 风格 + TCP），
 * 与 iot-communication 库标准 MBAP 头的 Modbus TCP 不兼容。
 */
public final class ModbusFrameCodec {

    /** 读保持寄存器 */
    public static final int FC_READ_HOLDING_REGISTERS = 0x03;
    /** 写单个寄存器 */
    public static final int FC_WRITE_SINGLE_REGISTER = 0x06;
    /** 写多个寄存器 */
    public static final int FC_WRITE_MULTIPLE_REGISTERS = 0x10;

    /** 单次读寄存器数量上限（Modbus 协议 125） */
    public static final int MAX_READ_QUANTITY = 125;
    /** 单次写寄存器数量上限（Modbus 协议 123） */
    public static final int MAX_WRITE_QUANTITY = 123;

    private ModbusFrameCodec() {
    }

    // ==================== 编码（请求帧） ====================

    /**
     * 编码读保持寄存器请求帧。
     *
     * <pre>
     *   [设备地址][0x03][起始地址高][起始地址低][数量高][数量低][CRC低][CRC高]
     *   示例: 02 03 01 90 00 01 85 E8
     * </pre>
     *
     * @param unitId    设备地址
     * @param startAddr 起始寄存器地址（0~0xFFFF）
     * @param quantity  读取数量（1~125）
     */
    public static byte[] encodeReadRequest(int unitId, int startAddr, int quantity) {
        checkRange("unitId", unitId, 0, 0xFF);
        checkRange("startAddr", startAddr, 0, 0xFFFF);
        checkRange("quantity", quantity, 1, MAX_READ_QUANTITY);
        byte[] body = new byte[]{
                (byte) unitId,
                (byte) FC_READ_HOLDING_REGISTERS,
                (byte) (startAddr >> 8),
                (byte) startAddr,
                (byte) (quantity >> 8),
                (byte) quantity
        };
        return ModbusCrc16Util.appendCrc(body);
    }

    /**
     * 编码写单个寄存器请求帧。
     *
     * <pre>
     *   [设备地址][0x06][地址高][地址低][值高][值低][CRC低][CRC高]
     * </pre>
     *
     * @param unitId 设备地址
     * @param addr   寄存器地址
     * @param value  写入值（0~0xFFFF）
     */
    public static byte[] encodeWriteSingleRequest(int unitId, int addr, int value) {
        checkRange("unitId", unitId, 0, 0xFF);
        checkRange("addr", addr, 0, 0xFFFF);
        checkRange("value", value, 0, 0xFFFF);
        byte[] body = new byte[]{
                (byte) unitId,
                (byte) FC_WRITE_SINGLE_REGISTER,
                (byte) (addr >> 8),
                (byte) addr,
                (byte) (value >> 8),
                (byte) value
        };
        return ModbusCrc16Util.appendCrc(body);
    }

    /**
     * 编码写多个寄存器请求帧。
     *
     * <pre>
     *   [设备地址][0x10][起始地址高][起始地址低][数量高][数量低][字节数][数据...][CRC低][CRC高]
     *   示例: 02 10 00 02 00 02 04 00 64 00 03 7C EC
     * </pre>
     *
     * @param unitId    设备地址
     * @param startAddr 起始寄存器地址
     * @param values    待写入的寄存器值数组（1~123 个，每个 0~0xFFFF）
     */
    public static byte[] encodeWriteMultipleRequest(int unitId, int startAddr, int[] values) {
        checkRange("unitId", unitId, 0, 0xFF);
        checkRange("startAddr", startAddr, 0, 0xFFFF);
        if (values == null || values.length == 0) {
            throw new IllegalArgumentException("写入寄存器值不能为空");
        }
        checkRange("values.length", values.length, 1, MAX_WRITE_QUANTITY);
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(unitId & 0xFF);
        body.write(FC_WRITE_MULTIPLE_REGISTERS);
        body.write((startAddr >> 8) & 0xFF);
        body.write(startAddr & 0xFF);
        body.write((values.length >> 8) & 0xFF);
        body.write(values.length & 0xFF);
        body.write((values.length * 2) & 0xFF); // 字节数
        for (int v : values) {
            checkRange("value", v, 0, 0xFFFF);
            body.write((v >> 8) & 0xFF);
            body.write(v & 0xFF);
        }
        return ModbusCrc16Util.appendCrc(body.toByteArray());
    }

    // ==================== 解码（响应帧） ====================

    /**
     * 解码读保持寄存器响应帧。
     *
     * <pre>
     *   [设备地址][0x03][字节数][数据(字节数)][CRC低][CRC高]
     *   示例: 02 03 02 00 38 FD 96 → 数据 00 38
     * </pre>
     *
     * @param frame      完整响应帧（含 CRC）
     * @param expectUnitId 期望的设备地址（用于校验）
     * @return 寄存器原始数据字节数组（不含设备地址/功能码/CRC）；数量=字节数
     * @throws IllegalArgumentException 帧格式错误 / CRC 校验失败 / 设备地址不匹配 / 异常响应
     */
    public static byte[] decodeReadResponse(byte[] frame, int expectUnitId) {
        requireFrame(frame, "读保持寄存器响应");
        if (frame.length < 5) {
            throw new IllegalArgumentException("读响应帧过短: " + toHex(frame));
        }
        int unitId = frame[0] & 0xFF;
        int func = frame[1] & 0xFF;
        if (func == (FC_READ_HOLDING_REGISTERS | 0x80)) {
            throw new IllegalArgumentException("Modbus 异常响应, 异常码=" + (frame[2] & 0xFF));
        }
        if (func != FC_READ_HOLDING_REGISTERS) {
            throw new IllegalArgumentException("响应功能码不匹配, 期望0x03, 实际0x" + Integer.toHexString(func));
        }
        if (unitId != expectUnitId) {
            throw new IllegalArgumentException("响应设备地址不匹配, 期望0x" + toHex2(expectUnitId) + ", 实际0x" + toHex2(unitId));
        }
        if (!ModbusCrc16Util.verifyCrc(frame)) {
            throw new IllegalArgumentException("CRC 校验失败: " + toHex(frame));
        }
        int byteCount = frame[2] & 0xFF;
        if (frame.length != 3 + byteCount + 2) {
            throw new IllegalArgumentException("读响应帧长度不匹配, 期望" + (3 + byteCount + 2) + ", 实际" + frame.length);
        }
        return Arrays.copyOfRange(frame, 3, 3 + byteCount);
    }

    /**
     * 校验写单个寄存器响应帧（回显帧）。
     *
     * <pre>
     *   [设备地址][0x06][地址高][地址低][值高][值低][CRC低][CRC高]
     * </pre>
     *
     * @param frame          完整响应帧
     * @param expectUnitId   期望的设备地址
     * @param expectAddr     期望回显的寄存器地址
     * @param expectValue    期望回显的值
     */
    public static void verifyWriteSingleResponse(byte[] frame, int expectUnitId, int expectAddr, int expectValue) {
        requireFrame(frame, "写单寄存器响应");
        if (frame.length != 8) {
            throw new IllegalArgumentException("写单寄存器响应帧长度应为8, 实际" + frame.length + ": " + toHex(frame));
        }
        checkFuncAndUnit(frame, FC_WRITE_SINGLE_REGISTER, expectUnitId);
        if (!ModbusCrc16Util.verifyCrc(frame)) {
            throw new IllegalArgumentException("CRC 校验失败: " + toHex(frame));
        }
        int addr = ((frame[2] & 0xFF) << 8) | (frame[3] & 0xFF);
        int value = ((frame[4] & 0xFF) << 8) | (frame[5] & 0xFF);
        if (addr != expectAddr || value != expectValue) {
            throw new IllegalArgumentException("写单寄存器回显不匹配: addr=" + toHex2(addr) + "/" + toHex2(expectAddr)
                    + ", value=" + toHex2(value) + "/" + toHex2(expectValue));
        }
    }

    /**
     * 校验写多个寄存器响应帧（回显帧）。
     *
     * <pre>
     *   [设备地址][0x10][起始地址高][起始地址低][数量高][数量低][CRC低][CRC高]
     * </pre>
     *
     * @param frame        完整响应帧
     * @param expectUnitId 期望的设备地址
     * @param expectAddr   期望回显的起始地址
     * @param expectCount  期望回显的寄存器数量
     */
    public static void verifyWriteMultipleResponse(byte[] frame, int expectUnitId, int expectAddr, int expectCount) {
        requireFrame(frame, "写多寄存器响应");
        if (frame.length != 8) {
            throw new IllegalArgumentException("写多寄存器响应帧长度应为8, 实际" + frame.length + ": " + toHex(frame));
        }
        checkFuncAndUnit(frame, FC_WRITE_MULTIPLE_REGISTERS, expectUnitId);
        if (!ModbusCrc16Util.verifyCrc(frame)) {
            throw new IllegalArgumentException("CRC 校验失败: " + toHex(frame));
        }
        int addr = ((frame[2] & 0xFF) << 8) | (frame[3] & 0xFF);
        int count = ((frame[4] & 0xFF) << 8) | (frame[5] & 0xFF);
        if (addr != expectAddr || count != expectCount) {
            throw new IllegalArgumentException("写多寄存器回显不匹配: addr=" + toHex2(addr) + "/" + toHex2(expectAddr)
                    + ", count=" + count + "/" + expectCount);
        }
    }

    // ==================== 辅助 ====================

    /**
     * 将读响应数据字节转为寄存器值数组（每 2 字节一个大端 16 位值）。
     */
    public static int[] toRegisterValues(byte[] data) {
        if (data == null || data.length % 2 != 0) {
            throw new IllegalArgumentException("数据字节数应为偶数: " + (data == null ? "null" : data.length));
        }
        int[] values = new int[data.length / 2];
        for (int i = 0; i < values.length; i++) {
            values[i] = ((data[i * 2] & 0xFF) << 8) | (data[i * 2 + 1] & 0xFF);
        }
        return values;
    }

    private static void checkFuncAndUnit(byte[] frame, int expectFunc, int expectUnitId) {
        int unitId = frame[0] & 0xFF;
        int func = frame[1] & 0xFF;
        if (func == (expectFunc | 0x80)) {
            throw new IllegalArgumentException("Modbus 异常响应, 异常码=" + (frame[2] & 0xFF));
        }
        if (func != expectFunc) {
            throw new IllegalArgumentException("响应功能码不匹配, 期望0x" + Integer.toHexString(expectFunc)
                    + ", 实际0x" + Integer.toHexString(func));
        }
        if (unitId != expectUnitId) {
            throw new IllegalArgumentException("响应设备地址不匹配, 期望0x" + toHex2(expectUnitId) + ", 实际0x" + toHex2(unitId));
        }
    }

    private static void requireFrame(byte[] frame, String name) {
        if (frame == null || frame.length < 5) {
            throw new IllegalArgumentException(name + "帧无效: " + (frame == null ? "null" : toHex(frame)));
        }
    }

    private static void checkRange(String name, int value, int min, int max) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(name + "超出范围 [" + min + "," + max + "]: " + value);
        }
    }

    private static String toHex2(int v) {
        return String.format("%02X", v & 0xFF);
    }

    /** 字节数组转十六进制字符串（空格分隔，便于日志/测试断言） */
    public static String toHex(byte[] data) {
        if (data == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(data.length * 3);
        for (int i = 0; i < data.length; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(String.format("%02X", data[i] & 0xFF));
        }
        return sb.toString();
    }
}
