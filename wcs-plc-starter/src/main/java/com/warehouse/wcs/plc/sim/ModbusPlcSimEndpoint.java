package com.warehouse.wcs.plc.sim;

import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcpServer;
import com.warehouse.wcs.plc.enums.PlcDataType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 内嵌 Modbus-TCP 协议服务器端点（包装 iot-communication 的 {@link ModbusTcpServer}）。
 *
 * <p>同时服务两种设备类型：
 * <ul>
 *   <li>MODBUS_TCP：标准寄存器读写（0x线圈 / 1x离散输入 / 3x输入寄存器 / 4x保持寄存器）；</li>
 *   <li>MODBUS_IO：8 路光电传感器，走 1x 离散输入（功能码 02），由 IoModuleDriver 轮询。</li>
 * </ul>
 *
 * <p>地址约定与 {@code ModbusPlcIoService} 完全一致：0x/1x/3x/4x + 0 基偏移。
 * 内存模型：coils / discreteInputs 为布尔列表；inputRegisters / holdRegisters 为
 * 每寄存器 2 字节的大端 byte[]。
 */
public class ModbusPlcSimEndpoint implements PlcSimEndpoint {

    private static final Logger log = LoggerFactory.getLogger(ModbusPlcSimEndpoint.class);

    private static final Pattern ADDR = Pattern.compile("^([0-4])[xX]([0-9]+)$");

    private static final int DEFAULT_ITEMS = 2000;

    private final String deviceCode;
    private final String protocol;
    private final ModbusTcpServer server;

    /**
     * @param deviceCode 被仿真设备编码
     * @param port       监听端口
     * @param protocol   MODBUS_TCP 或 MODBUS_IO
     */
    public ModbusPlcSimEndpoint(String deviceCode, int port, String protocol) {
        this(deviceCode, port, protocol, DEFAULT_ITEMS);
    }

    public ModbusPlcSimEndpoint(String deviceCode, int port, String protocol, int maxItems) {
        this.deviceCode = deviceCode;
        this.protocol = protocol;
        this.server = new ModbusTcpServer(port, Math.max(64, maxItems));
    }

    @Override
    public String getDeviceCode() {
        return deviceCode;
    }

    @Override
    public String getProtocol() {
        return protocol;
    }

    @Override
    public int getPort() {
        return server.getPort();
    }

    @Override
    public boolean isAlive() {
        return server.isAlive();
    }

    @Override
    public void start() {
        if (isAlive()) {
            return;
        }
        server.start();
        log.info("[Modbus虚拟PLC] 已启动 device={} protocol={} port={}", deviceCode, protocol, getPort());
    }

    @Override
    public void stop() {
        if (!isAlive()) {
            return;
        }
        server.stop();
        log.info("[Modbus虚拟PLC] 已停止 device={} protocol={} port={}", deviceCode, protocol, getPort());
    }

    @Override
    public void restart() {
        stop();
        start();
        log.info("[Modbus虚拟PLC] 已重启 device={} protocol={} port={}", deviceCode, protocol, getPort());
    }

    // ==================== 类型化内存读写 ====================

    @Override
    public Object read(String address, PlcDataType type, Integer strLength) {
        Parsed p = parse(address);
        if (p.area == 0 || p.area == 1) {
            ensureBits(p.area, p.offset + 1);
            List<Boolean> bits = p.area == 0 ? server.getCoils() : server.getDiscreteInputs();
            if (type == PlcDataType.BOOL) {
                return bits.get(p.offset);
            }
            // 非 BOOL 读到 bit 位（按 0/1 数值返回）
            return bits.get(p.offset) ? 1 : 0;
        }
        ensureRegs(p.area, p.offset, registerSpan(type));
        byte[] regs = p.area == 4 ? server.getHoldRegisters() : server.getInputRegisters();
        int byteIdx = p.offset * 2;
        ByteBuffer bb = ByteBuffer.wrap(regs, byteIdx, registerSpan(type) * 2).order(ByteOrder.BIG_ENDIAN);
        switch (type) {
            case BOOL:   return (bb.getShort() & 0xFFFF) != 0;
            case BYTE:   return (byte) (bb.getShort() & 0xFF);
            case INT:    return bb.getShort();
            case UINT:   return bb.getShort() & 0xFFFF;
            case DINT:   return bb.getInt();
            case UDINT:  return bb.getInt() & 0xFFFFFFFFL;
            case REAL:   return Float.intBitsToFloat(bb.getInt());
            case LREAL:  return Double.longBitsToDouble(bb.getLong());
            case STRING:
                if (p.area != 4) {
                    throw new IllegalArgumentException("Modbus STRING 仅支持 4x 保持寄存器");
                }
                return readString(p.offset, strLength);
            default:
                throw new IllegalArgumentException("不支持的数据类型: " + type);
        }
    }

