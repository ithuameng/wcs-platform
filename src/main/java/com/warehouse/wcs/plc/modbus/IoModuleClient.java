package com.warehouse.wcs.plc.modbus;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 无线 IO 模块（光电传感器等）裸 Modbus TCP 读取客户端。
 *
 * <p>使用纯 Java Socket 实现，零额外依赖，适用于非标 Modbus 端口（如 10001）的 IO 无线模块。
 * 通过功能码 02（读离散输入）读取 8 路离散输入状态，D0~D7 对应 8 路光电传感器。
 *
 * <p>与标准 {@link ModbusPlcIoService} 互补：后者基于 iot-communication 库走标准 502 端口，
 * 本类面向使用非标端口的国产无线 IO 模块（光电传感器适配器）。
 *
 * <p>Modbus TCP 帧格式（FC=02 读离散输入）：
 * <pre>
 *   MBAP头(7B) + 单元(1B) + FC(1B) + 起始地址(2B) + 数量(2B)
 *   响应: MBAP头(7B) + 单元(1B) + FC(1B) + 字节数(1B) + 数据(1B)
 * </pre>
 */
public class IoModuleClient {

    private static final Logger log = LoggerFactory.getLogger(IoModuleClient.class);

    private final String ip;
    private final int port;
    private final int unitId;
    private final int connectTimeout;
    private final int readTimeout;

    /** Modbus TCP 请求：读从站 unitId、功能码 02、起始地址 0、数量 8 */
    private final byte[] readRequest;

    /** 响应固定 10 字节：MBAP(7) + 单元(1) + FC(1) + 字节数(1) + 数据(1) */
    private static final int RESPONSE_LEN = 10;

    /**
     * 创建 IO 模块客户端。
     *
     * @param ip             IO 模块 IP 地址
     * @param port           端口（常见 10001，非标）
     * @param unitId         Modbus 从站地址（默认 1）
     * @param connectTimeout 连接超时 ms
     * @param readTimeout    读取超时 ms
     */
    public IoModuleClient(String ip, int port, int unitId, int connectTimeout, int readTimeout) {
        this.ip = ip;
        this.port = port;
        this.unitId = unitId;
        this.connectTimeout = connectTimeout;
        this.readTimeout = readTimeout;

        // 构造 Modbus TCP 读离散输入请求
        this.readRequest = new byte[]{
                0x00, 0x00,                  // 事务标识
                0x00, 0x00,                  // 协议标识
                0x00, 0x06,                  // 后续字节数
                (byte) (unitId & 0xFF),      // 从站地址
                0x02,                        // 功能码 02 (读离散输入)
                0x00, 0x00,                  // 起始地址 0
                0x00, 0x08                   // 读取数量 8
        };
    }

    /** 便捷构造：默认 unitId=1, connectTimeout=3000, readTimeout=3000 */
    public IoModuleClient(String ip, int port) {
        this(ip, port, 1, 3000, 3000);
    }

    /** 便捷构造：默认 connectTimeout=3000, readTimeout=3000 */
    public IoModuleClient(String ip, int port, int unitId) {
        this(ip, port, unitId, 3000, 3000);
    }

    /**
     * 读取全部 8 路离散输入，返回 bit0~bit7 的原始值（0 或 1）。
     *
     * @return 8 个 bit 的整数数组，索引 0=bit0(D0) ... 7=bit7(D7)
     * @throws IOException 通信失败
     */
    public int[] readAllBits() throws IOException {
        byte dataByte = readRawByte();
        int[] bits = new int[8];
        for (int i = 0; i < 8; i++) {
            bits[i] = (dataByte >> i) & 1;
        }
        return bits;
    }

/**
 * 读取全部 8 路离散输入，按 MSB 位序映射为布尔数组。
 *
 * <p>MSB 在前：bit7 对应索引 0 ... bit0 对应索引 7，
 * 即 dataByte 最高位 = result[0]，最低位 = result[7]。
 *
 * @return 8 个布尔值，true=通光/空，false=遮挡/有货
 */
    public boolean[] readAllMsbOrder() throws IOException {
        byte dataByte = readRawByte();
        boolean[] result = new boolean[8];
        for (int i = 0; i < 8; i++) {
            // MSB 在前：bit7 → result[0], bit0 → result[7]
            result[i] = ((dataByte >> (7 - i)) & 1) == 1;
        }
        return result;
    }

    /**
     * 按工位映射表读取 IO 状态，输出每个工位的传感器值 + 占用状态。
     *
     * @param stationMapping 工位映射：索引 i → 工位号字符串
     * @return Map{工位号 → {sensor: 0|1, occupied: true|false, remark: "通光"/"遮挡"}}
     */
    public Map<String, Map<String, Object>> readStationStatus(String[] stationMapping) throws IOException {
        boolean[] bits = readAllMsbOrder();
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (int i = 0; i < stationMapping.length && i < 8; i++) {
            Map<String, Object> status = new LinkedHashMap<>();
            int sensorBit = bits[i] ? 1 : 0;       // 1=通光/空, 0=遮挡/有货
            int loadState = 1 - sensorBit;           // 反转: 1=占用(有货), 0=空闲(空)
            status.put("sensorBit", sensorBit);
            status.put("loadState", loadState);
            status.put("remark", sensorBit == 1 ? "通光(空)" : "遮挡(有货)");
            status.put("occupied", loadState == 1);
            result.put(stationMapping[i], status);
        }
        return result;
    }

    /**
     * 测试连通性：尝试连接并发送读请求。
     *
     * @return true 连通且返回有效数据
     */
    public boolean testConnect() {
        try {
            readRawByte();
            return true;
        } catch (IOException e) {
            log.debug("IO模块连通性测试失败 {}:{} — {}", ip, port, e.getMessage());
            return false;
        }
    }

    // ==================== 内部 ====================

    private byte readRawByte() throws IOException {
        try (Socket sock = new Socket()) {
            sock.connect(new InetSocketAddress(ip, port), connectTimeout);
            sock.setSoTimeout(readTimeout);

            OutputStream os = sock.getOutputStream();
            os.write(readRequest);
            os.flush();

            byte[] resp = readExact(sock.getInputStream(), RESPONSE_LEN);

            // 异常响应：功能码最高位置 1 表示 Modbus 异常
            if ((resp[7] & 0x80) != 0) {
                throw new IOException("IO模块返回Modbus异常, 异常码=0x" + Integer.toHexString(resp[8] & 0xFF));
            }

            return resp[9];
        }
    }

    /** 精确读取 len 字节，处理 TCP 分包/粘包 */
    private static byte[] readExact(InputStream in, int len) throws IOException {
        byte[] buf = new byte[len];
        int offset = 0;
        while (offset < len) {
            int n = in.read(buf, offset, len - offset);
            if (n == -1) {
                throw new IOException("IO模块连接已断开 (读到EOF, 已读 " + offset + "/" + len + ")");
            }
            offset += n;
        }
        return buf;
    }

    // ==================== getters ====================

    public String getIp() { return ip; }
    public int getPort() { return port; }
}
