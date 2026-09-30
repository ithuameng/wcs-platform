package com.warehouse.wcs.plc.modbus;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CRC16/MODBUS 校验工具测试（Phase 4.1）。
 *
 * <p>覆盖协议文档 2.6 节全部验证数据：
 * <pre>
 *   02 03 01 90 00 01            → CRC 85 E8（低字节在前 E8 85）
 *   02 10 00 02 00 02 04 00 64 00 03 → CRC 7C EC（低字节在前 EC 7C）
 * </pre>
 */
class ModbusCrc16UtilTest {

    private static byte[] bytes(int... b) {
        byte[] out = new byte[b.length];
        for (int i = 0; i < b.length; i++) {
            out[i] = (byte) b[i];
        }
        return out;
    }

    private static String hex(byte[] data) {
        return ModbusFrameCodec.toHex(data);
    }

    @Test
    void calcCrc_readInventoryRequest_matchesDoc() {
        // 盘点触发帧：02 03 01 90 00 01 → CRC 85 E8
        byte[] body = bytes(0x02, 0x03, 0x01, 0x90, 0x00, 0x01);
        int crc = ModbusCrc16Util.calcCrc(body);
        // calcCrc 返回 16 位值 0xE885：低字节 0x85 在前 = 文档 "85 E8"
        assertThat(crc).isEqualTo(0xE885);
        assertThat((crc & 0xFF)).isEqualTo(0x85);
        assertThat((crc >> 8) & 0xFF).isEqualTo(0xE8);
    }

    @Test
    void calcCrc_writeAntennaConfig_matchesDoc() {
        // 写天线配置帧体：02 10 00 02 00 02 04 00 64 00 03 → CRC 7C EC
        byte[] body = bytes(0x02, 0x10, 0x00, 0x02, 0x00, 0x02, 0x04, 0x00, 0x64, 0x00, 0x03);
        int crc = ModbusCrc16Util.calcCrc(body);
        // calcCrc 返回 16 位值 0xEC7C：低字节 0x7C 在前 = 文档 "7C EC"
        assertThat(crc).isEqualTo(0xEC7C);
        assertThat((crc & 0xFF)).isEqualTo(0x7C);
        assertThat((crc >> 8) & 0xFF).isEqualTo(0xEC);
    }

    @Test
    void appendCrc_appendsLowByteThenHighByte() {
        byte[] body = bytes(0x02, 0x03, 0x01, 0x90, 0x00, 0x01);
        byte[] frame = ModbusCrc16Util.appendCrc(body);
        // appendCrc 低字节在前：02 03 01 90 00 01 85 E8（与文档一致）
        assertThat(hex(frame)).isEqualTo("02 03 01 90 00 01 85 E8");
    }

    @Test
    void verifyCrc_validFrame_passes() {
        byte[] frame = bytes(0x02, 0x03, 0x01, 0x90, 0x00, 0x01, 0x85, 0xE8);
        assertThat(ModbusCrc16Util.verifyCrc(frame)).isTrue();
    }

    @Test
    void verifyCrc_tamperedFrame_fails() {
        // 篡改数据字节（01 → 02），CRC 不再匹配
        byte[] frame = bytes(0x02, 0x03, 0x01, 0x90, 0x00, 0x02, 0x85, 0xE8);
        assertThat(ModbusCrc16Util.verifyCrc(frame)).isFalse();
    }

    @Test
    void verifyCrc_shortFrame_returnsFalse() {
        assertThat(ModbusCrc16Util.verifyCrc(null)).isFalse();
        assertThat(ModbusCrc16Util.verifyCrc(new byte[]{0x01, 0x02})).isFalse();
        assertThat(ModbusCrc16Util.verifyCrc(new byte[]{0x01, 0x02, 0x03})).isFalse();
    }

    @Test
    void appendAndVerify_roundTrip_anyData() {
        // 任意数据 appendCrc → verifyCrc 恒真（互转闭环）
        byte[] body = bytes(0x02, 0x06, 0x00, 0x02, 0x01, 0xF4);
        byte[] frame = ModbusCrc16Util.appendCrc(body);
        assertThat(ModbusCrc16Util.verifyCrc(frame)).isTrue();
        assertThat(frame).hasSize(body.length + 2);
    }
}
