package com.warehouse.wcs.plc.modbus;

import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcp;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Modbus TCP 连接管理器（连接池 / 注册中心）
 *
 * 与 S7ConnectionManager 对等：以 deviceCode 为键维护 ModbusTcp 实例，懒连接 + 断线重连。
 * 从 t_plc_device 读取 ip/port/modbusUnitId（protocol=MODBUS_TCP 的设备）。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ModbusConnectionManager {

    private static final Logger log = LoggerFactory.getLogger(ModbusConnectionManager.class);

    private final PlcDeviceService deviceService;
    private final ConcurrentHashMap<String, ModbusTcp> connections = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> lastError = new ConcurrentHashMap<>();

    public ModbusConnectionManager(PlcDeviceService deviceService) {
        this.deviceService = deviceService;
    }

    public ModbusTcp getOrConnect(String deviceCode) {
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

    // ==================== 连接管理（与 S7ConnectionManager 对称） ====================

    public synchronized void connect(String deviceCode) {
        if (connections.containsKey(deviceCode) && connections.get(deviceCode).checkConnected()) {
            return;
        }
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) {
            throw new IllegalArgumentException("PLC 设备不存在: " + deviceCode);
        }
        // 非 MODBUS_TCP 设备不应由本管理器连接，避免误连
        if (!"MODBUS_TCP".equalsIgnoreCase(dev.getProtocol())) {
            log.warn("设备 {} 协议为 {}，非 MODBUS_TCP，跳过 Modbus 连接", deviceCode, dev.getProtocol());
            return;
        }
        createAndConnect(dev);
    }

    public void reconnect(String deviceCode) {
        disconnect(deviceCode);
        connect(deviceCode);
    }

    /** 连接所有 MODBUS_TCP 且 enabled 的设备（启动时或手动调用） */
    public Map<String, Object> connectAllEnabled() {
        Map<String, Object> result = new LinkedHashMap<>();
        for (PlcDeviceEntity dev : deviceService.listAll()) {
            if (Boolean.FALSE.equals(dev.getEnabled())) {
                continue;
            }
            if (!"MODBUS_TCP".equalsIgnoreCase(dev.getProtocol())) {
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

    private synchronized ModbusTcp createAndConnect(PlcDeviceEntity dev) {
        int unitId = dev.getModbusUnitId() != null ? dev.getModbusUnitId() : 1;
        int port = dev.getPort() != null ? dev.getPort() : 502;
        ModbusTcp client = new ModbusTcp(unitId, dev.getIp(), port);
        if (dev.getConnectTimeout() != null) {
            client.setConnectTimeout(dev.getConnectTimeout());
        }
        if (dev.getReceiveTimeout() != null) {
            client.setReceiveTimeout(dev.getReceiveTimeout());
        }
        client.setEnableReconnect(true);
        try {
            client.connect();
            connections.put(dev.getDeviceCode(), client);
            lastError.remove(dev.getDeviceCode());
            log.info("Modbus 连接成功: device={}, ip={}:{}, unitId={}", dev.getDeviceCode(), dev.getIp(), port, unitId);
            return client;
        } catch (Exception e) {
            lastError.put(dev.getDeviceCode(), e.getMessage());
            log.error("Modbus 连接失败: device={} -> {}", dev.getDeviceCode(), e.getMessage());
            throw new RuntimeException("Modbus 连接失败: " + dev.getDeviceCode() + " -> " + e.getMessage(), e);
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

    public Map<String, Object> status() {
        Map<String, Object> result = new LinkedHashMap<>();
        for (PlcDeviceEntity dev : deviceService.listAll()) {
            if (!"MODBUS_TCP".equalsIgnoreCase(dev.getProtocol())) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("deviceCode", dev.getDeviceCode());
            item.put("ip", dev.getIp());
            item.put("connected", isConnected(dev.getDeviceCode()));
            item.put("lastError", lastError.get(dev.getDeviceCode()));
            result.put(dev.getDeviceCode(), item);
        }
        return result;
    }

    // ==================== IO 模块扩展方法（产品化新增） ====================

    /**
     * 临时注册设备（不从 DB 查询，用于 IO 模块的动态连接）。
     * 用于 ping/raw/status 等操作，使用完毕后应调用 disconnect。
     */
    public void registerDevice(String ip, int port, int connectTimeout, int readTimeout) {
        String key = "ADR_" + ip + ":" + port;
        if (connections.containsKey(key) && connections.get(key).checkConnected()) {
            return;
        }
        ModbusTcp client = new ModbusTcp(1, ip, port);
        client.setConnectTimeout(connectTimeout);
        client.setReceiveTimeout(readTimeout);
        client.setEnableReconnect(true);
        try {
            client.connect();
            connections.put(key, client);
        } catch (Exception e) {
            log.warn("Modbus临时注册失败 {}:{} — {}", ip, port, e.getMessage());
        }
    }

    /**
     * 连接并获取 ModbusTcp（用于 IoModuleDriver）。
     */
    public ModbusTcp connectAndGetModbusTcp(String deviceCode) {
        return getOrConnect(deviceCode);
    }

    // ==================== 静态工具方法 ====================

    /**
     * 测试 Modbus TCP 连通性。
     */
    public static boolean testConnect(String ip, int port, int timeout) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(ip, port), timeout);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 读取离散输入（功能码 02），返回 int 数组。
     */
    public static int[] readDiscreteInputs(String ip, int port, int unitId, int offset, int count) {
        ModbusTcp client = new ModbusTcp(unitId, ip, port);
        client.setConnectTimeout(2000);
        client.setReceiveTimeout(2000);
        try {
            client.connect();
            List<Boolean> bits = client.readDiscreteInput(unitId, offset, count);
            int[] result = new int[count];
            for (int i = 0; i < count; i++) {
                result[i] = (i < bits.size() && Boolean.TRUE.equals(bits.get(i))) ? 1 : 0;
            }
            return result;
        } finally {
            try { client.close(); } catch (Exception ignored) {}
        }
    }

    /**
     * 读取离散输入（功能码 02），返回 boolean 数组。
     */
    public static boolean[] readDiscreteInputsBoolArr(String ip, int port, int unitId, int offset, int count) {
        ModbusTcp client = new ModbusTcp(unitId, ip, port);
        client.setConnectTimeout(2000);
        client.setReceiveTimeout(2000);
        try {
            client.connect();
            List<Boolean> list = client.readDiscreteInput(unitId, offset, count);
            boolean[] result = new boolean[count];
            for (int i = 0; i < count; i++) {
                result[i] = i < list.size() && Boolean.TRUE.equals(list.get(i));
            }
            return result;
        } finally {
            try { client.close(); } catch (Exception ignored) {}
        }
    }
}
