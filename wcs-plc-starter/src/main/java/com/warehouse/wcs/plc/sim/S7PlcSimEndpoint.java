package com.warehouse.wcs.plc.sim;

import com.github.xingshuangs.iot.protocol.s7.service.S7PLCServer;
import com.warehouse.wcs.plc.enums.PlcDataType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 内嵌 S7 协议服务器端点。
 *
 * <p>继承 iot-communication 的 {@link S7PLCServer}，本类只补充两点：
 * <ol>
 *   <li>按与 S7PLC 客户端相同的地址字符串（DB1.DBX0.0 / DB1.DBW2 / DB1.DBD4 / M0.0 等）
 *       提供类型化内存读写，供信号引擎与 REST 调试端点直接操作。</li>
 *   <li>确保点表引用到的 DB 区存在（addDBArea）。</li>
 * </ol>
 *
 * <p>所有内存区共用一个 byte[] 视图（与真实 PLC 相同）：BOOL 落在某字节的某 bit，
 * INT/REAL 等落在连续字节，字/双字大端编码，因此不同点位重叠时自动保持一致。
 *
 * <p>默认内存布局（S7PLCServer 构造器预置）：DB1/M/I/Q/T/C 各区 65536 字节。
 */
public class S7PlcSimEndpoint extends S7PLCServer implements PlcSimEndpoint {

    private static final Logger log = LoggerFactory.getLogger(S7PlcSimEndpoint.class);

    private final String deviceCode;

    /** DB1.DBX0.0 / DB1.DBB0 / DB1.DBW0 / DB1.DBD0 */
    private static final Pattern DB_ADDR =
            Pattern.compile("DB(\\d+)\\.DB(X|B|W|D)(\\d+)(?:\\.(\\d))?");
    /** M0.0 / I1.0 / Q0.0 */
    private static final Pattern BIT_ADDR =
            Pattern.compile("(M|I|Q|T|C)(\\d+)\\.(\\d)");
    /** MB0 / MW2 / MD4（位寻址的字/双字变体） */
    private static final Pattern WORD_ADDR =
            Pattern.compile("(M|I|Q|T|C)(B|W|D)(\\d+)");

    public S7PlcSimEndpoint(String deviceCode, int port) {
        super(port);
        this.deviceCode = deviceCode;
    }

    /** 确保指定 DB 区存在（S7PLCServer 默认只有 DB1） */
    public void ensureDbArea(int dbNumber) {
        addDBArea(dbNumber);
    }

    @Override
    public String getDeviceCode() {
        return deviceCode;
    }

    @Override
    public String getProtocol() {
        return "S7";
    }

    @Override
    public int getPort() {
        return super.getPort();
    }

    @Override
    public void start() {
        if (isAlive()) {
            return;
        }
        super.start();
        log.info("[S7虚拟PLC] 已启动 device={} port={}", deviceCode, getPort());
    }

    @Override
    public void stop() {
        if (!isAlive()) {
            return;
        }
        super.stop();
        log.info("[S7虚拟PLC] 已停止 device={} port={}", deviceCode, getPort());
    }

    @Override
    public void restart() {
        stop();
        start();
        log.info("[S7虚拟PLC] 已重启 device={} port={}", deviceCode, getPort());
    }

    // ==================== 类型化内存读写 ====================

    @Override
    public synchronized Object read(String address, PlcDataType type, Integer strLength) {
        S7Mem mem = resolve(address);
        try {
            switch (type) {
                case BOOL:
                    return ((mem.buf[mem.offset] >> mem.bit) & 1) != 0;
                case BYTE:
                    return mem.buf[mem.offset];
                case INT:
                    requireBytes(mem, 2);
                    return (short) (((mem.buf[mem.offset] & 0xFF) << 8) | (mem.buf[mem.offset + 1] & 0xFF));
                case UINT:
                    requireBytes(mem, 2);
                    return ((mem.buf[mem.offset] & 0xFF) << 8) | (mem.buf[mem.offset + 1] & 0xFF);
                case DINT:
                    requireBytes(mem, 4);
                    return (((mem.buf[mem.offset] & 0xFF) << 24) | ((mem.buf[mem.offset + 1] & 0xFF) << 16)
                            | ((mem.buf[mem.offset + 2] & 0xFF) << 8) | (mem.buf[mem.offset + 3] & 0xFF));
                case UDINT:
                    requireBytes(mem, 4);
                    return (((long) (mem.buf[mem.offset] & 0xFF) << 24) | ((long) (mem.buf[mem.offset + 1] & 0xFF) << 16)
                            | ((long) (mem.buf[mem.offset + 2] & 0xFF) << 8) | (mem.buf[mem.offset + 3] & 0xFF)) & 0xFFFFFFFFL;
                case REAL:
                    requireBytes(mem, 4);
                    return Float.intBitsToFloat((int) ((long) readUint32(mem)));
                case LREAL:
                    requireBytes(mem, 8);
                    return readLreal(mem);
                case STRING:
                    return readString(mem, strLength);
                default:
                    throw new IllegalArgumentException("不支持的数据类型: " + type);
            }
        } catch (IndexOutOfBoundsException e) {
            throw new IllegalArgumentException("S7 地址越界: " + address, e);
        }
    }

