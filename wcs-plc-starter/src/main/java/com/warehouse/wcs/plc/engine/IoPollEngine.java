package com.warehouse.wcs.plc.engine;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.core.DeviceOfflineDetector;
import com.warehouse.wcs.plc.core.PlcDataEvent;
import com.warehouse.wcs.plc.core.PlcDataPublisher;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.modbus.IoModuleDriver;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * IO 模块轮询引擎（产品化版）。
 *
 * <p>不再硬编码单台设备，而是<b>遍历 t_plc_device 中所有 protocol=MODBUS_IO 的设备</b>，
 * 逐个批量读 8 路离散输入，按通道做边沿检测后发布 {@link PlcDataEvent}。
 * 这样「产品模板(MODBUS_IO) → 设备实例(不同 IP)」新增后即可被自动轮询，无需改代码。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.io-module", name = "enabled", havingValue = "true")
public class IoPollEngine {

    private static final Logger log = LoggerFactory.getLogger(IoPollEngine.class);
    public static final String PROTOCOL = "MODBUS_IO";
    private static final int IO_CHANNELS = 8;

    @Autowired
    private IoModuleDriver ioModuleDriver;
    @Autowired
    private PlcDataPublisher eventPublisher;
    @Autowired
    private PlcDeviceService deviceService;
    @Autowired
    private PlcVariableService variableService;
    @Autowired
    private DeviceOfflineDetector offlineDetector;

    private final long pollIntervalMs = 500;

    private ScheduledExecutorService scheduler;
    /** 每台设备的运行时状态（连接/最近错误/最近轮询时间/最近比特值） */
    private final Map<String, DeviceRuntime> runtime = new ConcurrentHashMap<>();
    /** 每台设备每通道上一次状态（边沿检测） */
    private final Map<String, Map<Integer, Boolean>> lastState = new ConcurrentHashMap<>();
    /** 已断开的设备集合（轮询时跳过） */
    private final Set<String> pausedDevices = ConcurrentHashMap.newKeySet();

