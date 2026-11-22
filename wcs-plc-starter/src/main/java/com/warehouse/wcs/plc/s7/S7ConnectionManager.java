package com.warehouse.wcs.plc.s7;

import com.github.xingshuangs.iot.protocol.s7.enums.EPlcType;
import com.github.xingshuangs.iot.protocol.s7.service.S7PLC;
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

    /** 按设备隔离的连接锁——避免一台设备建连阻塞其他设备（原 synchronized 是类级锁） */
    private final ConcurrentHashMap<String, Object> connectLocks = new ConcurrentHashMap<>();

    /** 连接退避器：设备离线时不再每次读写都发起真实 TCP 连接 */
    private final ConnectionBackoff backoff;

    public S7ConnectionManager(PlcDeviceService deviceService, PlcReliabilityConfig reliability) {
        this.deviceService = deviceService;
        this.backoff = reliability.newBackoff();
    }

    // ==================== 连接获取 ====================

    /**
     * 获取连接：已存在且已连通则直接返回；否则按设备配置创建并连接。
     *
     * <p>退避窗口内不发起真实连接，直接快速失败——避免离线设备把轮询线程拖死。
     */
    public S7PLC getOrConnect(String deviceCode) {
        S7PLC plc = connections.get(deviceCode);
        if (plc != null && plc.checkConnected()) {
            return plc;
        }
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

    // ==================== 连接管理 ====================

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
        createAndConnect(dev);
    }

    public void disconnect(String deviceCode) {
        S7PLC plc = connections.remove(deviceCode);
        if (plc != null) {
            try {
                plc.close();
            } catch (Exception e) {
                log.warn("断开 PLC 连接异常 device={}: {}", deviceCode, e.getMessage());
            }
        }
        lastError.remove(deviceCode);
        // 主动断开后清空退避，使后续重连立即可行
        backoff.onSuccess(deviceCode);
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
            // 本管理器只负责 S7 设备，其它协议交由各自管理器，避免误连
            if (dev.getProtocol() != null && !"S7".equalsIgnoreCase(dev.getProtocol())) {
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
            if (dev.getProtocol() != null && !"S7".equalsIgnoreCase(dev.getProtocol())) {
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

    private S7PLC createAndConnect(PlcDeviceEntity dev) {
        String code = dev.getDeviceCode();
        Object lock = connectLocks.computeIfAbsent(code, k -> new Object());
        synchronized (lock) {
            // 双检：等锁期间可能已被其他线程连上
            S7PLC existing = connections.get(code);
            if (existing != null && existing.checkConnected()) {
                return existing;
            }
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
                connections.put(code, plc);
                lastError.remove(code);
                backoff.onSuccess(code);
                log.info("PLC 连接成功: device={}, ip={}:{}, rack={}, slot={}",
                        code, dev.getIp(), port, rack, slot);
                return plc;
            } catch (Exception e) {
                String msg = e.getMessage();
                lastError.put(code, msg);
                long wait = backoff.onFailure(code, msg, System.currentTimeMillis());
                log.error("PLC 连接失败: device={}, ip={}:{} -> {}（连续 {} 次，{}ms 内不再重试）",
                        code, dev.getIp(), port, msg, backoff.failStreak(code), wait);
                throw new RuntimeException("PLC 连接失败: " + code + " -> " + msg, e);
            }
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