    @Override
    public synchronized void write(String address, PlcDataType type, Object value) {
        S7Mem mem = resolve(address);
        try {
            switch (type) {
                case BOOL:
                    if (toBool(value)) {
                        mem.buf[mem.offset] |= (byte) (1 << mem.bit);
                    } else {
                        mem.buf[mem.offset] &= (byte) ~(1 << mem.bit);
                    }
                    break;
                case BYTE:
                    mem.buf[mem.offset] = (byte) toInt(value);
                    break;
                case INT:
                    requireBytes(mem, 2);
                    int iv = (short) toInt(value);
                    mem.buf[mem.offset] = (byte) (iv >> 8);
                    mem.buf[mem.offset + 1] = (byte) iv;
                    break;
                case UINT:
                    requireBytes(mem, 2);
                    int uv = toInt(value) & 0xFFFF;
                    mem.buf[mem.offset] = (byte) (uv >> 8);
                    mem.buf[mem.offset + 1] = (byte) uv;
                    break;
                case DINT:
                case UDINT:
                    requireBytes(mem, 4);
                    long dv = (long) toInt(value);
                    mem.buf[mem.offset] = (byte) (dv >> 24);
                    mem.buf[mem.offset + 1] = (byte) (dv >> 16);
                    mem.buf[mem.offset + 2] = (byte) (dv >> 8);
                    mem.buf[mem.offset + 3] = (byte) dv;
                    break;
                case REAL:
                    requireBytes(mem, 4);
                    int bits = Float.floatToIntBits(toFloat(value));
                    mem.buf[mem.offset] = (byte) (bits >> 24);
                    mem.buf[mem.offset + 1] = (byte) (bits >> 16);
                    mem.buf[mem.offset + 2] = (byte) (bits >> 8);
                    mem.buf[mem.offset + 3] = (byte) bits;
                    break;
                case LREAL:
                    requireBytes(mem, 8);
                    long lbits = Double.doubleToLongBits(toDouble(value));
                    for (int i = 0; i < 8; i++) {
                        mem.buf[mem.offset + i] = (byte) (lbits >> (56 - 8 * i));
                    }
                    break;
                case STRING:
                    writeString(mem, value == null ? "" : value.toString(), strLengthOf(mem, value));
                    break;
                default:
                    throw new IllegalArgumentException("不支持的数据类型: " + type);
            }
        } catch (IndexOutOfBoundsException e) {
            throw new IllegalArgumentException("S7 地址越界: " + address, e);
        }
    }

    // ==================== S7 地址解析 ====================

    private static final class S7Mem {
        final byte[] buf;
        final int offset; // 字节偏移
        final int bit;    // bit 位（0-7），非 BOOL 时为 0

        S7Mem(byte[] buf, int offset, int bit) {
            this.buf = buf;
            this.offset = offset;
            this.bit = bit;
        }
    }