    @Override
    public void write(String address, PlcDataType type, Object value) {
        Parsed p = parse(address);
        server.getRwLock().writeLock().lock();
        try {
            if (p.area == 0 || p.area == 1) {
                ensureBits(p.area, p.offset + 1);
                List<Boolean> bits = p.area == 0 ? server.getCoils() : server.getDiscreteInputs();
                boolean b = toBool(value);
                bits.set(p.offset, b);
                return;
            }
            ensureRegs(p.area, p.offset, registerSpan(type));
            byte[] regs = p.area == 4 ? server.getHoldRegisters() : server.getInputRegisters();
            int byteIdx = p.offset * 2;
            ByteBuffer bb = ByteBuffer.wrap(regs, byteIdx, registerSpan(type) * 2).order(ByteOrder.BIG_ENDIAN);
            switch (type) {
                case BOOL:   bb.putShort((short) (toBool(value) ? 1 : 0)); break;
                case BYTE:   bb.putShort((short) (toInt(value) & 0xFF)); break;
                case INT:    bb.putShort((short) toInt(value)); break;
                case UINT:   bb.putShort((short) toInt(value)); break;
                case DINT:   bb.putInt(toInt(value)); break;
                case UDINT:  bb.putInt((int) toLong(value)); break;
                case REAL:   bb.putInt(Float.floatToIntBits(toFloat(value))); break;
                case LREAL:  bb.putLong(Double.doubleToLongBits(toDouble(value))); break;
                case STRING:
                    if (p.area != 4) {
                        throw new IllegalArgumentException("Modbus STRING 仅支持 4x 保持寄存器");
                    }
                    writeString(p.offset, value == null ? "" : value.toString(), null);
                    break;
                default:
                    throw new IllegalArgumentException("不支持的数据类型: " + type);
            }
        } finally {
            server.getRwLock().writeLock().unlock();
        }
    }

    // ==================== 内部 ====================

    private static final class Parsed {
        final int area;   // 0=coil,1=discrete,3=inputReg,4=holdReg
        final int offset; // 0-based

        Parsed(int area, int offset) {
            this.area = area;
            this.offset = offset;
        }
    }

    private Parsed parse(String address) {
        if (address == null || address.trim().isEmpty()) {
            throw new IllegalArgumentException("Modbus 地址为空");
        }
        Matcher m = ADDR.matcher(address.trim().toUpperCase());
        if (!m.matches()) {
            throw new IllegalArgumentException("Modbus 地址格式应为 0x/1x/3x/4x + 偏移, 如 4x100");
        }
        return new Parsed(m.group(1).charAt(0) - '0', Integer.parseInt(m.group(2)));
    }

    /** 变量占用的寄存器/点位数量 */
    private int registerSpan(PlcDataType type) {
        switch (type) {
            case DINT:
            case UDINT:
            case REAL:   return 2;
            case LREAL:  return 4;
            default:     return 1;
        }
    }

    /** 确保线圈/离散输入列表足够长（就地扩容并回写） */
    private void ensureBits(int area, int needed) {
        List<Boolean> bits = area == 0 ? server.getCoils() : server.getDiscreteInputs();
        if (bits.size() >= needed) {
            return;
        }
        List<Boolean> grown = new ArrayList<>(bits);
        while (grown.size() < needed) {
            grown.add(false);
        }
        if (area == 0) {
            server.setCoils(grown);
        } else {
            server.setDiscreteInputs(grown);
        }
    }

    /** 确保寄存器字节数组足够长（就地扩容并回写） */
    private void ensureRegs(int area, int offset, int span) {
        byte[] regs = area == 4 ? server.getHoldRegisters() : server.getInputRegisters();
        int needBytes = (offset + span) * 2;
        if (regs.length >= needBytes) {
            return;
        }
        byte[] grown = new byte[needBytes];
        System.arraycopy(regs, 0, grown, 0, regs.length);
        if (area == 4) {
            server.setHoldRegisters(grown);
        } else {
            server.setInputRegisters(grown);
        }
    }

    /** Modbus STRING：每寄存器 2 字符（高字节在前） */
    private String readString(int regOffset, Integer strLength) {
        int len = strLength != null && strLength > 0 ? strLength : 16;
        ensureRegs(4, regOffset, (len + 1) / 2);
        byte[] regs = server.getHoldRegisters();
        byte[] chars = new byte[len];
        for (int i = 0; i < len; i++) {
            int reg = regOffset + i / 2;
            int hi = regs[reg * 2] & 0xFF;
            int lo = regs[reg * 2 + 1] & 0xFF;
            chars[i] = (byte) ((i % 2 == 0) ? hi : lo);
        }
        int end = 0;
        while (end < chars.length && chars[end] != 0) {
            end++;
        }
        return new String(chars, 0, end, StandardCharsets.US_ASCII);
    }

    private void writeString(int regOffset, String value, Integer strLength) {
        int len = strLength != null && strLength > 0 ? strLength : 16;
        ensureRegs(4, regOffset, (len + 1) / 2);
        byte[] regs = server.getHoldRegisters();
        byte[] chars = value.getBytes(StandardCharsets.US_ASCII);
        for (int i = 0; i < len; i++) {
            int reg = regOffset + i / 2;
            int b = i < chars.length ? (chars[i] & 0xFF) : 0;
            if (i % 2 == 0) {
                regs[reg * 2] = (byte) b;
            } else {
                regs[reg * 2 + 1] = (byte) b;
            }
        }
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

    private long toLong(Object v) {
        if (v instanceof Number) return ((Number) v).longValue();
        return Long.parseLong(String.valueOf(v).trim());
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
