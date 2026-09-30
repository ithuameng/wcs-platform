package com.warehouse.wcs.plc.sim;

import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.modbus.ModbusCrc16Util;
import com.warehouse.wcs.plc.modbus.ModbusFrameCodec;
import com.warehouse.wcs.plc.rfid.RfidRegisters;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * 内嵌 RTU-over-TCP RFID 读写器仿真端点（协议标识 {@code RFID_MODBUS}）。
 *
 * <p><b>帧格式说明</b>：与 {@link com.warehouse.wcs.plc.modbus.ModbusTcpClient} 完全对称 ——
 * 国产 RFID 读写器常见私有变体（RTU 帧 + TCP 传输，无 MBAP 头）：
 * <pre>
 *   请求: [设备地址(1B)][功能码(1B)][数据(nB)][CRC低(1B)][CRC高(1B)]
 * </pre>
 * 因此本端点用自实现 TCP 服务器（ServerSocket + 帧编解码），而非 iot-communication 的
 * {@code ModbusTcpServer}（标准 MBAP 头，无法互通）。支持功能码 03/06/16。
 *
 * <p>寄存器行为对齐协议文档：
 * <ul>
 *   <li>0x0190：盘点数据总字节数 N（含 0x0200/0x0201 头 4B），N=0 表示无标签</li>
 *   <li>0x0200：标签个数；0x0201：下一批字节数（仿真单批放完，恒为 0）</li>
 *   <li>0x0202 起：标签字节流（每寄存器 2 字节、高字节在前），格式与 {@code TagDataParser} 一致：
 *       [读次数][天线ID][RSSI][频率3B][协议][保留4B][EPC长度][EPC 12B][bank长度] = 26B/标签</li>
 *   <li>0x0002/0x0003：盘点时长 / 天线选择（接受写入，内存保留）</li>
 * </ul>
 *
 * <p>标签数据在读取 0x0190 时随机生成（1~5 个可见标签），与真实读写器"读即盘点"语义一致；
 * 驱动链路经 127.0.0.1:port 直连，与连真实读写器行为一致。
 */
public class ModbusRfidSimEndpoint implements PlcSimEndpoint {

    private static final Logger log = LoggerFactory.getLogger(ModbusRfidSimEndpoint.class);

    /** 每标签固定 26 字节：12B 头 + EPC长度 + EPC(12B) + bank长度 + bank(0) */
    private static final int TAG_LEN = 26;
    /** 保持寄存器总数（覆盖 0x027D 标签区），容量 = 寄存器数 × 2 字节 */
    private static final int REGISTER_COUNT = 2000;

    private final String deviceCode;
    private final int port;
    private final byte[] holdRegisters = new byte[REGISTER_COUNT * 2];
    private final ReentrantReadWriteLock rwLock = new ReentrantReadWriteLock();

    private volatile ServerSocket serverSocket;
    private final List<Thread> connectionThreads = new ArrayList<>();

    public ModbusRfidSimEndpoint(String deviceCode, int port) {
        this.deviceCode = deviceCode;
        this.port = port;
    }

    // ==================== PlcSimEndpoint ====================

    @Override
    public String getDeviceCode() {
        return deviceCode;
    }

    @Override
    public String getProtocol() {
        return "RFID_MODBUS";
    }

    @Override
    public int getPort() {
        return port;
    }

    @Override
    public boolean isAlive() {
        return serverSocket != null && !serverSocket.isClosed();
    }

    @Override
    public synchronized void start() {
        if (isAlive()) {
            return;
        }
        try {
            serverSocket = new ServerSocket();
            serverSocket.setReuseAddress(true);
            serverSocket.bind(new InetSocketAddress(port));
        } catch (IOException e) {
            log.error("[ModbusRfidSimEndpoint] 端口 {} 绑定失败 device={}: {}", port, deviceCode, e.getMessage());
            return;
        }

        Thread acceptThread = new Thread(this::acceptLoop, "rfid-modbus-sim-accept-" + deviceCode);
        acceptThread.setDaemon(true);
        acceptThread.start();

        // 预热一次标签数据；此后读 0x0190 时触发刷新（模拟真实读写器"读即盘点"语义，
        // 保证 N 与随后读取的 0x0200 标签流来自同一次盘点，避免跨帧数据不一致）
        refreshRegisters();

        log.info("[ModbusRfidSimEndpoint] 已启动 device={} port={}", deviceCode, getPort());
    }