    private S7Mem resolve(String address) {
        if (address == null || address.trim().isEmpty()) {
            throw new IllegalArgumentException("S7 地址为空");
        }
        String a = address.trim().toUpperCase();
        Matcher m = DB_ADDR.matcher(a);
        if (m.matches()) {
            byte[] buf = dbArea(m.group(1));
            int off = Integer.parseInt(m.group(3));
            String kind = m.group(2);
            if ("X".equals(kind)) {
                int bit = m.group(4) != null ? Integer.parseInt(m.group(4)) : 0;
                return new S7Mem(buf, off, bit);
            }
            return new S7Mem(buf, off, 0);
        }
        Matcher b = BIT_ADDR.matcher(a);
        if (b.matches()) {
            return new S7Mem(memArea(b.group(1)), Integer.parseInt(b.group(2)), Integer.parseInt(b.group(3)));
        }
        Matcher w = WORD_ADDR.matcher(a);
        if (w.matches()) {
            int off = Integer.parseInt(w.group(3));
            String kind = w.group(2);
            if ("B".equals(kind)) {
                return new S7Mem(memArea(w.group(1)), off, 0);
            }
            if ("W".equals(kind)) {
                return new S7Mem(memArea(w.group(1)), off, 0);
            }
            if ("D".equals(kind)) {
                return new S7Mem(memArea(w.group(1)), off, 0);
            }
        }
        throw new IllegalArgumentException("无法解析的 S7 地址: " + address);
    }

    private byte[] dbArea(String dbNum) {
        return dataMap.computeIfAbsent("DB" + dbNum, k -> new byte[65536]);
    }

    private byte[] memArea(String area) {
        byte[] buf = dataMap.get(area);
        if (buf == null) {
            buf = new byte[65536];
            dataMap.put(area, buf);
        }
        return buf;
    }

    private void requireBytes(S7Mem mem, int len) {
        if (mem.offset + len > mem.buf.length) {
            throw new IndexOutOfBoundsException("offset=" + mem.offset + " len=" + len + " capacity=" + mem.buf.length);
        }
    }

    // ==================== 类型解析 ====================

    private long readUint32(S7Mem mem) {
        return (((long) (mem.buf[mem.offset] & 0xFF) << 24) | ((long) (mem.buf[mem.offset + 1] & 0xFF) << 16)
                | ((long) (mem.buf[mem.offset + 2] & 0xFF) << 8) | (mem.buf[mem.offset + 3] & 0xFF)) & 0xFFFFFFFFL;
    }

    private double readLreal(S7Mem mem) {
        long bits = 0;
        for (int i = 0; i < 8; i++) {
            bits = (bits << 8) | (mem.buf[mem.offset + i] & 0xFF);
        }
        return Double.longBitsToDouble(bits);
    }

    /** S7 STRING：第 0 字节=容量，第 1 字节=当前长度，其后为字符 */
    private String readString(S7Mem mem, Integer strLength) {
        if (mem.offset + 2 > mem.buf.length) {
            throw new IndexOutOfBoundsException();
        }
        int len = mem.buf[mem.offset + 1] & 0xFF;
        if (strLength != null && strLength > 0 && mem.offset + 2 + strLength <= mem.buf.length) {
            len = Math.min(len, strLength);
        }
        if (mem.offset + 2 + len > mem.buf.length) {
            len = mem.buf.length - mem.offset - 2;
        }
        return new String(mem.buf, mem.offset + 2, len, StandardCharsets.US_ASCII);
    }

    private void writeString(S7Mem mem, String value, int capacity) {
        int len = Math.min(value.getBytes(StandardCharsets.US_ASCII).length, capacity);
        if (mem.offset + 2 + len > mem.buf.length) {
            throw new IndexOutOfBoundsException();
        }
        mem.buf[mem.offset] = (byte) capacity;
        mem.buf[mem.offset + 1] = (byte) len;
        byte[] chars = value.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(chars, 0, mem.buf, mem.offset + 2, len);
    }

    private int strLengthOf(S7Mem mem, Object value) {
        int cap = mem.buf[mem.offset] & 0xFF;
        if (cap > 0) {
            return cap;
        }
        return Math.max(16, value == null ? 0 : value.toString().length());
    }

    private boolean toBool(Object v) {
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Number) return ((Number) v).intValue() != 0;
        String s = String.valueOf(v).trim();
        return "1".equals(s) || "true".equalsIgnoreCase(s);
    }

    private int toInt(Object v) {
        if (v instanceof Number) return ((Number) v).intValue();
        return Integer.parseInt(String.valueOf(v).trim());
    }

    private float toFloat(Object v) {
        if (v instanceof Number) return ((Number) v).floatValue();
        return Float.parseFloat(String.valueOf(v).trim());
    }

    private double toDouble(Object v) {
        if (v instanceof Number) return ((Number) v).doubleValue();
        return Double.parseDouble(String.valueOf(v).trim());
    }
}
