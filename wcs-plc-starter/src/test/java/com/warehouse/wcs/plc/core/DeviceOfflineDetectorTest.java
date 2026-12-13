package com.warehouse.wcs.plc.core;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 设备离线判定器单测（P4-1）。
 *
 * <p>重点锁住"轮询"与"心跳"两条路径共用同一份状态：
 * 心跳失败只能累加 failStreak，不能污染 lastSuccessAt；心跳成功要能触发恢复。
 */
class DeviceOfflineDetectorTest {

    private static final String DEV = "plc-01";

    private ApplicationEventPublisher publisher;
    private DeviceOfflineDetector detector;

    @BeforeEach
    void setUp() {
        publisher = mock(ApplicationEventPublisher.class);
        detector = new DeviceOfflineDetector(publisher, 3);
    }

    @Test
    @DisplayName("连续失败达阈值判定离线，且只发一次离线事件")
    void offlineAfterThresholdOnce() {
        detector.onFailure(DEV, "timeout");
        detector.onFailure(DEV, "timeout");
        assertThat(detector.isOffline(DEV)).isFalse();
        assertThat(detector.getFailStreak(DEV)).isEqualTo(2);

        detector.onFailure(DEV, "timeout");
        assertThat(detector.isOffline(DEV)).isTrue();
        assertThat(detector.getFailStreak(DEV)).isEqualTo(3);

        // 继续失败不再重复发布
        detector.onFailure(DEV, "timeout");
        detector.onFailure(DEV, "timeout");

        verify(publisher, times(1)).publishEvent(any(DeviceOfflineEvent.class));
    }

    @Test
    @DisplayName("成功后恢复在线：发在线事件、failStreak 清零、记录最后成功时间")
    void recoversAndResetsStreak() {
        detector.onFailure(DEV, "timeout");
        detector.onFailure(DEV, "timeout");
        detector.onFailure(DEV, "timeout");
        assertThat(detector.isOffline(DEV)).isTrue();

        detector.onSuccess(DEV);

        assertThat(detector.isOffline(DEV)).isFalse();
        assertThat(detector.getFailStreak(DEV)).isZero();
        assertThat(detector.getLastSuccessAt(DEV)).isNotNull();
        verify(publisher, times(1)).publishEvent(any(DeviceOnlineEvent.class));
    }

    @Test
    @DisplayName("心跳成功走成功路径，可把已离线设备拉回在线")
    void heartbeatSuccessRecovers() {
        detector.onFailure(DEV, "e");
        detector.onFailure(DEV, "e");
        detector.onFailure(DEV, "e");

        detector.onHeartbeat(DEV, true, null);

        assertThat(detector.isOffline(DEV)).isFalse();
        assertThat(detector.getLastHeartbeat(DEV)).isNotNull();
        verify(publisher, times(1)).publishEvent(any(DeviceOnlineEvent.class));
    }

    @Test
    @DisplayName("心跳失败累加 failStreak，但不刷新最后成功通信时间")
    void heartbeatFailureDoesNotRefreshLastSuccess() {
        detector.onSuccess(DEV);
        Long lastSuccess = detector.getLastSuccessAt(DEV);
        assertThat(lastSuccess).isNotNull();

        // 简单等 1ms，保证时间戳有可比性
        sleepQuietly();
        detector.onHeartbeat(DEV, false, "心跳读取失败");

        assertThat(detector.getFailStreak(DEV)).isEqualTo(1);
        assertThat(detector.getLastSuccessAt(DEV)).isEqualTo(lastSuccess);
        assertThat(detector.getLastHeartbeat(DEV)).isNotNull();
    }

    @Test
    @DisplayName("从未通信过的设备 failStreak=0、lastSuccessAt=null")
    void freshDeviceState() {
        assertThat(detector.getFailStreak("never-touched")).isZero();
        assertThat(detector.getLastSuccessAt("never-touched")).isNull();
        assertThat(detector.getLastHeartbeat("never-touched")).isNull();
        verify(publisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("离线事件携带连续失败次数与原因，便于现场定位")
    void offlineEventCarriesDetail() {
        ApplicationEventPublisher p = mock(ApplicationEventPublisher.class);
        DeviceOfflineDetector d = new DeviceOfflineDetector(p, 1);

        d.onFailure(DEV, "Connection refused");

        org.mockito.ArgumentCaptor<Object> captor = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(p).publishEvent(captor.capture());
        DeviceOfflineEvent event = (DeviceOfflineEvent) captor.getValue();
        assertThat(event.getDeviceCode()).isEqualTo(DEV);
        assertThat(event.getFailCount()).isEqualTo(1);
        assertThat(event.getReason()).contains("Connection refused");
    }

    @Test
    @DisplayName("阈值小于 1 时按 1 处理，避免配置错误导致永不判离线")
    void thresholdFlooredToOne() {
        DeviceOfflineDetector d = new DeviceOfflineDetector(publisher, 0);
        assertThat(d.getFailThreshold()).isEqualTo(1);

        d.onFailure(DEV, "e");
        assertThat(d.isOffline(DEV)).isTrue();
    }

    private void sleepQuietly() {
        try {
            Thread.sleep(2);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
