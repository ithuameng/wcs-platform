package com.warehouse.wcs.plc.rfid;

import java.util.Arrays;

/**
 * RFID 标签数据模型。
 *
 * <p>对应协议文档标签字节流格式：
 * <pre>
 *   [读次数(1B)][天线ID(1B)][RSSI(1B)][频率(3B)][协议(1B)][保留(4B)][EPC长度(1B)][EPC(nB)][bank长度(1B)][bank数据(nB)]
 * </pre>
 */
public class TagData {

    /** 读次数 */
    private final int readCount;
    /** 天线 ID */
    private final int antennaId;
    /** RSSI 信号强度 */
    private final int rssi;
    /** 频率（3 字节，Big Endian） */
    private final byte[] frequency;
    /** 标签协议 */
    private final int protocol;
    /** 保留字段（4 字节） */
    private final byte[] reserved;
    /** EPC 码原始字节 */
    private final byte[] epc;
    /** EPC 十六进制字符串（大写） */
    private final String epcHex;
    /** 附加 bank 数据 */
    private final byte[] bankData;

    public TagData(int readCount, int antennaId, int rssi, byte[] frequency, int protocol,
                   byte[] reserved, byte[] epc, byte[] bankData) {
        this.readCount = readCount;
        this.antennaId = antennaId;
        this.rssi = rssi;
        this.frequency = frequency == null ? new byte[0] : frequency;
        this.protocol = protocol;
        this.reserved = reserved == null ? new byte[0] : reserved;
        this.epc = epc == null ? new byte[0] : epc;
        this.epcHex = toHex(this.epc);
        this.bankData = bankData == null ? new byte[0] : bankData;
    }

    public int getReadCount() {
        return readCount;
    }

    public int getAntennaId() {
        return antennaId;
    }

    public int getRssi() {
        return rssi;
    }

    public byte[] getFrequency() {
        return frequency;
    }

    public int getProtocol() {
        return protocol;
    }

    public byte[] getReserved() {
        return reserved;
    }

    public byte[] getEpc() {
        return epc;
    }

    public String getEpcHex() {
        return epcHex;
    }

    public byte[] getBankData() {
        return bankData;
    }

    public String getFrequencyHex() {
        return toHex(frequency);
    }

    private static String toHex(byte[] data) {
        StringBuilder sb = new StringBuilder(data.length * 2);
        for (byte b : data) {
            sb.append(String.format("%02X", b & 0xFF));
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        return "TagData{" +
                "readCount=" + readCount +
                ", antennaId=" + antennaId +
                ", rssi=" + rssi +
                ", frequency=" + Arrays.toString(frequency) +
                ", protocol=" + protocol +
                ", epcHex='" + epcHex + '\'' +
                ", bankData=" + Arrays.toString(bankData) +
                '}';
    }
}
