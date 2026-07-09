package com.warehouse.wcs.plc.s7.engine;

import com.warehouse.wcs.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.s7.core.PlcDataEvent;
import com.warehouse.wcs.plc.s7.core.S7DataPublisher;
import com.warehouse.wcs.plc.s7.core.S7ReadWriteService;
import com.warehouse.wcs.plc.s7.enums.PlcDataType;
import com.warehouse.wcs.plc.s7.service.PlcVariableService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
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
    private final S7ReadWriteService readWriteService;
    private final S7DataPublisher publisher;

    /** deviceCode#varName → 上次轮询时间 */
    private final ConcurrentHashMap<String, Long> lastPollTime = new ConcurrentHashMap<>();
    /** deviceCode#varName → 上次值 */
    private final ConcurrentHashMap<String, Object> lastValue = new ConcurrentHashMap<>();

    public PlcPollEngine(PlcVariableService variableService,
                         S7ReadWriteService readWriteService,
                         S7DataPublisher publisher) {
        this.variableService = variableService;
        this.readWriteService = readWriteService;
        this.publisher = publisher;
    }

    @Scheduled(initialDelay = 3000, fixedDelay = TICK)
    public void poll() {
        List<PlcVariableEntity> vars = variableService.listPollEnabled();
        if (vars.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (PlcVariableEntity v : vars) {
            String key = v.getDeviceCode() + "#" + v.getVarName();
            long interval = v.getPollInterval() != null ? v.getPollInterval() : 1000;
            Long last = lastPollTime.get(key);
            if (last != null && now - last < interval) {
                continue;
            }
            lastPollTime.put(key, now);

            try {
                PlcDataType type = PlcDataType.of(v.getDataType());
                Integer strLen = "STRING".equalsIgnoreCase(v.getDataType()) ? v.getStrLength() : null;
                Object value = readWriteService.read(v.getDeviceCode(), v.getVarAddress(), type, strLen);
                Object previous = lastValue.put(key, value);
                if (previous == null || !Objects.equals(previous, value)) {
                    publisher.publish(new PlcDataEvent(
                            v.getDeviceCode(), v.getVarName(), v.getVarAddress(),
                            type, value, previous, now));
                }
            } catch (Exception e) {
                log.warn("PLC 轮询失败 device={} var={} addr={} : {}",
                        v.getDeviceCode(), v.getVarName(), v.getVarAddress(), e.getMessage());
            }
        }
    }
}
