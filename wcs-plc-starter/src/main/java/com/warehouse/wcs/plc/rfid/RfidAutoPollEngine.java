package com.warehouse.wcs.plc.rfid;

import com.warehouse.wcs.plc.core.DeviceOfflineDetector;
import com.warehouse.wcs.plc.core.PlcDataEvent;
import com.warehouse.wcs.plc.core.PlcDataPublisher;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * RFID 后端自动盘点引擎（产品化版）。
 *
 * <p>解决 RFID_MODBUS "读语义变量 = 触发一次完整盘点"（阻塞且耗时）无法放进
 * {@link com.warehouse.wcs.plc.engine.PlcPollEngine} 全局 500ms 单线程调度的问题
 * （一次盘点会把整条 PLC 轮询线程堵死，导致所有 S7/MODBUS 设备停摆）。
 *
 * <p>本引擎独立线程池 + 独立盘点间隔（{@code wcs.plc.rfid.auto-poll-interval-ms}，默认 2000ms），
 * 遍历所有 protocol=RFID_MODBUS 且启用的设备，周期性触发一次完整盘点：
 * <ul>
 *   <li>结果写入 {@link ModbusRfidDriver} 快照缓存——监控页/规则引擎读语义变量时
 *       直接拿有效期内的最新快照，不再叠加触发盘点；</li>
 *   <li>EPC 列表与上次不同时发布 {@code PlcDataEvent(ALL_EPCS)}，供历史落库与规则引擎消费；</li>
 *   <li>失败走 {@link DeviceOfflineDetector} 连续失败离线判定。</li>
 * </ul>
 *
 * <p>开启后 RFID 数据读取完全由后端驱动，不依赖监控页面是否打开。
 * 可通过 {@code wcs.plc.rfid.auto-poll=false} 关闭（退化为仅手动触发盘点）。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc.rfid", name = "auto-poll", havingValue = "true", matchIfMissing = true)
public class RfidAutoPollEngine {

    private static final Logger log = LoggerFactory.getLogger(RfidAutoPollEngine.class);

    public static final String PROTOCOL = "RFID_MODBUS";

    private final ModbusRfidDriver rfidDriver;
    private final PlcDataPublisher eventPublisher;
    private final PlcDeviceService deviceService;
    private final DeviceOfflineDetector offlineDetector;
    private final long pollIntervalMs;

    private ScheduledExecutorService scheduler;
    /** deviceCode → 上次盘点 EPC 逗号分隔串（变化检测用） */
    private final ConcurrentHashMap<String, String> lastEpcValue = new ConcurrentHashMap<>();

    public RfidAutoPollEngine(ModbusRfidDriver rfidDriver,
                              PlcDataPublisher eventPublisher,
                              PlcDeviceService deviceService,
                              DeviceOfflineDetector offlineDetector,
                              @Value("${wcs.plc.rfid.auto-poll-interval-ms:2000}") long pollIntervalMs) {
        this.rfidDriver = rfidDriver;
        this.eventPublisher = eventPublisher;
        this.deviceService = deviceService;
        this.offlineDetector = offlineDetector;
        this.pollIntervalMs = Math.max(500, pollIntervalMs);
    }

    @PostConstruct
    public void start() {
        try {
            scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "rfid-auto-poll");
                t.setDaemon(true);
                return t;
            });
            scheduler.scheduleAtFixedRate(this::pollAll, 1000, pollIntervalMs, TimeUnit.MILLISECONDS);
            log.info("RFID 自动盘点引擎已启动（间隔 {}ms，扫描全部 protocol={} 启用设备）", pollIntervalMs, PROTOCOL);
        } catch (Exception e) {
            log.error("RFID 自动盘点引擎启动失败: {}", e.getMessage(), e);
        }
    }

    @PreDestroy
    public void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    /** 所有启用中的 RFID_MODBUS 设备 */
    private List<PlcDeviceEntity> rfidDevices() {
        return deviceService.listAll().stream()
                .filter(d -> PROTOCOL.equalsIgnoreCase(d.getProtocol()))
                .filter(d -> !Boolean.FALSE.equals(d.getEnabled()))
                .collect(Collectors.toList());
    }

    private void pollAll() {
        for (PlcDeviceEntity dev : rfidDevices()) {
            pollDevice(dev);
        }
    }

    private void pollDevice(PlcDeviceEntity dev) {
        String deviceCode = dev.getDeviceCode();
        try {
            List<TagData> tags = rfidDriver.inventoryAndCache(deviceCode);
            offlineDetector.onSuccess(deviceCode);
            String allEpc = tags.stream()
                    .map(TagData::getEpcHex)
                    .collect(Collectors.joining(","));
            String prev = lastEpcValue.get(deviceCode);
            if (!allEpc.equals(prev)) {
                lastEpcValue.put(deviceCode, allEpc);
                eventPublisher.publish(new PlcDataEvent(
                        deviceCode, "ALL_EPCS", "ALL_EPCS", PlcDataType.STRING, allEpc, prev, System.currentTimeMillis()));
                log.info("RFID 自动盘点变化 device={} 标签数={} prev=[{}] cur=[{}]", deviceCode, tags.size(), prev, allEpc);
            }
        } catch (Exception e) {
            log.warn("RFID 自动盘点失败 device={} : {}", deviceCode, e.getMessage());
            offlineDetector.onFailure(deviceCode, e.getMessage());
        }
    }
}
