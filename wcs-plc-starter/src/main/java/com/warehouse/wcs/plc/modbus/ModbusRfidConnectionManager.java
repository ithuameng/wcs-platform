package com.warehouse.wcs.plc.modbus;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 自定义 Modbus TCP 连接管理器（RFID 读写器专用）。
 *
 * <p>与 {@link ModbusConnectionManager} 对等：以 deviceCode 为键维护 {@link ModbusTcpClient} 实例。
 * 区别在于本管理器承载的是「RTU 帧 + TCP 传输 + CRC16」的自定义帧格式客户端，
 * 而 {@link ModbusConnectionManager} 承载 iot-communication 标准 MBAP 头 Modbus TCP。
 *
 * <p>懒连接 + 断线自动重连（{@link ModbusTcpClient#readRegisters} 等操作内部已做一次重连兜底）。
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
    private final ConcurrentHashMap<String, ModbusTcpClient> connections = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> lastError = new ConcurrentHashMap<>();

    public ModbusRfidConnectionManager(PlcDeviceService deviceService) {
        this.deviceService = deviceService;
    }

    /**
     * 获取（或懒创建）设备的 Modbus TCP 客户端。
     *
     * @param deviceCode 设备编码
     * @return 已连接的客户端（若断线会自动重连）
     */
    public ModbusTcpClient getOrConnect(String deviceCode) {
        ModbusTcpClient client = connections.get(deviceCode);
        if (client != null && client.isConnected()) {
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
        if (connections.containsKey(deviceCode) && connections.get(deviceCode).isConnected()) {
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

    private synchronized ModbusTcpClient createAndConnect(PlcDeviceEntity dev) {
        String deviceCode = dev.getDeviceCode();
        int unitId = dev.getModbusUnitId() != null ? dev.getModbusUnitId() : DEFAULT_UNIT_ID;
        int port = dev.getPort() != null ? dev.getPort() : 502;
        int connectTimeout = dev.getConnectTimeout() != null ? dev.getConnectTimeout() : 3000;
        int readTimeout = dev.getReceiveTimeout() != null ? dev.getReceiveTimeout() : 3000;

        ModbusTcpClient client = new ModbusTcpClient(unitId, dev.getIp(), port, connectTimeout, readTimeout);
        try {
            client.connect();
            connections.put(deviceCode, client);
            lastError.remove(deviceCode);
            log.info("RFID Modbus 连接成功: device={}, ip={}:{}, unitId=0x{}",
                    deviceCode, dev.getIp(), port, Integer.toHexString(unitId));
            return client;
        } catch (Exception e) {
            lastError.put(deviceCode, e.getMessage());
            log.error("RFID Modbus 连接失败: device={} -> {}", deviceCode, e.getMessage());
            throw new RuntimeException("RFID Modbus 连接失败: " + deviceCode + " -> " + e.getMessage(), e);
        }
    }

    public void disconnect(String deviceCode) {
        ModbusTcpClient c = connections.remove(deviceCode);
        if (c != null) {
            try {
                c.close();
            } catch (Exception ignored) {
            }
        }
        lastError.remove(deviceCode);
    }

    public boolean isConnected(String deviceCode) {
        ModbusTcpClient c = connections.get(deviceCode);
        return c != null && c.isConnected();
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
