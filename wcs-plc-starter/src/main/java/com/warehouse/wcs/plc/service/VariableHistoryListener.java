package com.warehouse.wcs.plc.service;

import com.warehouse.wcs.plc.core.PlcDataEvent;
import com.warehouse.wcs.plc.service.PlcVariableHistoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 变量值历史落库监听器
 *
 * 订阅 {@link PlcDataEvent}（轮询引擎在变量值变化时发布），将变化后的值写入
 * {@link PlcVariableHistoryService}，实现"变化落库"的时序数据积累。
 *
 * 可通过 wcs.plc.history.enabled=false 关闭历史记录（不影响轮询与规则引擎）。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc.history", name = "enabled", havingValue = "true", matchIfMissing = true)
public class VariableHistoryListener {

    private static final Logger log = LoggerFactory.getLogger(VariableHistoryListener.class);

    private final PlcVariableHistoryService historyService;

    public VariableHistoryListener(PlcVariableHistoryService historyService) {
        this.historyService = historyService;
    }

    @EventListener(PlcDataEvent.class)
    public void onPlcData(PlcDataEvent event) {
        try {
            LocalDateTime recordTime = LocalDateTime.ofInstant(
                    Instant.ofEpochMilli(event.getTimestamp()), ZoneId.systemDefault());
            historyService.save(event.getDeviceCode(), event.getVarName(), event.getValue(), recordTime);
        } catch (Exception e) {
            log.warn("PLC 历史监听器异常 {}/{}: {}", event.getDeviceCode(), event.getVarName(), e.getMessage());
        }
    }
}
