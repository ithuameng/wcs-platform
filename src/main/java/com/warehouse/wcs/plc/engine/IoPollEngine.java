package com.warehouse.wcs.plc.engine;

import com.warehouse.wcs.plc.core.PlcDataEvent;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.modbus.IoModuleDriver;
import com.warehouse.wcs.plc.modbus.ModbusConnectionManager;
import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * IO 模块后台轮询引擎（产品化重构版）。
 *
 * <p>替代旧版裸 Socket 的 IoModuleClient 轮询，改用 IoModuleDriver
 * （通过 iot-communication 库的 ModbusTcp）实现功能码 02 离散输入读取。
 *
 * <p>主要改进：
 *   - 连接复用：通过 ModbusConnectionManager 管理
 *   - 统一驱动：纳入 PlcDriver 体系
 *   - 事件发布：状态变化时继续发布 PlcDataEvent
 *   - 可变映射：支持 setStationMapping() 动态更新工位标签
 *
 * <p>配置（application.yml）：wcs.io-module.*
 */
@Component
@ConditionalOnProperty(prefix = "wcs.io-module", name = "enabled", havingValue = "true")
public class IoPollEngine {

    private static final Logger log = LoggerFactory.getLogger(IoPollEngine.class);

    /** 设备编码 */
    public static final String DEVICE_CODE = "IO-MODULE-001";

    // ======== yml 配置参数 ========
    private final String ip;
    private final int port;
    private final int unitId;
    private final long pollIntervalMs;
    private final int connectTimeout;
    private final int readTimeout;

    private final IoModuleDriver ioModuleDriver;
    private final ModbusConnectionManager connectionManager;
    private final ApplicationEventPublisher eventPublisher;

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "io-poll-worker");
        t.setDaemon(true);
        return t;
    });

    private final AtomicBoolean running = new AtomicBoolean(false);

    /** 通道位（0~7）→ 上一次状态（true=通光, false=遮挡） */
    private final Map<Integer, Boolean> lastState = new ConcurrentHashMap<>();

    /** 通道序号（0~7）→ 工位标签（CH-01 ~ CH-08） */
    private List<String> stationMapping;

    private volatile boolean connected = false;
    private volatile String lastError = null;
    private volatile LocalDateTime lastPollTime = null;

    /** IO 模块 ModbusTcp 连接实例 */
    private volatile ModbusTcp modbusClient;

    public IoPollEngine(
            IoModuleDriver ioModuleDriver,
            ModbusConnectionManager connectionManager,
            ApplicationEventPublisher eventPublisher,
            @Value("${wcs.io-module.ip:192.168.1.105}") String ip,
            @Value("${wcs.io-module.port:10001}") int port,
            @Value("${wcs.io-module.unit-id:1}") int unitId,
            @Value("${wcs.io-module.poll-interval-ms:500}") long pollIntervalMs,
            @Value("${wcs.io-module.connect-timeout:3000}") int connectTimeout,
            @Value("${wcs.io-module.read-timeout:3000}") int readTimeout) {
        this.ioModuleDriver = ioModuleDriver;
        this.connectionManager = connectionManager;
        this.eventPublisher = eventPublisher;
        this.ip = ip;
        this.port = port;
        this.unitId = unitId;
        this.pollIntervalMs = pollIntervalMs;
        this.connectTimeout = connectTimeout;
        this.readTimeout = readTimeout;

        // 初始化站映射（从 yml 读取）
        this.stationMapping = new ArrayList<>();
    }

    @Value("${wcs.io-module.station-mapping:#{null}}")
    public void setStationMapping(List<String> mapping) {
        if (mapping != null && !mapping.isEmpty()) {
            this.stationMapping = new ArrayList<>(mapping);
            // 同步到 Driver
            ioModuleDriver.updateStationMapping(DEVICE_CODE, this.stationMapping);
        }
    }

    public List<String> getStationMapping() {
        return Collections.unmodifiableList(stationMapping);
    }

    @PostConstruct
    public void start() {
        running.set(true);

        // 创建 ModbusTcp 连接并配置给 IoModuleDriver
        modbusClient = new ModbusTcp(unitId, ip, port);
        modbusClient.setConnectTimeout(connectTimeout);
        modbusClient.setReceiveTimeout(readTimeout);
        modbusClient.setEnableReconnect(true);
        try {
            modbusClient.connect();
        } catch (Exception e) {
            log.warn("[IoPollEngine] 初始连接失败 {}:{}: {}，将在轮询时自动重连", ip, port, e.getMessage());
        }
        ioModuleDriver.configure(ip, port, unitId, modbusClient);

        scheduler.scheduleWithFixedDelay(() -> {
            try {
                if (!running.get()) return;
                pollAndPublish();
            } catch (Exception e) {
                log.warn("[IoPollEngine] 轮询异常: {}", e.getMessage());
                lastError = e.getMessage();
            }
        }, 0, pollIntervalMs, TimeUnit.MILLISECONDS);

        log.info("[IoPollEngine] 已启动，目标 {}:{}, unitId={}, 间隔 {}ms, 驱动=IoModuleDriver",
                ip, port, unitId, pollIntervalMs);
    }

    @PreDestroy
    public void stop() {
        running.set(false);
        scheduler.shutdown();
        if (modbusClient != null) {
            try { modbusClient.close(); } catch (Exception ignored) {}
        }
        log.info("[IoPollEngine] 已停止");
    }

    /**
     * 执行一次轮询并发布变化事件。
     */
    private void pollAndPublish() {
        try {
            // 通过 IoModuleDriver 读取全部 8 位（一次 Modbus 请求）
            Map<String, Object> stateMap = ioModuleDriver.readVarsBatch(DEVICE_CODE, null);

            Object rawBits = stateMap.get("_raw_bits");
            if (!(rawBits instanceof List)) {
                connected = false;
                lastError = "读取结果异常";
                return;
            }

            List<Boolean> bits = (List<Boolean>) rawBits;
            connected = true;
            lastError = null;
            lastPollTime = LocalDateTime.now();

            // 逐通道比对变化，发布事件
            for (int i = 0; i < 8; i++) {
                boolean current = Boolean.TRUE.equals(bits.get(i));
                Boolean previous = lastState.put(i, current);

                // 首次读取或值发生变化时发布事件
                if (previous == null || current != previous) {
                    String label = i < stationMapping.size()
                            ? stationMapping.get(i)
                            : "CH-" + String.format("%02d", i + 1);

                    PlcDataEvent event = new PlcDataEvent(DEVICE_CODE, label,
                            String.valueOf(i), PlcDataType.BOOL, current, previous,
                            System.currentTimeMillis());
                    eventPublisher.publishEvent(event);

                    log.debug("[IoPollEngine] 通道变化: {} = {} (有货={})",
                            label, current, !current);
                }
            }
        } catch (Exception e) {
            connected = false;
            lastError = e.getMessage();
            log.warn("[IoPollEngine] 轮询失败: {}", e.getMessage());
        }
    }

    // ==================== 对外查询 ====================

    public Map<Integer, Boolean> getCachedState() {
        return new HashMap<>(lastState);
    }

    public String getIp() { return ip; }
    public int getPort() { return port; }
    public boolean isConnected() { return connected; }
    public String getLastError() { return lastError; }
    public LocalDateTime getLastPollTime() { return lastPollTime; }
}
