package com.warehouse.wcs.plc.modbus;

import java.util.Arrays;

/**
 * CRC16/MODBUS 校验工具类（自定义 Modbus TCP 帧格式专用）。
 *
 * <p>本模块的 RFID 读写器使用「RTU 帧 + TCP 传输」的混合模式，
 * 帧格式为：<code>[设备地址(1B)][功能码(1B)][数据(nB)][CRC低(1B)][CRC高(1B)]</code>。
 * CRC 校验范围从设备地址到数据结束，不含 CRC 本身。
 *
 * <p>CRC16/MODBUS 参数：多项式 0x8005（逆向校验用 0xA001），初始值 0xFFFF，输出低位在前高位在后。
 *
 * <p>验证数据（来自协议文档）：
 * <pre>
 *   02 03 01 90 00 01        → CRC = 85 E8
 *   02 10 00 02 00 02 04 00 64 00 03 → CRC = 7C EC
 * </pre>
 */
public final class ModbusCrc16Util {

    /** 逆向校验多项式：0x8005 按位反转后为 0xA001 */
    private static final int POLYNOMIAL = 0xA001;

    private ModbusCrc16Util() {
    }

    /**
     * 计算 CRC16/MODBUS 校验值（返回 16 位 int，低字节在前、高字节在后）。
     *
     * @param data 待校验数据（不含 CRC 部分）
     * @return 16 位 CRC 值
     */
    public static int calcCrc(byte[] data) {
        int crc = 0xFFFF;
        for (byte b : data) {
            crc ^= (b & 0xFF);
            for (int i = 0; i < 8; i++) {
                if ((crc & 0x0001) != 0) {
                    crc = (crc >>> 1) ^ POLYNOMIAL;
                } else {
                    crc = crc >>> 1;
                }
            }
        }
        return crc & 0xFFFF;
    }

    /**
     * 在数据末尾追加 CRC 低字节 + 高字节，返回完整帧。
     *
     * @param data 帧体（不含 CRC）
     * @return data + [CRC低] + [CRC高]
     */
    public static byte[] appendCrc(byte[] data) {
        int crc = calcCrc(data);
        byte[] result = Arrays.copyOf(data, data.length + 2);
        result[data.length] = (byte) (crc & 0xFF);         // CRC 低字节
        result[data.length + 1] = (byte) ((crc >> 8) & 0xFF); // CRC 高字节
        return result;
    }

    /**
     * 校验一帧数据（帧尾 2 字节为 CRC）。
     *
     * @param frame 含 CRC 的完整帧
     * @return true 校验通过
     */
    public static boolean verifyCrc(byte[] frame) {
        if (frame == null || frame.length < 4) {
            return false;
        }
        int crc = calcCrc(Arrays.copyOf(frame, frame.length - 2));
        int expected = (frame[frame.length - 2] & 0xFF) | ((frame[frame.length - 1] & 0xFF) << 8);
        return crc == expected;
    }
}
