package com.warehouse.wcs.plc.rfid;

import com.warehouse.wcs.plc.core.DeviceOfflineDetector;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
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
 * <p>本引擎独立线程池 + 独立盘点间隔（{@code wcs.rfid.auto-poll-interval-ms}，默认 2000ms），
 * 遍历所有 protocol=RFID_MODBUS 且启用的设备，周期性触发一次完整盘点：
 * <ul>
 *   <li>结果写入 {@link ModbusRfidDriver} 快照缓存——监控页/规则引擎读语义变量时
 *       直接拿有效期内的最新快照，不再叠加触发盘点；</li>
 *   <li>EPC 列表与上次不同时发布 {@code PlcDataEvent(ALL_EPCS)}，供历史落库与规则引擎消费；</li>
 *   <li>失败走 {@link DeviceOfflineDetector} 连续失败离线判定。</li>
 * </ul>
 *
 * <p>开启后 RFID 数据读取完全由后端驱动，不依赖监控页面是否打开。
 * 可通过 {@code wcs.rfid.auto-poll=false} 关闭（退化为仅手动触发盘点）。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.rfid", name = "auto-poll", havingValue = "true", matchIfMissing = true)
public class RfidAutoPollEngine {

    private static final Logger log = LoggerFactory.getLogger(RfidAutoPollEngine.class);

    public static final String PROTOCOL = "RFID_MODBUS";

    private final ModbusRfidDriver rfidDriver;
    private final PlcDeviceService deviceService;
    private final DeviceOfflineDetector offlineDetector;
    /** 非门洞设备（全场盘点）自动盘点间隔(ms)：容纳 500ms×4 天线=2s 清点阻塞 + 防固件高频触发，≥10s */
    private final long pollIntervalMs;
    /** 门洞设备（deviceCode 以 gateDevicePrefix 开头）自动盘点间隔(ms)：短清点塞进 1s 周期，持续刷新缓存供光电触发复用 */
    private final long gatePollIntervalMs;
    /** 门洞设备识别前缀：默认 "gate-"（与设备角色 gate-/agv- 前缀分发约定一致） */
    private final String gateDevicePrefix;
    /** 门洞设备自动盘点单天线时长(ms)：复用 gate.inventory-time-ms，短清点才能容纳进 1s 周期 */
    private final int gateInventoryTimeMs;
    /** 门洞设备自动盘点天线选择：复用 gate.antenna-mask */
    private final int gateAntennaMask;
    /** deviceCode → 最近一次实际盘点时刻(ms)：支持两类周期共存于一个调度节拍 */
    private final ConcurrentHashMap<String, Long> lastPollAt = new ConcurrentHashMap<>();

    private ScheduledExecutorService scheduler;

    public RfidAutoPollEngine(ModbusRfidDriver rfidDriver,
                              PlcDeviceService deviceService,
                              DeviceOfflineDetector offlineDetector,
                              @Value("${wcs.rfid.auto-poll-interval-ms:500}") long pollIntervalMs,
                              @Value("${wcs.rfid.gate.auto-poll-interval-ms:1000}") long gatePollIntervalMs,
                              @Value("${wcs.rfid.gate.device-prefix:gate-}") String gateDevicePrefix,
                              @Value("${wcs.rfid.gate.inventory-time-ms:200}") int gateInventoryTimeMs,
                              @Value("${wcs.rfid.gate.antenna-mask:0}") int gateAntennaMask) {
        this.rfidDriver = rfidDriver;
        this.deviceService = deviceService;
        this.offlineDetector = offlineDetector;
        this.pollIntervalMs = Math.max(500, pollIntervalMs);
        this.gatePollIntervalMs = Math.max(500, gatePollIntervalMs);
        this.gateDevicePrefix = gateDevicePrefix;
        this.gateInventoryTimeMs = Math.max(50, gateInventoryTimeMs);
        this.gateAntennaMask = gateAntennaMask & 0xFFFF;
    }

    @PostConstruct
    public void start() {
        try {
            scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "rfid-auto-poll");
                t.setDaemon(true);
                return t;
            });
            // 节拍 = 两类周期的最小值；每轮按 per-device 到期判断，短周期设备（门洞）高频清点，
            // 长周期设备（全场）按需清点，互不拖累。
            scheduler.scheduleWithFixedDelay(this::pollAll, 1000,
                    Math.min(pollIntervalMs, gatePollIntervalMs), TimeUnit.MILLISECONDS);
            log.info("RFID 自动盘点引擎已启动：全场间隔 {}ms（长清点），门洞({}*)间隔 {}ms（短清点 {}ms/天线）",
                    pollIntervalMs, gateDevicePrefix, gatePollIntervalMs, gateInventoryTimeMs);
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
        long now = System.currentTimeMillis();
        for (PlcDeviceEntity dev : rfidDevices()) {
            String code = dev.getDeviceCode();
            boolean gateDevice = code.startsWith(gateDevicePrefix);
            long interval = gateDevice ? gatePollIntervalMs : pollIntervalMs;
            Long last = lastPollAt.get(code);
            if (last != null && now - last < interval) {
                continue;
            }
            lastPollAt.put(code, now);
            pollDevice(dev, gateDevice);
        }
    }

    /**
     * 盘点单个设备。
     *
     * <p>force=true：auto-poll 自身就是低频任务，必须真实清点当前场内标签（而非返回判向快照）。
     * 门洞设备用 gate 短清点参数（时长短、可配天线掩码），1s 周期内即可完成并刷新缓存，
     * 供光电触发引擎 0ms 复用（见 RfidGpiGateService.useAutoCache）；其余设备保持全场长清点
     * （500ms×4 天线≈2s，容纳在 12s 周期内）。
     */
    private void pollDevice(PlcDeviceEntity dev, boolean gateDevice) {
        String deviceCode = dev.getDeviceCode();
        try {
            List<TagData> tags;
            if (gateDevice) {
                Integer mask = gateAntennaMask > 0 ? gateAntennaMask : null;
                tags = rfidDriver.inventoryAndCache(deviceCode, true,
                        new RfidInventoryService.InventoryOptions(gateInventoryTimeMs, mask));
            } else {
                tags = rfidDriver.inventoryAndCache(deviceCode, true);
            }
            offlineDetector.onSuccess(deviceCode);
            // 统一走驱动的事件发布：EPC 变化才推 SSE（与手动触发盘点共用同一变化检测）
            rfidDriver.publishEpcIfChanged(deviceCode, tags);
        } catch (Exception e) {
            log.warn("RFID 自动盘点失败 device={} : {}", deviceCode, e.getMessage());
            offlineDetector.onFailure(deviceCode, e.getMessage());
        }
    }
}
