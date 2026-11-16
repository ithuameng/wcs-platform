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
 * <p>有两条接入路径，共用同一份状态：
 * <ul>
 *   <li>轮询路径：{@link com.warehouse.wcs.plc.engine.PlcPollEngine} 按 pollEnable 变量批量读，
 *       成功走 {@link #onSuccess}、失败走 {@link #onFailure}；</li>
 *   <li>心跳路径：{@link PlcHeartbeatMonitor} 对"无轮询变量 / 长时间无成功通信"的设备主动探测，
 *       走 {@link #onHeartbeat}。</li>
 * </ul>
 *
 * <p>判定规则：连续 failThreshold 次失败 → 离线（只发一次事件）；
 * 之后任意一次成功 → 恢复（只发一次事件）。
 *
 * <p>状态字段（对应清单 P4-1 的 {@code DeviceState}）：
 * {@code failStreak} 连续失败次数、{@code lastSuccessAt} 最近成功通信时间、
 * {@code lastHeartbeat} 最近一次心跳探测时间。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DeviceOfflineDetector {

    private static final Logger log = LoggerFactory.getLogger(DeviceOfflineDetector.class);

    private final ApplicationEventPublisher eventPublisher;
    /** 判定离线的连续失败次数阈值（wcs.plc.offline.fail-threshold，默认 10 次） */
    private final int failThreshold;

    /** deviceCode → 连续失败次数（成功清零），即 failStreak */
    private final ConcurrentHashMap<String, Integer> failCount = new ConcurrentHashMap<>();
    /** deviceCode → 当前是否已判定离线 */
    private final ConcurrentHashMap<String, Boolean> offline = new ConcurrentHashMap<>();
    /** deviceCode → 最近一次成功通信时间戳 */
    private final ConcurrentHashMap<String, Long> lastSuccessAt = new ConcurrentHashMap<>();
    /** deviceCode → 最近一次心跳探测时间戳（无论成功失败） */
    private final ConcurrentHashMap<String, Long> lastHeartbeat = new ConcurrentHashMap<>();

    public DeviceOfflineDetector(ApplicationEventPublisher eventPublisher,
                                 @Value("${wcs.plc.offline.fail-threshold:10}") int failThreshold) {
        this.eventPublisher = eventPublisher;
        this.failThreshold = Math.max(1, failThreshold);
    }

    /** 读取成功：失败计数清零；若此前离线则发布恢复事件 */
    public void onSuccess(String deviceCode) {
        failCount.remove(deviceCode);
        lastSuccessAt.put(deviceCode, System.currentTimeMillis());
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

    /**
     * 心跳探测结果上报：记录探测时间，成功/失败分别归并到统一状态。
     *
     * <p>心跳探测时间与成功时间分开记账——{@code lastHeartbeat} 只表示"探过"，
     * {@code lastSuccessAt} 才表示"通信正常"，心跳失败不得刷新后者。
     */
    public void onHeartbeat(String deviceCode, boolean success, String reason) {
        lastHeartbeat.put(deviceCode, System.currentTimeMillis());
        if (success) {
            onSuccess(deviceCode);
        } else {
            onFailure(deviceCode, reason);
        }
    }

    /** 当前是否已判定离线 */
    public boolean isOffline(String deviceCode) {
        return Boolean.TRUE.equals(offline.get(deviceCode));
    }

    /** 连续失败次数 */
    public int getFailStreak(String deviceCode) {
        return failCount.getOrDefault(deviceCode, 0);
    }

    /** 最近一次成功通信时间戳（从未成功返回 null） */
    public Long getLastSuccessAt(String deviceCode) {
        return lastSuccessAt.get(deviceCode);
    }

    /** 最近一次心跳探测时间戳（从未探测返回 null） */
    public Long getLastHeartbeat(String deviceCode) {
        return lastHeartbeat.get(deviceCode);
    }

    /** 离线判定阈值 */
    public int getFailThreshold() {
        return failThreshold;
    }
}