    @Override
    public synchronized void stop() {
        if (!isAlive()) {
            return;
        }
        try {
            serverSocket.close();
        } catch (IOException ignored) {
        }
        serverSocket = null;
        synchronized (connectionThreads) {
            for (Thread t : connectionThreads) {
                t.interrupt();
            }
            connectionThreads.clear();
        }
        log.info("[ModbusRfidSimEndpoint] 已停止 device={}", deviceCode);
    }

    @Override
    public void restart() {
        stop();
        start();
    }

    @Override
    public Object read(String address, PlcDataType type, Integer strLength) {
        int reg = parseRegAddress(address);
        rwLock.readLock().lock();
        try {
            int value = ((holdRegisters[reg * 2] & 0xFF) << 8) | (holdRegisters[reg * 2 + 1] & 0xFF);
            if (type == PlcDataType.BOOL) {
                return value != 0;
            }
            if (type == PlcDataType.INT) {
                return (short) value;
            }
            return value;
        } finally {
            rwLock.readLock().unlock();
        }
    }

    @Override
    public void write(String address, PlcDataType type, Object value) {
        int reg = parseRegAddress(address);
        rwLock.writeLock().lock();
        try {
            int v = toInt(value);
            holdRegisters[reg * 2] = (byte) (v >> 8);
            holdRegisters[reg * 2 + 1] = (byte) v;
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    // ==================== TCP 服务 ====================

    private void acceptLoop() {
        while (isAlive()) {
            try {
                Socket client = serverSocket.accept();
                Thread t = new Thread(() -> handleConnection(client),
                        "rfid-modbus-sim-conn-" + deviceCode);
                t.setDaemon(true);
                t.start();
                synchronized (connectionThreads) {
                    connectionThreads.add(t);
                }
            } catch (IOException e) {
                if (isAlive()) {
                    log.warn("[ModbusRfidSimEndpoint] accept 异常 device={}: {}", deviceCode, e.getMessage());
                }
            }
        }
    }

    private void handleConnection(Socket client) {
        try {
            client.setSoTimeout(120_000);
            DataInputStream in = new DataInputStream(client.getInputStream());
            OutputStream out = client.getOutputStream();
            while (!Thread.currentThread().isInterrupted()) {
                byte[] frame = readFrame(in);
                if (frame == null) {
                    break; // 连接关闭
                }
                byte[] response = process(frame);
                if (response != null) {
                    out.write(response);
                    out.flush();
                }
            }
        } catch (EOFException | java.net.SocketTimeoutException ignored) {
            // 正常断开/超时
        } catch (IOException e) {
            log.debug("[ModbusRfidSimEndpoint] 连接关闭 device={}: {}", deviceCode, e.getMessage());
        } finally {
            try {
                client.close();
            } catch (IOException ignored) {
            }
        }
    }

    /**
     * 按 RTU-over-TCP 帧格式增量读取请求。
     * 返回 null 表示对端关闭。
     */
    private byte[] readFrame(DataInputStream in) throws IOException {
        int unit;
        int func;
        try {
            unit = in.readUnsignedByte();
            func = in.readUnsignedByte();
        } catch (EOFException e) {
            return null;
        }
        byte[] head = new byte[]{(byte) unit, (byte) func};

        if (func == ModbusFrameCodec.FC_READ_HOLDING_REGISTERS
                || func == ModbusFrameCodec.FC_WRITE_SINGLE_REGISTER) {
            byte[] rest = new byte[6]; // addr(2) + data(2) + crc(2)
            in.readFully(rest);
            byte[] frame = concat(head, rest);
            return ModbusCrc16Util.verifyCrc(frame) ? frame : null;
        }
        if (func == ModbusFrameCodec.FC_WRITE_MULTIPLE_REGISTERS) {
            byte[] addrQty = new byte[4];
            in.readFully(addrQty);
            int byteCount = in.readUnsignedByte();
            byte[] dataAndCrc = new byte[byteCount + 2];
            in.readFully(dataAndCrc);
            byte[] frame = concat(concat(head, addrQty), concat(new byte[]{(byte) byteCount}, dataAndCrc));
            return ModbusCrc16Util.verifyCrc(frame) ? frame : null;
        }
        // 未知功能码：直接断开（无法确定帧长）
        return null;
    }

    /**
     * 处理单帧请求，返回响应帧。
     */
    private byte[] process(byte[] frame) {
        int unit = frame[0] & 0xFF;
        int func = frame[1] & 0xFF;
        try {
            switch (func) {
                case ModbusFrameCodec.FC_READ_HOLDING_REGISTERS: {
                    int addr = ((frame[2] & 0xFF) << 8) | (frame[3] & 0xFF);
                    int qty = ((frame[4] & 0xFF) << 8) | (frame[5] & 0xFF);
                    if (qty < 1 || qty > 125) {
                        return exceptionFrame(unit, func, 0x03); // 非法数据值
                    }
                    // 读 0x0190 触发一次盘点（生成新的标签数据），使 N 与 0x0200 数据一致
                    if (addr <= RfidRegisters.INVENTORY_DATA_LEN
                            && addr + qty > RfidRegisters.INVENTORY_DATA_LEN) {
                        refreshRegisters();
                    }
                    rwLock.readLock().lock();
                    byte[] data;
                    try {
                        data = new byte[qty * 2];
                        for (int i = 0; i < qty; i++) {
                            data[i * 2] = holdRegisters[(addr + i) * 2];
                            data[i * 2 + 1] = holdRegisters[(addr + i) * 2 + 1];
                        }
                    } finally {
                        rwLock.readLock().unlock();
                    }
                    // 读响应格式: [unitId][0x03][byteCount][data...][crc]
                    byte[] payload = new byte[1 + data.length];
                    payload[0] = (byte) (qty * 2);
                    System.arraycopy(data, 0, payload, 1, data.length);
                    return buildResponse(unit, func, payload);
                }
                case ModbusFrameCodec.FC_WRITE_SINGLE_REGISTER: {
                    int addr = ((frame[2] & 0xFF) << 8) | (frame[3] & 0xFF);
                    int value = ((frame[4] & 0xFF) << 8) | (frame[5] & 0xFF);
                    rwLock.writeLock().lock();
                    try {
                        holdRegisters[addr * 2] = (byte) (value >> 8);
                        holdRegisters[addr * 2 + 1] = (byte) value;
                    } finally {
                        rwLock.writeLock().unlock();
                    }
                    return buildResponse(unit, func, new byte[]{(byte) (addr >> 8), (byte) addr,
                            (byte) (value >> 8), (byte) value});
                }
                case ModbusFrameCodec.FC_WRITE_MULTIPLE_REGISTERS: {
                    int addr = ((frame[2] & 0xFF) << 8) | (frame[3] & 0xFF);
                    int qty = ((frame[4] & 0xFF) << 8) | (frame[5] & 0xFF);
                    int byteCount = frame[6] & 0xFF;
                    if (qty < 1 || qty > 123 || byteCount != qty * 2) {
                        return exceptionFrame(unit, func, 0x03);
                    }
                    rwLock.writeLock().lock();
                    try {
                        for (int i = 0; i < qty; i++) {
                            holdRegisters[(addr + i) * 2] = frame[7 + i * 2];
                            holdRegisters[(addr + i) * 2 + 1] = frame[7 + i * 2 + 1];
                        }
                    } finally {
                        rwLock.writeLock().unlock();
                    }
                    return buildResponse(unit, func, new byte[]{(byte) (addr >> 8), (byte) addr,
                            (byte) (qty >> 8), (byte) qty});
                }
                default:
                    return exceptionFrame(unit, func, 0x01); // 非法功能码
            }
        } catch (ArrayIndexOutOfBoundsException e) {
            // 地址越界 → 非法数据地址
            return exceptionFrame(unit, func, 0x02);
        }
    }

    /** 构造 [unitId][func][data...][crcLo][crcHi] 响应 */
    private byte[] buildResponse(int unit, int func, byte[] data) {
        byte[] body = new byte[2 + data.length];
        body[0] = (byte) unit;
        body[1] = (byte) func;
        System.arraycopy(data, 0, body, 2, data.length);
        return ModbusCrc16Util.appendCrc(body);
    }

    /** 构造异常响应 [unitId][func|0x80][exceptionCode][crc] */
    private byte[] exceptionFrame(int unit, int func, int code) {
        return buildResponse(unit, func | 0x80, new byte[]{(byte) code});
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] r = new byte[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    // ==================== 标签生成与刷新 ====================

    /**
     * 重新生成 1~5 个随机标签并写入寄存器区：
     * 0x0190=N；0x0200=标签个数；0x0201=0；0x0202 起为标签字节流。
     */
    private void refreshRegisters() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int count = rnd.nextInt(1, 6);
        byte[] stream = new byte[count * TAG_LEN];
        for (int i = 0; i < count; i++) {
            buildTag(stream, i * TAG_LEN);
        }
        int n = 4 + stream.length;

        rwLock.writeLock().lock();
        try {
            writeReg(RfidRegisters.INVENTORY_DATA_LEN, n);
            writeReg(RfidRegisters.TAG_COUNT_REGISTER, count);
            writeReg(RfidRegisters.TAG_COUNT_REGISTER + 1, 0);
            for (int i = 0; i < stream.length; i++) {
                int addr = RfidRegisters.TAG_COUNT_REGISTER + 2 + i / 2;
                holdRegisters[addr * 2 + (i % 2)] = stream[i];
            }
        } finally {
            rwLock.writeLock().unlock();
        }
        log.debug("[ModbusRfidSimEndpoint] 刷新标签 device={} count={} N={}", deviceCode, count, n);
    }

    private void writeReg(int address, int value) {
        holdRegisters[address * 2] = (byte) (value >> 8);
        holdRegisters[address * 2 + 1] = (byte) value;
    }

    /** 在 offset 处写一个符合 TagDataParser 格式的标签（26B） */
    private void buildTag(byte[] stream, int offset) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        stream[offset] = (byte) rnd.nextInt(1, 10);               // 读次数
        stream[offset + 1] = (byte) rnd.nextInt(1, 5);            // 天线ID 1~4
        stream[offset + 2] = (byte) rnd.nextInt(-90, -19);        // RSSI -90~-20 dBm
        stream[offset + 3] = (byte) 0x0E;                         // 频率 902~928MHz 代表值
        stream[offset + 4] = (byte) 0x26;
        stream[offset + 5] = (byte) 0x12;
        stream[offset + 6] = 0x05;                                // 协议 5 = EPC C1G2
        for (int i = 7; i < 11; i++) {                            // 保留 4B
            stream[offset + i] = (byte) rnd.nextInt(256);
        }
        stream[offset + 11] = 12;                                 // EPC 长度
        stream[offset + 12] = (byte) 0xE2;                        // EPC 前缀（EPC Gen2 常用）
        stream[offset + 13] = (byte) 0x00;
        stream[offset + 14] = (byte) 0x41;
        for (int i = 15; i < 24; i++) {                           // EPC 剩余 9B 随机
            stream[offset + i] = (byte) rnd.nextInt(256);
        }
        stream[offset + 24] = 0;                                  // bank 长度 0
        stream[offset + 25] = 0;                                  // bank 数据占位
    }

    // ==================== 工具 ====================

    /** 解析 "0x0190" / "400" 形式的寄存器地址 */
    private int parseRegAddress(String address) {
        if (address == null || address.trim().isEmpty()) {
            throw new IllegalArgumentException("寄存器地址不能为空");
        }
        String s = address.trim().toUpperCase();
        if (s.startsWith("0X")) {
            return Integer.parseInt(s.substring(2), 16);
        }
        return Integer.parseInt(s, 10);
    }

    private int toInt(Object v) {
        if (v instanceof Number) {
            return ((Number) v).intValue();
        }
        return Integer.parseInt(String.valueOf(v).trim());
    }
}
