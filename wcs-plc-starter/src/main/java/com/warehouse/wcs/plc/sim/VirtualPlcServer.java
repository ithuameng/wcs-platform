package com.warehouse.wcs.plc.sim;

import com.warehouse.wcs.plc.enums.PlcDataType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 虚拟 PLC 服务器注册中心与统一门面。
 *
 * <p>以 deviceCode 为键管理 {@link PlcSimEndpoint}，提供启停/重启/读写的统一入口，
 * 供信号引擎、REST 端点与故障注入复用。仅在仿真模式且 PLC 模块启用时创建。
 *
 * <p>注意：本类只负责「进程内的协议服务器」，不替代真实驱动。驱动栈
 * （DriverRegistry/PlcIoRouter/PlcPollEngine）通过 127.0.0.1 连到本类管理的服务器，
 * 与连真实 PLC 完全一致。
 */
@Component
@ConditionalOnExpression("${wcs.simulation.enabled:false} && ${wcs.plc.enabled:true}")
public class VirtualPlcServer {

    private static final Logger log = LoggerFactory.getLogger(VirtualPlcServer.class);

    private final ConcurrentHashMap<String, PlcSimEndpoint> endpoints = new ConcurrentHashMap<>();

    // ==================== 注册 ====================

    public void register(PlcSimEndpoint endpoint) {
        endpoints.put(endpoint.getDeviceCode(), endpoint);
        log.info("[VirtualPlcServer] 已注册虚拟PLC设备 {} ({}, port={})",
                endpoint.getDeviceCode(), endpoint.getProtocol(), endpoint.getPort());
    }

    public void unregister(String deviceCode) {
        PlcSimEndpoint ep = endpoints.remove(deviceCode);
        if (ep != null) {
            ep.stop();
        }
    }

    // ==================== 启停 / 故障注入 ====================

    public boolean isAlive(String deviceCode) {
        PlcSimEndpoint ep = endpoints.get(deviceCode);
        return ep != null && ep.isAlive();
    }

    public void start(String deviceCode) {
        PlcSimEndpoint ep = endpoints.get(deviceCode);
        if (ep == null) {
            throw new IllegalArgumentException("虚拟PLC设备不存在: " + deviceCode);
        }
        ep.start();
    }

    public void stop(String deviceCode) {
        PlcSimEndpoint ep = endpoints.get(deviceCode);
        if (ep == null) {
            throw new IllegalArgumentException("虚拟PLC设备不存在: " + deviceCode);
        }
        ep.stop();
        log.info("[VirtualPlcServer] 已停止虚拟PLC设备 {}，驱动将读到断连", deviceCode);
    }

    public void restart(String deviceCode) {
        PlcSimEndpoint ep = endpoints.get(deviceCode);
        if (ep == null) {
            throw new IllegalArgumentException("虚拟PLC设备不存在: " + deviceCode);
        }
        ep.restart();
    }

    public void restartAll() {
        for (PlcSimEndpoint ep : endpoints.values()) {
            try {
                ep.restart();
            } catch (Exception e) {
                log.warn("[VirtualPlcServer] 重启 {} 失败: {}", ep.getDeviceCode(), e.getMessage());
            }
        }
    }

    public void stopAll() {
        for (PlcSimEndpoint ep : endpoints.values()) {
            try {
                ep.stop();
            } catch (Exception e) {
                log.warn("[VirtualPlcServer] 停止 {} 失败: {}", ep.getDeviceCode(), e.getMessage());
            }
        }
    }

    // ==================== 读写（信号引擎 / REST 用） ====================

    public Object readValue(String deviceCode, String address, PlcDataType type, Integer strLength) {
        PlcSimEndpoint ep = endpoints.get(deviceCode);
        if (ep == null) {
            throw new IllegalArgumentException("虚拟PLC设备不存在: " + deviceCode);
        }
        return ep.read(address, type, strLength);
    }

    public void writeValue(String deviceCode, String address, PlcDataType type, Object value) {
        PlcSimEndpoint ep = endpoints.get(deviceCode);
        if (ep == null) {
            throw new IllegalArgumentException("虚拟PLC设备不存在: " + deviceCode);
        }
        ep.write(address, type, value);
    }

    // ==================== 手动写入通道锁定（防信号引擎覆盖） ====================

    /** deviceCode → (规范化地址 → 锁定过期时间戳) */
    private final Map<String, Map<String, Long>> manualLocks = new ConcurrentHashMap<>();

    /**
     * 锁定某通道，期间 {@link VirtualSignalEngine} 不再自动覆盖。
     * 每次手动写入调用一次，续期 lockMillis。
     */
    public void lockChannel(String deviceCode, String address, long lockMillis) {
        if (address == null || address.trim().isEmpty()) {
            return;
        }
        String key = address.trim().toUpperCase();
        manualLocks.computeIfAbsent(deviceCode, k -> new ConcurrentHashMap<>())
                   .put(key, System.currentTimeMillis() + lockMillis);
        log.info("[VirtualPlcServer] 通道已锁定(仿真) device={} addr={} 持续{}ms，信号引擎暂停覆盖",
                deviceCode, key, lockMillis);
    }

    /** 通道是否处于手动锁定期（过期自动失效并清理） */
    public boolean isLocked(String deviceCode, String address) {
        if (address == null || address.trim().isEmpty()) {
            return false;
        }
        Map<String, Long> locks = manualLocks.get(deviceCode);
        if (locks == null || locks.isEmpty()) {
            return false;
        }
        String key = address.trim().toUpperCase();
        Long expiry = locks.get(key);
        if (expiry == null) {
            return false;
        }
        if (System.currentTimeMillis() > expiry) {
            locks.remove(key);
            return false;
        }
        return true;
    }

    /** 解除全部手动锁定（恢复自动信号） */
    public void unlockAll(String deviceCode) {
        if (deviceCode == null) {
            manualLocks.clear();
        } else {
            manualLocks.remove(deviceCode);
        }
    }

    // ==================== 查询 ====================

    public PlcSimEndpoint get(String deviceCode) {
        return endpoints.get(deviceCode);
    }

    public List<PlcSimEndpoint> listAll() {
        List<PlcSimEndpoint> list = new ArrayList<>(endpoints.values());
        Collections.sort(list, (a, b) -> a.getDeviceCode().compareTo(b.getDeviceCode()));
        return list;
    }

    /** 设备编码 → 运行状态 */
    public Map<String, Boolean> status() {
        Map<String, Boolean> result = new ConcurrentHashMap<>();
        for (Map.Entry<String, PlcSimEndpoint> e : endpoints.entrySet()) {
            result.put(e.getKey(), e.getValue().isAlive());
        }
        return result;
    }
}
