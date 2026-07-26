package com.warehouse.wcs.plc.s7;

import com.github.xingshuangs.iot.protocol.s7.enums.EPlcType;
import com.github.xingshuangs.iot.protocol.s7.service.S7PLC;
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
 * S7 连接管理器（连接池 / 注册中心）
 *
 * 职责：
 *   1. 以 deviceCode 为键，维护 S7PLC 连接实例的缓存（懒连接）。
 *   2. 提供 connect / disconnect / reconnect / isConnected，并对连接失败做容错。
 *   3. 断线自动重连（依赖 iot-communication 的 setEnableReconnect）。
 *
 * 设计说明：本类使用普通 HashMap 字段（非 @Bean），因此不是 @Configuration 也不会产生
 * 之前那种"自引用循环依赖"问题；用 @Component 即可。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class S7ConnectionManager {

    private static final Logger log = LoggerFactory.getLogger(S7ConnectionManager.class);

    private final PlcDeviceService deviceService;

    /** deviceCode → S7PLC 连接 */
    private final ConcurrentHashMap<String, S7PLC> connections = new ConcurrentHashMap<>();

    /** deviceCode → 最近一次连接错误信息 */
    private final ConcurrentHashMap<String, String> lastError = new ConcurrentHashMap<>();

    public S7ConnectionManager(PlcDeviceService deviceService) {
        this.deviceService = deviceService;
    }

    // ==================== 连接获取 ====================

    /**
     * 获取连接：已存在且已连通则直接返回；否则按设备配置创建并连接。
     */
    public S7PLC getOrConnect(String deviceCode) {
        S7PLC plc = connections.get(deviceCode);
        if (plc != null && plc.checkConnected()) {
            return plc;
        }
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) {
            throw new IllegalArgumentException("PLC 设备不存在: " + deviceCode);
        }
        return createAndConnect(dev);
    }

    // ==================== 连接管理 ====================

    public synchronized void connect(String deviceCode) {
        if (connections.containsKey(deviceCode) && connections.get(deviceCode).checkConnected()) {
            return;
        }
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) {
            throw new IllegalArgumentException("PLC 设备不存在: " + deviceCode);
        }
        createAndConnect(dev);
    }

    public synchronized void disconnect(String deviceCode) {
        S7PLC plc = connections.remove(deviceCode);
        if (plc != null) {
            try {
                plc.close();
            } catch (Exception e) {
                log.warn("断开 PLC 连接异常 device={}: {}", deviceCode, e.getMessage());
            }
        }
        lastError.remove(deviceCode);
    }

    public void reconnect(String deviceCode) {
        disconnect(deviceCode);
        connect(deviceCode);
    }

    /** 连接所有 enabled=1 的设备（启动时或手动调用） */
    public Map<String, Object> connectAllEnabled() {
        Map<String, Object> result = new LinkedHashMap<>();
        for (PlcDeviceEntity dev : deviceService.listAll()) {
            if (Boolean.FALSE.equals(dev.getEnabled())) {
                continue;
            }
            // 本管理器只负责 S7 设备，MODBUS_TCP 交由 ModbusConnectionManager，避免误连
            if ("MODBUS_TCP".equalsIgnoreCase(dev.getProtocol())) {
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

    public boolean isConnected(String deviceCode) {
        S7PLC plc = connections.get(deviceCode);
        return plc != null && plc.checkConnected();
    }

    /** 全部设备连接状态 */
    public Map<String, Object> status() {
        Map<String, Object> result = new LinkedHashMap<>();
        for (PlcDeviceEntity dev : deviceService.listAll()) {
            // 与 connectAllEnabled 保持一致：状态只展示 S7 设备
            if ("MODBUS_TCP".equalsIgnoreCase(dev.getProtocol())) {
                continue;
            }
            String code = dev.getDeviceCode();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("deviceCode", code);
            item.put("ip", dev.getIp());
            item.put("connected", isConnected(code));
            item.put("lastError", lastError.get(code));
            result.put(code, item);
        }
        return result;
    }

    // ==================== 内部 ====================

    private synchronized S7PLC createAndConnect(PlcDeviceEntity dev) {
        EPlcType pt = toPlcType(dev.getPlcType());
        int rack = dev.getRack() != null ? dev.getRack() : pt.getRack();
        int slot = dev.getSlot() != null ? dev.getSlot() : pt.getSlot();
        int port = dev.getPort() != null ? dev.getPort() : 102;

        S7PLC plc = new S7PLC(pt, dev.getIp(), port, rack, slot);
        if (dev.getConnectTimeout() != null) {
            plc.setConnectTimeout(dev.getConnectTimeout());
        }
        if (dev.getReceiveTimeout() != null) {
            plc.setReceiveTimeout(dev.getReceiveTimeout());
        }
        plc.setEnableReconnect(true);
        try {
            plc.connect();
            connections.put(dev.getDeviceCode(), plc);
            lastError.remove(dev.getDeviceCode());
            log.info("PLC 连接成功: device={}, ip={}:{}, rack={}, slot={}",
                    dev.getDeviceCode(), dev.getIp(), port, rack, slot);
            return plc;
        } catch (Exception e) {
            String msg = e.getMessage();
            lastError.put(dev.getDeviceCode(), msg);
            log.error("PLC 连接失败: device={}, ip={}:{} -> {}", dev.getDeviceCode(), dev.getIp(), port, msg);
            throw new RuntimeException("PLC 连接失败: " + dev.getDeviceCode() + " -> " + msg, e);
        }
    }

    /** 设备型号字符串 → EPlcType */
    private EPlcType toPlcType(String type) {
        if (type == null) {
            return EPlcType.S1200;
        }
        switch (type.trim().toUpperCase().replace("-", "").replace("_", "").replace(" ", "")) {
            case "S71200":     return EPlcType.S1200;
            case "S71500":     return EPlcType.S1500;
            case "S7300":      return EPlcType.S300;
            case "S7400":      return EPlcType.S400;
            case "S7200":      return EPlcType.S200;
            case "S7200SMART": return EPlcType.S200_SMART;
            default:
                log.warn("未知 PLC 型号 '{}'，默认按 S7-1200 处理", type);
                return EPlcType.S1200;
        }
    }
}
