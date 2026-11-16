package com.warehouse.wcs.plc.modbus;

import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcp;
import com.warehouse.wcs.plc.core.ConnectionBackoff;
import com.warehouse.wcs.plc.core.PlcReliabilityConfig;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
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
    /** 按设备隔离的连接锁——避免一台设备建连阻塞其他设备（原 synchronized 是类级锁） */
    private final ConcurrentHashMap<String, Object> connectLocks = new ConcurrentHashMap<>();
    /** 连接退避器：设备离线时不再每次读写都发起真实 TCP 连接 */
    private final ConnectionBackoff backoff;

    public ModbusConnectionManager(PlcDeviceService deviceService, PlcReliabilityConfig reliability) {
        this.deviceService = deviceService;
        this.backoff = reliability.newBackoff();
    }

    public ModbusTcp getOrConnect(String deviceCode) {
        ModbusTcp client = connections.get(deviceCode);
        if (client != null && client.checkConnected()) {
            return client;
        }
        // 退避窗口内快速失败：不发起 TCP 连接，避免连接风暴把 IO 线程拖死
        long now = System.currentTimeMillis();
        if (backoff.isBlocked(deviceCode, now)) {
            throw new IllegalStateException(String.format(
                    "PLC 连接退避中 device=%s 距下次重试 %dms 上次错误: %s",
                    deviceCode, backoff.remainingMs(deviceCode, now), backoff.lastError(deviceCode)));
        }
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) {
            throw new IllegalArgumentException("PLC 设备不存在: " + deviceCode);
        }
        return createAndConnect(dev);
    }

    // ==================== 连接管理（与 S7ConnectionManager 对称） ====================

    /**
     * 人工连接：不受退避窗口限制（现场点"重连"必须立即生效）。
     */
    public void connect(String deviceCode) {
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

    private ModbusTcp createAndConnect(PlcDeviceEntity dev) {
        String code = dev.getDeviceCode();
        Object lock = connectLocks.computeIfAbsent(code, k -> new Object());
        synchronized (lock) {
            // 双检：等锁期间可能已被其他线程连上
            ModbusTcp existing = connections.get(code);
            if (existing != null && existing.checkConnected()) {
                return existing;
            }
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
                connections.put(code, client);
                lastError.remove(code);
                backoff.onSuccess(code);
                log.info("Modbus 连接成功: device={}, ip={}:{}, unitId={}", code, dev.getIp(), port, unitId);
                return client;
            } catch (Exception e) {
                lastError.put(code, e.getMessage());
                long wait = backoff.onFailure(code, e.getMessage(), System.currentTimeMillis());
                log.error("Modbus 连接失败: device={} -> {}（连续 {} 次，{}ms 内不再重试）",
                        code, e.getMessage(), backoff.failStreak(code), wait);
                throw new RuntimeException("Modbus 连接失败: " + code + " -> " + e.getMessage(), e);
            }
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
        // 主动断开后清空退避，使后续重连立即可行
        backoff.onSuccess(deviceCode);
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
}
