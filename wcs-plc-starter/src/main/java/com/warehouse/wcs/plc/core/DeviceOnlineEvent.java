package com.warehouse.wcs.plc.core;

/**
 * 设备上线（恢复）事件 —— 此前离线的设备重新读取成功时发布。
 *
 * <p>与 {@link DeviceOfflineEvent} 配对，只发布状态翻转（离线→在线）。
 */
public class DeviceOnlineEvent {

    private final String deviceCode;
    private final long timestamp;

    public DeviceOnlineEvent(String deviceCode) {
        this.deviceCode = deviceCode;
        this.timestamp = System.currentTimeMillis();
    }

    public String getDeviceCode() {
        return deviceCode;
    }

    public long getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return "DeviceOnlineEvent{deviceCode='" + deviceCode + "'}";
    }
}
