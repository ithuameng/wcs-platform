package com.warehouse.wcs.plc.core;

/**
 * 设备离线事件 —— 轮询引擎检测到设备连续 N 次读取失败（超过阈值）时发布。
 *
 * <p>订阅方式：{@code @EventListener} 监听本类。
 * 系统内置订阅者：DeviceOfflineAlarmListener（写告警表 + 可选钉钉推送）。
 *
 * <p>注意：只发布<b>状态翻转</b>（在线→离线），持续离线不重复发；
 * 恢复时发布 {@link DeviceOnlineEvent}。
 */
public class DeviceOfflineEvent {

    private final String deviceCode;
    /** 判定离线时的连续失败次数 */
    private final int failCount;
    /** 最近一次失败原因 */
    private final String reason;
    private final long timestamp;

    public DeviceOfflineEvent(String deviceCode, int failCount, String reason) {
        this.deviceCode = deviceCode;
        this.failCount = failCount;
        this.reason = reason;
        this.timestamp = System.currentTimeMillis();
    }

    public String getDeviceCode() {
        return deviceCode;
    }

    public int getFailCount() {
        return failCount;
    }

    public String getReason() {
        return reason;
    }

    public long getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return "DeviceOfflineEvent{deviceCode='" + deviceCode + "', failCount=" + failCount
                + ", reason='" + reason + "'}";
    }
}
