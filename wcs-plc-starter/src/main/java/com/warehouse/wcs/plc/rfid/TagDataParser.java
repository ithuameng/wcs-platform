package com.warehouse.wcs.plc.rfid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * RFID 标签字节流解析器。
 *
 * <p>解析协议文档 2.5 节的标签格式：
 * <pre>
 *   [读次数(1B)][天线ID(1B)][RSSI(1B)][频率(3B)][协议(1B)][保留(4B)][EPC长度(1B)][EPC(nB)][bank长度(1B)][bank数据(nB*2)]
 * </pre>
 *
 * <p>lenient 策略（协议原文两处待确认，避免真实设备差异导致整批解析失败）：
 * <ul>
 *   <li>bank 数据默认按「每字节占 2 字节」读取；若剩余字节不足，回退为 1 字节/字节</li>
 *   <li>每个标签解析完后，若仍有剩余字节则按 1 字节 padding 消耗（文档示例标签 25B 结构 + 1B padding）</li>
 *   <li>字节流被截断时跳过残缺标签，不抛异常</li>
 * </ul>
 */
public final class TagDataParser {

    private static final Logger log = LoggerFactory.getLogger(TagDataParser.class);

    /**
     * 固定头长度：读次数1 + 天线1 + RSSI1 + 频率3 + 协议1 + 保留4 = 11 字节。
     * EPC 长度字段紧随其后（第 12 字节，index 11），由文档示例反推确认。
     */
    private static final int FIXED_HEADER_LEN = 11;

    private TagDataParser() {
    }

    /**
     * 解析标签字节流。
     *
     * @param data     完整标签数据区字节流（不含 0x0200/0x0201 头寄存器）
     * @param tagCount 期望的标签个数（来自 0x0200）；&le;0 时按流式解析全部
     * @return 解析出的标签列表
     */
    public static List<TagData> parse(byte[] data, int tagCount) {
        List<TagData> tags = new ArrayList<>();
        if (data == null || data.length == 0) {
            return tags;
        }
        int offset = 0;
        int expected = tagCount > 0 ? tagCount : Integer.MAX_VALUE;
        while (offset < data.length && tags.size() < expected) {
            int consumed = parseOne(data, offset, tags);
            if (consumed <= 0) {
                // 无法解析更多（头部不足或结构异常），跳过剩余
                log.warn("RFID 标签解析到偏移 {} 停止，剩余 {} 字节无法解析", offset, data.length - offset);
                break;
            }
            offset += consumed;
        }
        return tags;
    }

    /**
     * 从 offset 解析单个标签，返回消耗的字节数（&le;0 表示解析失败）。
     */
    private static int parseOne(byte[] data, int offset, List<TagData> out) {
        int remaining = data.length - offset;
        if (remaining < FIXED_HEADER_LEN + 1) {
            return -1; // 连固定头 + EPC 长度字段都不够
        }
        int pos = offset;

        // 固定头 11 字节
        int readCount = data[pos] & 0xFF;
        int antennaId = data[pos + 1] & 0xFF;
        int rssi = (byte) data[pos + 2]; // RSSI 为有符号 dBm（补码，如 0xBD = -67）
        byte[] frequency = new byte[]{data[pos + 3], data[pos + 4], data[pos + 5]};
        int protocol = data[pos + 6] & 0xFF;
        byte[] reserved = new byte[]{data[pos + 7], data[pos + 8], data[pos + 9], data[pos + 10]};
        pos += FIXED_HEADER_LEN;

        // EPC 长度
        int epcLen = data[pos] & 0xFF;
        pos += 1;
        if (pos + epcLen > data.length) {
            log.warn("RFID 标签 EPC 长度 {} 超出剩余 {} 字节，标签截断", epcLen, data.length - pos);
            return -1;
        }
        byte[] epc = new byte[epcLen];
        System.arraycopy(data, pos, epc, 0, epcLen);
        pos += epcLen;

        // bank 长度（可能没有该字段了）
        if (pos >= data.length) {
            // 无 bank 字段，按无 bank 数据收尾（不消耗 padding）
            out.add(new TagData(readCount, antennaId, rssi, frequency, protocol, reserved, epc, new byte[0]));
            return consumeWithPadding(data, offset, pos);
        }
        int bankLen = data[pos] & 0xFF;
        pos += 1;

        // bank 数据：默认每字节占 2 字节，越界回退 1 字节/字节
        int bankBytes = bankLen * 2;
        if (pos + bankBytes > data.length) {
            bankBytes = bankLen;
        }
        if (pos + bankBytes > data.length) {
            bankBytes = data.length - pos; // 尽力截取
        }
        byte[] bank = new byte[bankBytes];
        if (bankBytes > 0) {
            System.arraycopy(data, pos, bank, 0, bankBytes);
        }
        pos += bankBytes;

        out.add(new TagData(readCount, antennaId, rssi, frequency, protocol, reserved, epc, bank));
        return consumeWithPadding(data, offset, pos);
    }

    /**
     * 文档 2.5：每个标签在结尾有一个 padding 字节（示例 25B 结构 + 1B padding = 26B）。
     * 若数据仍有余量则消耗 1 字节；已到末尾（如真实设备无 padding）则原样返回。
     */
    private static int consumeWithPadding(byte[] data, int offset, int pos) {
        int consumed = pos - offset;
        if (offset + consumed < data.length) {
            consumed += 1;
        }
        return consumed;
    }
}
