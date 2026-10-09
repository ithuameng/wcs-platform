package com.warehouse.wcs.plc.modbus;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Arrays;

/**
 * 自定义 Modbus TCP 客户端（RTU 帧格式 + TCP 传输）。
 *
 * <p>纯 Java Socket 实现，零第三方依赖。与 iot-communication 的标准 Modbus TCP（MBAP 头）
 * 不同，本客户端面向 RFID 读写器的自定义帧格式：
 * <pre>
 *   [设备地址(1B)][功能码(1B)][数据(nB)][CRC低(1B)][CRC高(1B)]
 * </pre>
 *
 * <p>由于 RTU 帧头无长度字段，响应读取采用「增量读」策略：
 * <ol>
 *   <li>先读 2 字节（设备地址 + 功能码）</li>
 *   <li>异常响应（功能码最高位置 1）→ 再读 3 字节（异常码 + CRC）</li>
 *   <li>FC=0x03 读响应 → 再读 1 字节字节数 + 数据 + CRC</li>
 *   <li>FC=0x06/0x10 写响应 → 固定回显 8 字节</li>
 * </ol>
 *
 * <p>线程安全：同一连接串行收发（Modbus RTU 半双工协议约束）。
 */
public class ModbusTcpClient {

    private static final Logger log = LoggerFactory.getLogger(ModbusTcpClient.class);

    private final String ip;
    private final int port;
    private final int unitId;
    private final int connectTimeout;
    private final int readTimeout;

    /** 请求串行化锁 */
    private final Object lock = new Object();

    private volatile Socket socket;
    private volatile boolean connected;

    /**
     * @param unitId         设备地址（RFID 读写器默认 0x02）
     * @param ip             设备 IP
     * @param port           端口（默认 502，可由 t_plc_device.port 配置）
     * @param connectTimeout 连接超时 ms
     * @param readTimeout    读超时 ms
     */
    public ModbusTcpClient(int unitId, String ip, int port, int connectTimeout, int readTimeout) {
        this.unitId = unitId;
        this.ip = ip;
        this.port = port;
        this.connectTimeout = connectTimeout;
        this.readTimeout = readTimeout;
    }

    /** 便捷构造：connectTimeout=3000, readTimeout=3000 */
    public ModbusTcpClient(int unitId, String ip, int port) {
        this(unitId, ip, port, 3000, 3000);
    }

    // ==================== 连接管理 ====================

