package com.warehouse.wcs.plc.engine;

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

    /** deviceCode#varName → 上次轮询时间 */
    private final ConcurrentHashMap<String, Long> lastPollTime = new ConcurrentHashMap<>();
    /** deviceCode#varName → 上次值 */
    private final ConcurrentHashMap<String, Object> lastValue = new ConcurrentHashMap<>();

    public PlcPollEngine(PlcVariableService variableService,
                         PlcIoRouter readWriteService,
                         PlcDataPublisher publisher,
                         PlcDeviceService deviceService,
                         PlcDeviceStatsService statsService) {
        this.variableService = variableService;
        this.readWriteService = readWriteService;
        this.publisher = publisher;
        this.deviceService = deviceService;
        this.statsService = statsService;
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
            PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
            if (dev != null && "MODBUS_IO".equalsIgnoreCase(dev.getProtocol())) {
                continue;
            }
            List<PlcVariableEntity> devVars = e.getValue();
            try {
                Map<String, Object> values = readWriteService.readVarsBatch(deviceCode, devVars);
                for (PlcVariableEntity v : devVars) {
                    Object value = values.get(v.getVarName());
                    if (value == null) {
                        continue;
                    }
                    String key = deviceCode + "#" + v.getVarName();
                    Object previous = lastValue.put(key, value);
                    if (previous == null || !Objects.equals(previous, value)) {
                        PlcDataType type = PlcDataType.of(v.getDataType());
                        publisher.publish(new PlcDataEvent(
                                deviceCode, v.getVarName(), v.getVarAddress(),
                                type, value, previous, now));
                    }
                }
                // 记录读取成功统计
                statsService.recordRead(deviceCode, true);
            } catch (Exception ex) {
                log.warn("PLC 批量轮询失败 device={} : {}", deviceCode, ex.getMessage());
                // 记录读取失败统计
                statsService.recordRead(deviceCode, false);
            }
        }
    }
}
