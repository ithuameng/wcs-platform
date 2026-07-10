package com.warehouse.wcs.plc.s7.core;

import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcp;
import com.warehouse.wcs.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.s7.service.PlcDeviceService;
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
}
