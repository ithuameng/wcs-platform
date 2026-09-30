package com.warehouse.wcs.plc.rfid;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 标签字节流解析器测试（Phase 4.4）。
 *
 * <p>使用协议文档 2.6 节示例双标签数据（每标签 26B = 25B 结构 + 1B padding）：
 * <pre>
 *   标签1: 01 03 D9 0E 26 12 05 00 CD 00 CE 0C E2 00 41 45 31 16 00 62 20 70 3F 57 00 00
 *   标签2: 01 03 CA 0E 26 12 05 04 AA 04 AD 0C E2 00 41 45 31 16 00 68 20 70 3F 3F 00 00
 * </pre>
 */
class TagDataParserTest {

    private static byte[] bytes(int... b) {
        byte[] out = new byte[b.length];
        for (int i = 0; i < b.length; i++) {
            out[i] = (byte) b[i];
        }
        return out;
    }

    private static byte[] docTag1() {
        return bytes(0x01, 0x03, 0xD9, 0x0E, 0x26, 0x12, 0x05, 0x00, 0xCD, 0x00, 0xCE,
                0x0C, 0xE2, 0x00, 0x41, 0x45, 0x31, 0x16, 0x00, 0x62, 0x20, 0x70, 0x3F, 0x57,
                0x00, 0x00);
    }

    private static byte[] docTag2() {
        return bytes(0x01, 0x03, 0xCA, 0x0E, 0x26, 0x12, 0x05, 0x04, 0xAA, 0x04, 0xAD,
                0x0C, 0xE2, 0x00, 0x41, 0x45, 0x31, 0x16, 0x00, 0x68, 0x20, 0x70, 0x3F, 0x3F,
                0x00, 0x00);
    }

    private static byte[] concat(byte[]... parts) {
        int total = 0;
        for (byte[] p : parts) {
            total += p.length;
        }
        byte[] out = new byte[total];
        int pos = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, pos, p.length);
            pos += p.length;
        }
        return out;
    }

    // ==================== 文档示例解析 ====================

    @Test
    void parse_docSample_twoTags_parsesFields() {
        List<TagData> tags = TagDataParser.parse(concat(docTag1(), docTag2()), 2);
        assertThat(tags).hasSize(2);

        TagData t1 = tags.get(0);
        assertThat(t1.getReadCount()).isEqualTo(1);
        assertThat(t1.getAntennaId()).isEqualTo(3);
        // 0xD9 = 217 → 有符号 -39 dBm
        assertThat(t1.getRssi()).isEqualTo(-39);
        assertThat(t1.getFrequencyHex()).isEqualTo("0E2612");
        assertThat(t1.getProtocol()).isEqualTo(5);
        assertThat(t1.getEpcHex()).isEqualTo("E20041453116006220703F57");
        assertThat(t1.getBankData()).isEmpty();

        TagData t2 = tags.get(1);
        assertThat(t2.getReadCount()).isEqualTo(1);
        assertThat(t2.getAntennaId()).isEqualTo(3);
        // 0xCA = 202 → 有符号 -54 dBm
        assertThat(t2.getRssi()).isEqualTo(-54);
        assertThat(t2.getEpcHex()).isEqualTo("E20041453116006820703F3F");
    }

    @Test
    void parse_singleTag25B_noPadding() {
        byte[] noPadding = Arrays.copyOf(docTag1(), 25);
        List<TagData> tags = TagDataParser.parse(noPadding, 1);
        assertThat(tags).hasSize(1);
        assertThat(tags.get(0).getEpcHex()).isEqualTo("E20041453116006220703F57");
    }

    @Test
    void parse_withBankData_consumesTwoBytesPerByte() {
        // 头11 + EPC长度1 + EPC 4B + bank长度1 + bank 2B(占4B) + padding 1B = 22B
        byte[] tag = bytes(
                0x01, 0x02, (byte) 0xC8, 0x0E, 0x26, 0x12, 0x05, 0x00, 0x00, 0x00, 0x00,
                0x04, 0x11, 0x22, 0x33, 0x44,
                0x02, (byte) 0xAA, 0x00, (byte) 0xBB, 0x00,
                0x00);
        List<TagData> tags = TagDataParser.parse(tag, 1);
        assertThat(tags).hasSize(1);
        TagData t = tags.get(0);
        assertThat(t.getEpcHex()).isEqualTo("11223344");
        // bank 2 字节（协议按 2 字节/字节存储，原始区含 0x00 填充）
        assertThat(t.getBankData()).containsExactly((byte) 0xAA, (byte) 0x00, (byte) 0xBB, (byte) 0x00);
    }

    // ==================== 流式与容错 ====================

    @Test
    void parse_streamMode_tagCountUnknown() {
        List<TagData> tags = TagDataParser.parse(concat(docTag1(), docTag2()), -1);
        assertThat(tags).hasSize(2);
    }

    @Test
    void parse_truncatedHeader_returnsEmpty() {
        // 头 11 + EPC 长度字段都没给全 → 无法解析任何标签
        byte[] truncated = Arrays.copyOf(docTag1(), 11);
        assertThat(TagDataParser.parse(truncated, 1)).isEmpty();
    }

    @Test
    void parse_truncatedEpc_skipsBrokenTag() {
        // EPC 长度声明 12 但只有 5 字节 → 跳过该标签，不抛异常
        byte[] broken = bytes(
                0x01, 0x03, 0xD9, 0x0E, 0x26, 0x12, 0x05, 0x00, 0xCD, 0x00, 0xCE,
                0x0C, 0xE2, 0x00, 0x41, 0x45);
        List<TagData> tags = TagDataParser.parse(broken, 1);
        assertThat(tags).isEmpty();
    }

    @Test
    void parse_emptyOrNull_returnsEmpty() {
        assertThat(TagDataParser.parse(null, 1)).isEmpty();
        assertThat(TagDataParser.parse(new byte[0], 1)).isEmpty();
    }

    @Test
    void parse_tagCountLimitsResult() {
        // 流里有 2 个标签但 tagCount=1 → 只返回 1 个
        List<TagData> tags = TagDataParser.parse(concat(docTag1(), docTag2()), 1);
        assertThat(tags).hasSize(1);
        assertThat(tags.get(0).getEpcHex()).isEqualTo("E20041453116006220703F57");
    }
}