    public synchronized void connect() throws IOException {
        if (connected && socket != null && !socket.isClosed() && socket.isConnected()) {
            return;
        }
        closeQuietly();
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(ip, port), connectTimeout);
            s.setSoTimeout(readTimeout);
            s.setKeepAlive(true);
            s.setTcpNoDelay(true);
            socket = s;
            connected = true;
            log.info("ModbusTcpClient 已连接: {}:{} unitId=0x{}", ip, port, Integer.toHexString(unitId));
        } catch (IOException e) {
            closeQuietly();
            throw new IOException("Modbus TCP 连接失败 " + ip + ":" + port + " unitId=0x"
                    + Integer.toHexString(unitId) + " -> " + e.getMessage(), e);
        }
    }

    public void close() {
        closeQuietly();
    }

    private void closeQuietly() {
        Socket s = this.socket;
        this.socket = null;
        this.connected = false;
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }

    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed() && socket.isConnected();
    }

    // ==================== Modbus 操作 ====================

    /**
     * 读取保持寄存器。
     *
     * @param startAddr 起始地址
     * @param quantity  数量（1~125）
     * @return 寄存器值数组
     * @throws IOException 通信/校验失败
     */
    public int[] readRegisters(int startAddr, int quantity) throws IOException {
        return readRegisters(startAddr, quantity, 0);
    }

    /**
     * 读取保持寄存器（可覆盖本次调用的读超时）。
     *
     * @param startAddr     起始地址
     * @param quantity      数量（1~125）
     * @param readTimeoutMs 本次调用读超时 ms；&lt;=0 使用连接默认超时（RFID 盘点期间设备阻塞不回复，需按盘点耗时放宽）
     * @return 寄存器值数组
     * @throws IOException 通信/校验失败
     */
    public int[] readRegisters(int startAddr, int quantity, int readTimeoutMs) throws IOException {
        byte[] request = ModbusFrameCodec.encodeReadRequest(unitId, startAddr, quantity);
        byte[] response = transceive(request, readTimeoutMs);
        byte[] data;
        try {
            data = ModbusFrameCodec.decodeReadResponse(response, unitId);
        } catch (IllegalArgumentException e) {
            throw new IOException("读保持寄存器响应解析失败 addr=0x"
                    + Integer.toHexString(startAddr) + ": " + e.getMessage(), e);
        }
        return ModbusFrameCodec.toRegisterValues(data);
    }

    /**
     * 写单个寄存器。
     *
     * @param addr  地址
     * @param value 值（0~0xFFFF）
     * @throws IOException 通信/校验失败
     */
    public void writeSingleRegister(int addr, int value) throws IOException {
        byte[] request = ModbusFrameCodec.encodeWriteSingleRequest(unitId, addr, value);
        byte[] response = transceive(request);
        try {
            ModbusFrameCodec.verifyWriteSingleResponse(response, unitId, addr, value);
        } catch (IllegalArgumentException e) {
            throw new IOException("写单寄存器响应校验失败 addr=0x"
                    + Integer.toHexString(addr) + ": " + e.getMessage(), e);
        }
    }

    /**
     * 写多个寄存器。
     *
     * @param startAddr 起始地址
     * @param values    值数组（1~123 个）
     * @throws IOException 通信/校验失败
     */
    public void writeMultipleRegisters(int startAddr, int[] values) throws IOException {
        byte[] request = ModbusFrameCodec.encodeWriteMultipleRequest(unitId, startAddr, values);
        byte[] response = transceive(request);
        try {
            ModbusFrameCodec.verifyWriteMultipleResponse(response, unitId, startAddr, values.length);
        } catch (IllegalArgumentException e) {
            throw new IOException("写多寄存器响应校验失败 addr=0x"
                    + Integer.toHexString(startAddr) + ": " + e.getMessage(), e);
        }
    }

    // ==================== 内部收发 ====================

    /**
     * 发送请求并读取完整响应（串行化 + 断线自动重连一次）。
     */
    private byte[] transceive(byte[] request) throws IOException {
        return transceive(request, 0);
    }

    /**
     * 发送请求并读取完整响应（串行化 + 断线自动重连一次），可覆盖本次调用的读超时。
     *
     * @param readTimeoutMs 本次调用读超时 ms；&lt;=0 使用连接默认超时
     */
    private byte[] transceive(byte[] request, int readTimeoutMs) throws IOException {
        synchronized (lock) {
            IOException firstError = null;
            for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    ensureConnected();
                    Socket s = socket;
                    int prevTimeout = s.getSoTimeout();
                    if (readTimeoutMs > 0) {
                        s.setSoTimeout(readTimeoutMs);
                    }
                    try {
                        OutputStream os = s.getOutputStream();
                        os.write(request);
                        os.flush();
                        return readResponse(s);
                    } finally {
                        if (readTimeoutMs > 0) {
                            s.setSoTimeout(prevTimeout);
                        }
                    }
                } catch (IOException e) {
                    firstError = e;
                    log.warn("Modbus 通信失败 {}:{} -> {}，尝试重连", ip, port, e.getMessage());
                    closeQuietly();
                }
            }
            throw new IOException("Modbus 通信失败（重连后仍失败）: " + firstError.getMessage(), firstError);
        }
    }

    private void ensureConnected() throws IOException {
        if (!isConnected()) {
            connect();
        }
    }

    /**
     * 增量读取响应帧。
     */
    private byte[] readResponse(Socket s) throws IOException {
        InputStream in = s.getInputStream();
        // 1) 读设备地址 + 功能码
        int unit = readByte(in);
        int func = readByte(in);
        if (unit < 0 || func < 0) {
            throw new IOException("连接已断开（读到 EOF）");
        }
        byte[] head = new byte[]{(byte) unit, (byte) func};

        // 2) 异常响应：功能码最高位置 1
        if ((func & 0x80) != 0) {
            byte[] rest = readExact(in, 3); // 异常码(1) + CRC(2)
            byte[] frame = concat(head, rest);
            if (!ModbusCrc16Util.verifyCrc(frame)) {
                throw new IOException("Modbus 异常响应 CRC 校验失败: " + ModbusFrameCodec.toHex(frame));
            }
            return frame;
        }

        // 3) 读响应 FC=0x03
        if (func == ModbusFrameCodec.FC_READ_HOLDING_REGISTERS) {
            int byteCount = readByte(in);
            if (byteCount < 0) {
                throw new IOException("连接已断开（读到 EOF）");
            }
            byte[] rest = new byte[1 + byteCount + 2];
            rest[0] = (byte) byteCount;
            byte[] data = readExact(in, byteCount + 2);
            System.arraycopy(data, 0, rest, 1, data.length);
            return concat(head, rest);
        }

        // 4) 写响应 FC=0x06 / 0x10：固定回显 8 字节（含头部 2 字节 → 再读 6 字节）
        if (func == ModbusFrameCodec.FC_WRITE_SINGLE_REGISTER
                || func == ModbusFrameCodec.FC_WRITE_MULTIPLE_REGISTERS) {
            byte[] rest = readExact(in, 6);
            return concat(head, rest);
        }

        // 5) 未知功能码
        throw new IOException("未知响应功能码: 0x" + Integer.toHexString(func));
    }

    private static int readByte(InputStream in) throws IOException {
        int b = in.read();
        if (b < 0) {
            throw new IOException("连接已断开（读到 EOF）");
        }
        return b;
    }

    /** 精确读取 len 字节，处理 TCP 分包/粘包 */
    private static byte[] readExact(InputStream in, int len) throws IOException {
        byte[] buf = new byte[len];
        int offset = 0;
        while (offset < len) {
            int n = in.read(buf, offset, len - offset);
            if (n == -1) {
                throw new IOException("连接已断开（读到 EOF, 已读 " + offset + "/" + len + "）");
            }
            offset += n;
        }
        return buf;
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] result = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, result, a.length, b.length);
        return result;
    }

    // ==================== getters ====================

    public String getIp() {
        return ip;
    }

    public int getPort() {
        return port;
    }

    public int getUnitId() {
        return unitId;
    }
}
