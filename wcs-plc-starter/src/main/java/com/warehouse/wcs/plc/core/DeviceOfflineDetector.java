package com.warehouse.wcs.plc.core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 设备离线判定器 —— 按 deviceCode 维护"连续失败计数 + 在线状态"，
 * 状态翻转时发布 {@link DeviceOfflineEvent} / {@link DeviceOnlineEvent}。
 *
 * <p>由两个轮询引擎共用（PlcPollEngine 管 S7/MODBUS_TCP，IoPollEngine 管 MODBUS_IO，
 * 各自的 deviceCode 集合不重叠，计数互不干扰）。
 *
 * <p>判定规则：连续 failThreshold 次失败 → 离线（只发一次事件）；
 * 之后任意一次成功 → 恢复（只发一次事件）。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DeviceOfflineDetector {

    private static final Logger log = LoggerFactory.getLogger(DeviceOfflineDetector.class);

    private final ApplicationEventPublisher eventPublisher;
    /** 判定离线的连续失败次数阈值（wcs.plc.offline.fail-threshold，默认 10 次） */
    private final int failThreshold;

    /** deviceCode → 连续失败次数（成功清零） */
    private final ConcurrentHashMap<String, Integer> failCount = new ConcurrentHashMap<>();
    /** deviceCode → 当前是否已判定离线 */
    private final ConcurrentHashMap<String, Boolean> offline = new ConcurrentHashMap<>();

    public DeviceOfflineDetector(ApplicationEventPublisher eventPublisher,
                                 @Value("${wcs.plc.offline.fail-threshold:10}") int failThreshold) {
        this.eventPublisher = eventPublisher;
        this.failThreshold = Math.max(1, failThreshold);
    }

    /** 读取成功：失败计数清零；若此前离线则发布恢复事件 */
    public void onSuccess(String deviceCode) {
        failCount.remove(deviceCode);
        Boolean prev = offline.put(deviceCode, Boolean.FALSE);
        if (Boolean.TRUE.equals(prev)) {
            log.warn("设备已恢复在线: {}", deviceCode);
            eventPublisher.publishEvent(new DeviceOnlineEvent(deviceCode));
        }
    }

    /** 读取失败：连续失败达阈值且当前在线 → 发布离线事件（只发一次） */
    public void onFailure(String deviceCode, String reason) {
        int fails = failCount.merge(deviceCode, 1, Integer::sum);
        if (fails >= failThreshold && !Boolean.TRUE.equals(offline.get(deviceCode))) {
            offline.put(deviceCode, Boolean.TRUE);
            log.error("设备离线判定: {}（连续 {} 次读取失败）原因: {}", deviceCode, fails, reason);
            eventPublisher.publishEvent(new DeviceOfflineEvent(deviceCode, fails, reason));
        }
    }

    /** 当前是否已判定离线 */
    public boolean isOffline(String deviceCode) {
        return Boolean.TRUE.equals(offline.get(deviceCode));
    }
}
