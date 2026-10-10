package com.warehouse.wcs.plc.rfid;

import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcp;
import com.warehouse.wcs.plc.modbus.ModbusRfidConnectionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * RFID 读写器寄存器读写访问器。
 *
 * <p>在 {@link ModbusRfidConnectionManager} 之上封装寄存器级操作，走标准 Modbus TCP（MBAP 头）：
 * <ul>
 *   <li>{@link #readRegister(deviceCode, addr)}      读单个寄存器（功能码 0x03）</li>
 *   <li>{@link #readRegisters(deviceCode, addr, count)}  读连续寄存器（功能码 0x03）</li>
 *   <li>{@link #writeRegister(deviceCode, addr, value)}  写单个寄存器（功能码 0x06）</li>
 *   <li>{@link #writeRegisters(deviceCode, addr, values)} 批量写寄存器（功能码 0x10）</li>
 * </ul>
 *
 * <p>并发安全：gate 判向轮询与 auto 盘点轮询共享同一条连接，读写器为半双工设备，
 * 所有寄存器操作在客户端实例锁内串行执行，避免请求交叠导致设备不响应。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RfidRegisterAccessor {

    private static final Logger log = LoggerFactory.getLogger(RfidRegisterAccessor.class);

    private final ModbusRfidConnectionManager connectionManager;

    public RfidRegisterAccessor(ModbusRfidConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    /**
     * 读取单个寄存器。
     *
     * @param deviceCode 设备编码
     * @param address    寄存器地址（0~0xFFFF）
     * @return 寄存器值（0~0xFFFF）
     */
    public int readRegister(String deviceCode, int address) {
        int[] values = readRegisters(deviceCode, address, 1);
        return values[0];
    }

    /**
     * 读取连续寄存器。
     *
     * @param deviceCode 设备编码
     * @param address    起始地址（0~0xFFFF）
     * @param count      数量（1~125）
     * @return 寄存器值数组
     */
    public int[] readRegisters(String deviceCode, int address, int count) {
        ModbusTcp client = connectionManager.getOrConnect(deviceCode);
        try {
            synchronized (client) {
                return toRegisterValues(client.readHoldRegister(client.getUnitId(), address, count));
            }
        } catch (Exception e) {
            throw new RuntimeException("RFID 读寄存器失败 device=" + deviceCode
                    + " addr=0x" + Integer.toHexString(address) + " count=" + count
                    + " -> " + e.getMessage(), e);
        }
    }

    /**
     * 读取单个寄存器（可覆盖本次调用的读超时，用于 RFID 盘点期间设备阻塞不回复的场景）。
     *
     * @param deviceCode    设备编码
     * @param address       寄存器地址（0~0xFFFF）
     * @param readTimeoutMs 本次调用读超时 ms；&lt;=0 使用连接默认超时
     * @return 寄存器值（0~0xFFFF）
     */
    public int readRegister(String deviceCode, int address, int readTimeoutMs) {
        int[] values = readRegisters(deviceCode, address, 1, readTimeoutMs);
        return values[0];
    }

    /**
     * 读取连续寄存器（可覆盖本次调用的读超时，用于 RFID 盘点期间设备阻塞不回复的场景）。
     *
     * @param deviceCode    设备编码
     * @param address       起始地址（0~0xFFFF）
     * @param count         数量（1~125）
     * @param readTimeoutMs 本次调用读超时 ms；&lt;=0 使用连接默认超时
     * @return 寄存器值数组
     */
    public int[] readRegisters(String deviceCode, int address, int count, int readTimeoutMs) {
        ModbusTcp client = connectionManager.getOrConnect(deviceCode);
        try {
            synchronized (client) {
                if (readTimeoutMs > 0) {
                    int prev = client.getReceiveTimeout();
                    client.setReceiveTimeout(readTimeoutMs);
                    try {
                        return toRegisterValues(client.readHoldRegister(client.getUnitId(), address, count));
                    } finally {
                        client.setReceiveTimeout(prev);
                    }
                }
                return toRegisterValues(client.readHoldRegister(client.getUnitId(), address, count));
            }
        } catch (Exception e) {
            throw new RuntimeException("RFID 读寄存器失败 device=" + deviceCode
                    + " addr=0x" + Integer.toHexString(address) + " count=" + count
                    + " -> " + e.getMessage(), e);
        }
    }

    /**
     * 写单个寄存器（功能码 0x06）。
     *
     * @param deviceCode 设备编码
     * @param address    寄存器地址
     * @param value      值（0~0xFFFF）
     */
    public void writeRegister(String deviceCode, int address, int value) {
        ModbusTcp client = connectionManager.getOrConnect(deviceCode);
        try {
            synchronized (client) {
                client.writeUInt16(client.getUnitId(), address, value);
                log.debug("RFID 写单寄存器 device={} addr=0x{} value=0x{}",
                        deviceCode, Integer.toHexString(address), Integer.toHexString(value));
            }
        } catch (Exception e) {
            throw new RuntimeException("RFID 写寄存器失败 device=" + deviceCode
                    + " addr=0x" + Integer.toHexString(address) + " value=" + value
                    + " -> " + e.getMessage(), e);
        }
    }

    /**
     * 批量写寄存器（功能码 0x10）。
     *
     * @param deviceCode 设备编码
     * @param address    起始地址
     * @param values     值数组（1~123 个）
     */
    public void writeRegisters(String deviceCode, int address, int[] values) {
        ModbusTcp client = connectionManager.getOrConnect(deviceCode);
        try {
            synchronized (client) {
                List<Integer> list = new ArrayList<>(values.length);
                for (int v : values) {
                    list.add(v & 0xFFFF);
                }
                client.writeHoldRegister(client.getUnitId(), address, list);
                log.debug("RFID 写多寄存器 device={} addr=0x{} count={}",
                        deviceCode, Integer.toHexString(address), values.length);
            }
        } catch (Exception e) {
            throw new RuntimeException("RFID 批量写寄存器失败 device=" + deviceCode
                    + " addr=0x" + Integer.toHexString(address) + " count=" + values.length
                    + " -> " + e.getMessage(), e);
        }
    }

    /** 字节数组（每寄存器 2 字节、高字节在前）→ 无符号寄存器值数组 */
    private static int[] toRegisterValues(byte[] data) {
        int[] values = new int[data.length / 2];
        for (int i = 0; i < values.length; i++) {
            values[i] = ((data[i * 2] & 0xFF) << 8) | (data[i * 2 + 1] & 0xFF);
        }
        return values;
    }
}
