package com.warehouse.wcs.plc.modbus;

import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcp;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Modbus TCP 连接管理器（RFID 读写器专用，标准 MBAP 头协议）。
 *
 * <p>以 deviceCode 为键维护 {@link ModbusTcp}（iot-communication，标准 Modbus TCP / MBAP 头）实例，
 * 与 {@link ModbusConnectionManager} 对等。
 *
 * <p>协议说明：厂家文档（docs/modbus模式开发指南.docx）的寄存器/功能码部分有效，
 * 但实测设备对外提供的是<b>标准 Modbus TCP（MBAP 头）</b>服务而非 RTU-over-TCP：
 * 对 MBAP 请求正常响应（如读 0x0000 返回设备地址 0x02），对 RTU 裸帧（无 MBAP 头）不响应并断开连接。
 * 因此本管理器承载 iot-communication 标准 MBAP 客户端。
 *
 * <p>懒连接 + 断线自动重连（客户端内置 {@code setEnableReconnect(true)}）。
 * 设备连接参数从 t_plc_device 读取：ip / port / modbusUnitId / connectTimeout / receiveTimeout。
 *
 * <p>RFID 读写器默认设备地址 0x02（协议文档），端口默认 502，均可通过设备配置覆盖。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ModbusRfidConnectionManager {

    private static final Logger log = LoggerFactory.getLogger(ModbusRfidConnectionManager.class);

    /** RFID 读写器默认设备地址 */
    public static final int DEFAULT_UNIT_ID = 0x02;

    private final PlcDeviceService deviceService;
    private final ConcurrentHashMap<String, ModbusTcp> connections = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> lastError = new ConcurrentHashMap<>();

    /** 仿真模式开关（--spring.profiles.active=simulator + wcs.simulation.enabled=true 时由 application-simulator.yml 注入） */
    @Value("${wcs.simulation.enabled:false}")
    private boolean simulationEnabled;

    public ModbusRfidConnectionManager(PlcDeviceService deviceService) {
        this.deviceService = deviceService;
    }

    /**
     * 获取（或懒创建）设备的 Modbus TCP 客户端。
     *
     * <p>线程安全：整个检查-创建流程加锁，保证同一设备任何时刻最多只有一个
     * {@link ModbusTcp} 实例返回给调用方。gate 判向轮询与 auto 盘点轮询
     * 并发调用时共享同一条连接，请求经 {@link ModbusTcp#getObjLock()} 串行，
     * 避免对半双工设备产生多连接并发请求导致设备断开（EOF）。
     *
     * @param deviceCode 设备编码
     * @return 已连接的客户端（若断线会自动重连）
     */
    public synchronized ModbusTcp getOrConnect(String deviceCode) {
        ModbusTcp client = connections.get(deviceCode);
        if (client != null && client.checkConnected()) {
            return client;
        }
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) {
            throw new IllegalArgumentException("PLC 设备不存在: " + deviceCode);
        }
        return createAndConnect(dev);
    }

    /**
     * 主动连接指定设备。
     * 仅接受协议为 RFID_MODBUS（或后续兼容的 RFID 变体）的设备，避免误连。
     */
    public synchronized void connect(String deviceCode) {
        if (connections.containsKey(deviceCode) && connections.get(deviceCode).checkConnected()) {
            return;
        }
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) {
            throw new IllegalArgumentException("PLC 设备不存在: " + deviceCode);
        }
        if (!isSupportedProtocol(dev.getProtocol())) {
            log.warn("设备 {} 协议为 {}，非 RFID_MODBUS，跳过 RFID Modbus 连接", deviceCode, dev.getProtocol());
            return;
        }
        createAndConnect(dev);
    }

    /**
     * 连接所有启用的 RFID_MODBUS 设备。
     *
     * @return deviceCode → "connected" / "failed: ..."
     */
    public Map<String, Object> connectAllEnabled() {
        Map<String, Object> result = new LinkedHashMap<>();
        for (PlcDeviceEntity dev : deviceService.listAll()) {
            if (Boolean.FALSE.equals(dev.getEnabled())) {
                continue;
            }
            if (!isSupportedProtocol(dev.getProtocol())) {
                continue;
            }
            try {
                createAndConnect(dev);
                result.put(dev.getDeviceCode(), "connected");
            } catch (Exception e) {
                result.put(dev.getDeviceCode(), "failed: " + e.getMessage());
            }
        }
        return result;
    }

    public void reconnect(String deviceCode) {
        disconnect(deviceCode);
        connect(deviceCode);
    }

    private synchronized ModbusTcp createAndConnect(PlcDeviceEntity dev) {
        String deviceCode = dev.getDeviceCode();
        // 幂等：并发调用方可能在加锁等待期间已建好连接，直接复用，避免同设备多连接
        ModbusTcp existing = connections.get(deviceCode);
        if (existing != null && existing.checkConnected()) {
            return existing;
        }
        int unitId = dev.getModbusUnitId() != null ? dev.getModbusUnitId() : DEFAULT_UNIT_ID;
        int port = dev.getPort() != null ? dev.getPort() : 502;
        int connectTimeout = dev.getConnectTimeout() != null ? dev.getConnectTimeout() : 3000;
        int readTimeout = dev.getReceiveTimeout() != null ? dev.getReceiveTimeout() : 3000;

        String ip = resolveConnectIp(dev);
        ModbusTcp client = new ModbusTcp(unitId, ip, port);
        client.setConnectTimeout(connectTimeout);
        client.setReceiveTimeout(readTimeout);
        client.setEnableReconnect(true);
        try {
            client.connect();
            connections.put(deviceCode, client);
            lastError.remove(deviceCode);
            log.info("RFID Modbus 连接成功: device={}, ip={}:{}, unitId=0x{}",
                    deviceCode, ip, port, Integer.toHexString(unitId));
            return client;
        } catch (Exception e) {
            lastError.put(deviceCode, e.getMessage());
            log.error("RFID Modbus 连接失败: device={} -> {}", deviceCode, e.getMessage());
            throw new RuntimeException("RFID Modbus 连接失败: " + deviceCode + " -> " + e.getMessage(), e);
        }
    }

    public void disconnect(String deviceCode) {
        ModbusTcp c = connections.remove(deviceCode);
        if (c != null) {
            try {
                c.close();
            } catch (Exception ignored) {
            }
        }
        lastError.remove(deviceCode);
    }

    public boolean isConnected(String deviceCode) {
        ModbusTcp c = connections.get(deviceCode);
        return c != null && c.checkConnected();
    }

    /**
     * 连接状态总览（仅 RFID_MODBUS 设备）。
     */
    public Map<String, Object> status() {
        Map<String, Object> result = new LinkedHashMap<>();
        for (PlcDeviceEntity dev : deviceService.listAll()) {
            if (!isSupportedProtocol(dev.getProtocol())) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("deviceCode", dev.getDeviceCode());
            item.put("ip", dev.getIp());
            item.put("port", dev.getPort() != null ? dev.getPort() : 502);
            item.put("connected", isConnected(dev.getDeviceCode()));
            item.put("lastError", lastError.get(dev.getDeviceCode()));
            result.put(dev.getDeviceCode(), item);
        }
        return result;
    }

    /**
     * 解析连接地址。
     *
     * <ul>
     *   <li>仿真模式（wcs.simulation.enabled=true）：强制 127.0.0.1，连接
     *       {@link com.warehouse.wcs.plc.sim.VirtualDeviceBootstrapper} 在进程内启动的
     *       虚拟设备端点（端口沿用设备配置），忽略 t_plc_device 配置的真实 IP。</li>
     *   <li>非仿真模式：使用 t_plc_device 配置的真实设备 IP。</li>
     * </ul>
     */
    private String resolveConnectIp(PlcDeviceEntity dev) {
        if (simulationEnabled) {
            log.info("仿真模式：RFID 设备 {} 连接本机虚拟端点 127.0.0.1:{}（配置 ip={} 被忽略）",
                    dev.getDeviceCode(), dev.getPort() != null ? dev.getPort() : 502, dev.getIp());
            return "127.0.0.1";
        }
        return dev.getIp();
    }

    // ==================== 静态工具 ====================

    /**
     * 测试自定义 Modbus TCP 连通性。
     */
    public static boolean testConnect(String ip, int port, int timeout) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(ip, port), timeout);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isSupportedProtocol(String protocol) {
        return protocol != null
                && ("RFID_MODBUS".equalsIgnoreCase(protocol)
                || "RFID_MODBUS_TCP".equalsIgnoreCase(protocol));
    }
}