    @PostConstruct
    public void start() {
        try {
            scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "io-poll-engine");
                t.setDaemon(true);
                return t;
            });
            scheduler.scheduleAtFixedRate(this::pollAll, 1000, pollIntervalMs, TimeUnit.MILLISECONDS);
            log.info("IO 轮询引擎已启动（扫描全部 protocol={} 设备）", PROTOCOL);
        } catch (Exception e) {
            log.error("IO 轮询引擎启动失败: {}", e.getMessage(), e);
        }
    }

    @PreDestroy
    public void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    /** 返回所有 MODBUS_IO 设备 */
    public List<PlcDeviceEntity> ioDevices() {
        List<PlcDeviceEntity> list = new ArrayList<>();
        for (PlcDeviceEntity d : deviceService.listAll()) {
            if (PROTOCOL.equalsIgnoreCase(d.getProtocol())) {
                list.add(d);
            }
        }
        return list;
    }

    private void pollAll() {
        for (PlcDeviceEntity dev : ioDevices()) {
            if (pausedDevices.contains(dev.getDeviceCode())) {
                continue;
            }
            try {
                pollDevice(dev);
                offlineDetector.onSuccess(dev.getDeviceCode());
            } catch (Exception e) {
                log.warn("IO 设备 {} 轮询异常: {}", dev.getDeviceCode(), e.getMessage());
                DeviceRuntime rt = runtime.computeIfAbsent(dev.getDeviceCode(), k -> new DeviceRuntime());
                rt.connected = false;
                rt.lastError = e.getMessage();
                // 连续失败达到阈值时发布 DeviceOfflineEvent（掉线不再是静默的）
                offlineDetector.onFailure(dev.getDeviceCode(), e.getMessage());
            }
        }
    }

    private void pollDevice(PlcDeviceEntity dev) {
        String deviceCode = dev.getDeviceCode();
        List<PlcVariableEntity> vars = variableService.getByDeviceCode(deviceCode);
        Map<String, Object> result = ioModuleDriver.readVarsBatch(deviceCode, vars);

        @SuppressWarnings("unchecked")
        List<Integer> raw = (List<Integer>) result.get("_raw_bits");
        List<Boolean> bits = new ArrayList<>();
        if (raw != null) {
            for (Integer i : raw) {
                bits.add(i != null && i != 0);
            }
        }

        DeviceRuntime rt = runtime.computeIfAbsent(deviceCode, k -> new DeviceRuntime());
        rt.connected = true;
        rt.lastError = null;
        rt.lastPollTime = System.currentTimeMillis();
        rt.lastBits = bits;

        List<String> stations = ioModuleDriver.getStationMapping(deviceCode);
        Map<Integer, Boolean> prev = lastState.computeIfAbsent(deviceCode, k -> new ConcurrentHashMap<>());
        long ts = System.currentTimeMillis();
        for (int i = 0; i < IO_CHANNELS; i++) {
            boolean val = i < bits.size() && bits.get(i);
            Boolean old = prev.get(i);
            if (old == null || old != val) {
                String label = i < stations.size() ? stations.get(i) : "CH-" + String.format("%02d", i + 1);
                eventPublisher.publish(new PlcDataEvent(
                        deviceCode, label, null, PlcDataType.BOOL, (Object) Boolean.toString(val), null, ts));
                prev.put(i, val);
            }
        }
    }

    // ==================== 状态查询（设备级） ====================

    public List<String> getStationMapping(String deviceCode) {
        return ioModuleDriver.getStationMapping(deviceCode);
    }

    public Map<Integer, Boolean> getCachedState(String deviceCode) {
        DeviceRuntime rt = runtime.get(deviceCode);
        if (rt == null || rt.lastBits == null) {
            return Collections.emptyMap();
        }
        Map<Integer, Boolean> m = new LinkedHashMap<>();
        for (int i = 0; i < rt.lastBits.size(); i++) {
            m.put(i, rt.lastBits.get(i));
        }
        return m;
    }

    public boolean isConnected(String deviceCode) {
        DeviceRuntime rt = runtime.get(deviceCode);
        return rt != null && rt.connected;
    }

    public String getLastError(String deviceCode) {
        DeviceRuntime rt = runtime.get(deviceCode);
        return rt != null ? rt.lastError : null;
    }

    public long getLastPollTime(String deviceCode) {
        DeviceRuntime rt = runtime.get(deviceCode);
        return rt != null ? rt.lastPollTime : 0;
    }

    public String getIp(String deviceCode) {
        PlcDeviceEntity d = deviceService.getByDeviceCode(deviceCode);
        return d != null ? d.getIp() : null;
    }

    public int getPort(String deviceCode) {
        PlcDeviceEntity d = deviceService.getByDeviceCode(deviceCode);
        return d != null && d.getPort() != null ? d.getPort() : 0;
    }

    /** 取第一个 MODBUS_IO 设备（兼容旧的单设备调用） */
    public String getFirstDeviceCode() {
        List<PlcDeviceEntity> ds = ioDevices();
        return ds.isEmpty() ? null : ds.get(0).getDeviceCode();
    }

    /** 暂停指定设备的轮询（断开时调用） */
    public void pause(String deviceCode) {
        pausedDevices.add(deviceCode);
        runtime.remove(deviceCode);
        lastState.remove(deviceCode);
        log.info("IO 轮询已暂停: deviceCode={}", deviceCode);
    }

    /** 恢复指定设备的轮询（连接/重连时调用） */
    public void resume(String deviceCode) {
        pausedDevices.remove(deviceCode);
        log.info("IO 轮询已恢复: deviceCode={}", deviceCode);
    }

    public boolean isPaused(String deviceCode) {
        return pausedDevices.contains(deviceCode);
    }

    static class DeviceRuntime {
        boolean connected;
        String lastError;
        long lastPollTime;
        List<Boolean> lastBits;
    }
}
