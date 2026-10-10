package com.warehouse.wcs.plc.rfid;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * RFID 读写器 GPO 声光输出客户端（IOSET 指令，非 Modbus 写寄存器）。
 *
 * <p>实测（2026-10-10，抓包 + 实机验证）：该 RFID 读写器 GPO 真正控制命令是 IOSET
 * （自定义 TCP 文本帧），写 Modbus 寄存器 {@code 0x0082} 仅回显、不驱动物理输出。
 * IOSET 帧格式（8 字节，无空格）：
 * <pre>
 *   "IOSET" (0x49 0x4F 0x53 0x45 0x54) + 0x01 + 通道号(1~4) + 值(0=低 1=高)
 *   例：GPO1 高 = 49 4F 53 45 54 01 01 01
 *       GPO2 高 = 49 4F 53 45 54 01 02 01
 * </pre>
 * 设备响应 {@code IOSETOK}（ASCII，无结束符）。
 *
 * <p>连接约束（实测）：设备为<b>单连接单命令</b>模式——同一连接发第二条命令会被设备
 * 中止（WinError 10053）。因此每条命令使用独立短连接（与 ReaderManager 行为一致），
 * 连接建立后命令即被处理，无需握手。
 *
 * <p>线程安全：方法级短连接，天然线程安全；内部串行重试由调用方（判向状态机）保证，
 * 单台设备同一时刻最多一个判向完成，不会并发。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RfidIosetClient {

    private static final Logger log = LoggerFactory.getLogger(RfidIosetClient.class);
    /** IOSET 指令前缀（含命令号 0x01）："IOSET" + 0x01，共 6 字节 */
    private static final byte[] IOSET_PREFIX = {
            0x49, 0x4F, 0x53, 0x45, 0x54, 0x01
    };
    /** 设备成功响应字节流："IOSETOK" */
    private static final byte[] IOSET_OK = "IOSETOK".getBytes(StandardCharsets.US_ASCII);
    /** 默认连接/读超时(ms)，设备表未配置时使用 */
    private static final int DEFAULT_TIMEOUT_MS = 2000;
    /** 默认端口，设备表未配置时使用 */
    private static final int DEFAULT_PORT = 8080;

    private final PlcDeviceService deviceService;

    public RfidIosetClient(PlcDeviceService deviceService) {
        this.deviceService = deviceService;
    }

    /**
     * 设置 GPO 通道电平。
     *
     * @param deviceCode 设备编码（连接参数 ip/port 从 t_plc_device 读取）
     * @param channel    通道号 1~4（现场接线：1=警告灯/红灯，2=绿灯）
     * @param on         true=高电平（亮），false=低电平（灭）
     * @return true=设备响应 IOSETOK；false=失败（网络异常/响应不符）
     */
    public boolean write(String deviceCode, int channel, boolean on) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) {
            log.warn("RFID IOSET 跳过：设备不存在 device={}", deviceCode);
            return false;
        }
        if (dev.getIp() == null || dev.getIp().isBlank()) {
            log.warn("RFID IOSET 跳过：设备未配置 IP device={}", deviceCode);
            return false;
        }
        int port = dev.getPort() != null ? dev.getPort() : DEFAULT_PORT;
        int timeout = dev.getReceiveTimeout() != null ? dev.getReceiveTimeout() : DEFAULT_TIMEOUT_MS;
        return write(dev.getIp(), port, timeout, channel, on);
    }

    /**
     * 底层实现：独立短连接发送 IOSET 指令并校验 IOSETOK。
     */
    private boolean write(String ip, int port, int timeoutMs, int channel, boolean on) {
        byte[] cmd = Arrays.copyOf(IOSET_PREFIX, 8);
        cmd[6] = (byte) (channel & 0xFF);
        cmd[7] = (byte) (on ? 1 : 0);
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(ip, port), timeoutMs);
            s.setSoTimeout(timeoutMs);
            OutputStream out = s.getOutputStream();
            out.write(cmd);
            out.flush();
            InputStream in = s.getInputStream();
            byte[] buf = new byte[32];
            int n = in.read(buf);
            byte[] resp = Arrays.copyOf(buf, Math.max(0, n));
            boolean ok = Arrays.equals(resp, IOSET_OK);
            if (!ok) {
                log.warn("RFID IOSET 响应异常 {}:{} ch={} on={} resp={}",
                        ip, port, channel, on, resp.length == 0 ? "(空)" : new String(resp, StandardCharsets.US_ASCII));
            }
            return ok;
        } catch (Exception e) {
            log.warn("RFID IOSET 发送失败 {}:{} ch={} on={}: {}", ip, port, channel, on, e.getMessage());
            return false;
        }
    }
}
