package com.warehouse.wcs.plc.engine;

import com.warehouse.wcs.plc.core.DeviceOfflineDetector;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.core.PlcDataEvent;
import com.warehouse.wcs.plc.core.PlcDataPublisher;
import com.warehouse.wcs.plc.core.PlcIoRouter;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcDeviceStatsService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PLC 轮询引擎
 *
 * 机制：
 *   - 由 Spring @Scheduled 驱动（默认每 500ms 触发一次）。
 *   - 遍历所有 pollEnable=1 的变量，按各自 pollInterval 判断是否到达本次轮询时刻。
 *   - 读到值后与上一次值比较：值变化（或首次读到）则发布 PlcDataEvent。
 *
 * 值处理链（读出 → 发布）：
 *   1. 字节序重排 + 工程量换算：由 PlcIoRouter.readVarsBatch 统一完成，本引擎拿到的已是工程值；
 *   2. 死区过滤：数值型变量配置 deadband>0 时，|当前 - 上次上报| < deadband 视为未变化
 *      （不上报、不更新基准、不落历史），过滤模拟量末位抖动噪声。
 *
 * 设备离线检测：
 *   - 连续失败达到阈值（wcs.plc.offline.fail-threshold，默认 10 次）由
 *     {@link DeviceOfflineDetector} 发布 DeviceOfflineEvent / DeviceOnlineEvent。
 *
 * 这样业务侧只需实现监听器，无需关心何时读、怎么读。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcPollEngine {

    private static final Logger log = LoggerFactory.getLogger(PlcPollEngine.class);

    /** 调度节拍（ms） */
    private static final long TICK = 500;

    private final PlcVariableService variableService;
    private final PlcIoRouter readWriteService;
    private final PlcDataPublisher publisher;
    private final PlcDeviceService deviceService;
    private final PlcDeviceStatsService statsService;
    private final DeviceOfflineDetector offlineDetector;

    /** deviceCode#varName → 上次轮询时间 */
    private final ConcurrentHashMap<String, Long> lastPollTime = new ConcurrentHashMap<>();
    /** deviceCode#varName → 上次上报值（死区基准：仅真正上报过的值才更新） */
    private final ConcurrentHashMap<String, Object> lastValue = new ConcurrentHashMap<>();

    public PlcPollEngine(PlcVariableService variableService,
                         PlcIoRouter readWriteService,
                         PlcDataPublisher publisher,
                         PlcDeviceService deviceService,
                         PlcDeviceStatsService statsService,
                         DeviceOfflineDetector offlineDetector) {
        this.variableService = variableService;
        this.readWriteService = readWriteService;
        this.publisher = publisher;
        this.deviceService = deviceService;
        this.statsService = statsService;
        this.offlineDetector = offlineDetector;
    }

    @Scheduled(initialDelay = 3000, fixedDelay = TICK)
    public void poll() {
        List<PlcVariableEntity> vars = variableService.listPollEnabled();
        if (vars.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();

        // 1) 先按各变量 pollInterval 过滤出本次该轮询的变量，并按设备分组
        Map<String, List<PlcVariableEntity>> byDevice = new LinkedHashMap<>();
        for (PlcVariableEntity v : vars) {
            String key = v.getDeviceCode() + "#" + v.getVarName();
            long interval = v.getPollInterval() != null ? v.getPollInterval() : 1000;
            Long last = lastPollTime.get(key);
            if (last != null && now - last < interval) {
                continue;
            }
            lastPollTime.put(key, now);
            byDevice.computeIfAbsent(v.getDeviceCode(), k -> new ArrayList<>()).add(v);
        }

        // 2) 每台设备一次批量读，把 N 个变量压缩为少量 PLC 请求
        for (Map.Entry<String, List<PlcVariableEntity>> e : byDevice.entrySet()) {
            String deviceCode = e.getKey();
            // IO 设备（MODBUS_IO）由 IoPollEngine 统一轮询，这里跳过避免重复读取/重复事件
            // RFID 设备（RFID_MODBUS）的 EPC/盘点读取是"动作"而非"点位"：每次读都会触发一次
            // 完整盘点（阻塞且耗时），高频后台轮询会压垮真实读写器并阻塞本引擎的全局调度，
            // 盘点由 RfidAutoPollEngine 独立线程按 wcs.plc.rfid.auto-poll-interval-ms 持续自动执行，
            // 这里同样跳过，避免与自动盘点引擎重复触发
            PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
            if (dev != null && ("MODBUS_IO".equalsIgnoreCase(dev.getProtocol())
                    || "RFID_MODBUS".equalsIgnoreCase(dev.getProtocol()))) {
                continue;
            }
            List<PlcVariableEntity> devVars = e.getValue();
            try {
                // 返回值已经过字序重排 + 工程量换算（工程值）
                Map<String, Object> values = readWriteService.readVarsBatch(deviceCode, devVars);
                for (PlcVariableEntity v : devVars) {
                    Object value = values.get(v.getVarName());
                    if (value == null) {
                        continue;
                    }
                    String key = deviceCode + "#" + v.getVarName();
                    Object previous = lastValue.get(key);
                    if (isWithinDeadband(value, previous, v)) {
                        // 死区内：不上报、不更新基准（基准保持上次上报值）
                        continue;
                    }
                    lastValue.put(key, value);
                    if (previous == null || !Objects.equals(previous, value)) {
                        PlcDataType type = PlcDataType.of(v.getDataType());
                        publisher.publish(new PlcDataEvent(
                                deviceCode, v.getVarName(), v.getVarAddress(),
                                type, value, previous, now));
                    }
                }
                // 记录读取成功统计 + 离线恢复判定
                statsService.recordRead(deviceCode, true);
                offlineDetector.onSuccess(deviceCode);
            } catch (Exception ex) {
                log.warn("PLC 批量轮询失败 device={} : {}", deviceCode, ex.getMessage());
                // 记录读取失败统计 + 离线判定
                statsService.recordRead(deviceCode, false);
                offlineDetector.onFailure(deviceCode, ex.getMessage());
            }
        }
    }

    // ==================== 死区过滤 ====================

    /**
     * 死区判定：数值型变量且配置 deadband>0 且已有上报基准时，
     * |当前值 - 基准| < deadband 视为"未变化"。
     * 首次读到（基准为 null）与非数值类型不走死区。
     */
    private boolean isWithinDeadband(Object value, Object baseline, PlcVariableEntity v) {
        Double deadband = v.getDeadband();
        if (deadband == null || deadband <= 0 || baseline == null) {
            return false;
        }
        if (!(value instanceof Number) || !(baseline instanceof Number)) {
            return false;
        }
        double diff = Math.abs(((Number) value).doubleValue() - ((Number) baseline).doubleValue());
        return diff < deadband;
    }

    /** 当前设备是否被判定为离线（供状态查询用） */
    public boolean isDeviceOffline(String deviceCode) {
        return offlineDetector.isOffline(deviceCode);
    }
}
