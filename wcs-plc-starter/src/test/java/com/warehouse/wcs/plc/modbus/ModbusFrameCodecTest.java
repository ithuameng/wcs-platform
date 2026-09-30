package com.warehouse.wcs.plc.modbus;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 自定义 Modbus 帧编解码测试（Phase 4.2）。
 *
 * <p>覆盖协议文档 2.6 节示例帧 + 读写互转 + 异常帧兜底：
 * <pre>
 *   读请求:  02 03 01 90 00 01 85 E8
 *   读响应:  02 03 02 00 38 FD 96        → 数据 00 38 → 寄存器 [56]
 *   写多:    02 10 00 02 00 02 04 00 64 00 03 7C EC
 * </pre>
 */
class ModbusFrameCodecTest {

    private static byte[] bytes(int... b) {
        byte[] out = new byte[b.length];
        for (int i = 0; i < b.length; i++) {
            out[i] = (byte) b[i];
        }
        return out;
    }

    // ==================== 编码（请求帧） ====================

    @Test
    void encodeReadRequest_inventoryTrigger_matchesDoc() {
        byte[] frame = ModbusFrameCodec.encodeReadRequest(0x02, 0x0190, 1);
        assertThat(ModbusFrameCodec.toHex(frame)).isEqualTo("02 03 01 90 00 01 85 E8");
    }

    @Test
    void encodeWriteSingleRequest_producesValidFrame() {
        byte[] frame = ModbusFrameCodec.encodeWriteSingleRequest(0x02, 0x0002, 500);
        assertThat(frame).hasSize(8);
        assertThat(ModbusFrameCodec.toHex(frame)).startsWith("02 06 00 02 01 F4");
        assertThat(ModbusCrc16Util.verifyCrc(frame)).isTrue();
    }

    @Test
    void encodeWriteMultipleRequest_antennaConfig_matchesDoc() {
        int[] values = {100, 3};
        byte[] frame = ModbusFrameCodec.encodeWriteMultipleRequest(0x02, 0x0002, values);
        assertThat(ModbusFrameCodec.toHex(frame)).isEqualTo("02 10 00 02 00 02 04 00 64 00 03 7C EC");
    }

    // ==================== 解码（响应帧） ====================

    @Test
    void decodeReadResponse_inventoryResult_parsesRegisters() {
        // 盘点响应：02 03 02 00 38 FD 96 → 数据 00 38 → 寄存器 [56]
        byte[] frame = bytes(0x02, 0x03, 0x02, 0x00, 0x38, 0xFD, 0x96);
        byte[] data = ModbusFrameCodec.decodeReadResponse(frame, 0x02);
        assertThat(ModbusFrameCodec.toHex(data)).isEqualTo("00 38");
        assertThat(ModbusFrameCodec.toRegisterValues(data)).containsExactly(0x0038);
    }

    @Test
    void decodeReadResponse_largeTagStream() {
        // 56 字节标签流：帧 = [02][03][0x38][56B][CRC低][CRC高]
        byte[] tag = new byte[56];
        for (int i = 0; i < tag.length; i++) {
            tag[i] = (byte) (i + 1);
        }
        byte[] body = new byte[3 + tag.length];
        body[0] = 0x02;
        body[1] = 0x03;
        body[2] = 56;
        System.arraycopy(tag, 0, body, 3, tag.length);
        byte[] frame = ModbusCrc16Util.appendCrc(body);
        byte[] data = ModbusFrameCodec.decodeReadResponse(frame, 0x02);
        assertThat(data).hasSize(56);
        assertThat(data[0]).isEqualTo((byte) 1);
        assertThat(data[55]).isEqualTo((byte) 56);
    }

    @Test
    void verifyWriteSingleResponse_echoFrame_passes() {
        byte[] frame = ModbusCrc16Util.appendCrc(bytes(0x02, 0x06, 0x00, 0x02, 0x01, 0xF4));
        ModbusFrameCodec.verifyWriteSingleResponse(frame, 0x02, 0x0002, 500);
    }

    @Test
    void verifyWriteMultipleResponse_echoFrame_passes() {
        byte[] frame = ModbusCrc16Util.appendCrc(bytes(0x02, 0x10, 0x00, 0x02, 0x00, 0x02));
        ModbusFrameCodec.verifyWriteMultipleResponse(frame, 0x02, 0x0002, 2);
    }

    // ==================== 异常与边界 ====================

    @Test
    void decodeReadResponse_tamperedCrc_throws() {
        byte[] frame = bytes(0x02, 0x03, 0x02, 0x00, 0x39, 0xFD, 0x96);
        assertThatThrownBy(() -> ModbusFrameCodec.decodeReadResponse(frame, 0x02))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("CRC");
    }

    @Test
    void decodeReadResponse_wrongUnitId_throws() {
        byte[] frame = ModbusCrc16Util.appendCrc(bytes(0x03, 0x03, 0x02, 0x00, 0x38));
        assertThatThrownBy(() -> ModbusFrameCodec.decodeReadResponse(frame, 0x02))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("设备地址不匹配");
    }

    @Test
    void decodeReadResponse_exceptionCode_throws() {
        // 异常响应：02 83 02（异常码 02=非法数据地址）+ CRC
        byte[] frame = ModbusCrc16Util.appendCrc(bytes(0x02, 0x83, 0x02));
        assertThatThrownBy(() -> ModbusFrameCodec.decodeReadResponse(frame, 0x02))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("异常响应");
    }

    @Test
    void decodeReadResponse_shortFrame_throws() {
        assertThatThrownBy(() -> ModbusFrameCodec.decodeReadResponse(bytes(0x02, 0x03), 0x02))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ModbusFrameCodec.decodeReadResponse(null, 0x02))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void verifyWriteSingleResponse_mismatchedEcho_throws() {
        // 回显值 500 但期望 501 → 抛异常
        byte[] frame = ModbusCrc16Util.appendCrc(bytes(0x02, 0x06, 0x00, 0x02, 0x01, 0xF4));
        assertThatThrownBy(() -> ModbusFrameCodec.verifyWriteSingleResponse(frame, 0x02, 0x0002, 501))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("回显不匹配");
    }

    // ==================== 参数范围 ====================

    @Test
    void encode_quantityOutOfRange_throws() {
        assertThatThrownBy(() -> ModbusFrameCodec.encodeReadRequest(0x02, 0x0190, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ModbusFrameCodec.encodeReadRequest(0x02, 0x0190, 126))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ModbusFrameCodec.encodeWriteMultipleRequest(0x02, 0x0002, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void toRegisterValues_oddBytes_throws() {
        assertThatThrownBy(() -> ModbusFrameCodec.toRegisterValues(new byte[]{0x01}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void toRegisterValues_bigEndian_conversion() {
        int[] values = ModbusFrameCodec.toRegisterValues(bytes(0x12, 0x34, 0xAB, (byte) 0xCD));
        assertThat(values).containsExactly(0x1234, 0xABCD);
    }

    @Test
    void toHex_formatsSpaceSeparated() {
        assertThat(ModbusFrameCodec.toHex(bytes(0x02, 0x03, 0x01, 0x90)))
                .isEqualTo("02 03 01 90");
        assertThat(ModbusFrameCodec.toHex(null)).isEqualTo("null");
        assertThat(ModbusFrameCodec.toHex(Arrays.copyOf(bytes(0x01), 0))).isEmpty();
    }
}
