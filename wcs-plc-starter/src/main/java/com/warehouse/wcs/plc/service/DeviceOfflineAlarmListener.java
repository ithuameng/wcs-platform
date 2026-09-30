package com.warehouse.wcs.plc.service;

import com.warehouse.wcs.plc.core.DeviceOfflineEvent;
import com.warehouse.wcs.plc.core.DeviceOnlineEvent;
import com.warehouse.wcs.plc.entity.PlcAlarmRecordEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 设备离线/恢复 告警监听器
 *
 * <p>订阅 {@link DeviceOfflineEvent} / {@link DeviceOnlineEvent}：
 * <ul>
 *   <li>离线 → 写入告警表（ruleCode=DEVICE_OFFLINE，alarmType=DEVICE_OFFLINE，level=CRITICAL），
 *       复用现有告警查询/确认/关闭链路；同一设备已有活动告警时去重不重复建；
 *       若配置了全局钉钉 token，同时推送群通知；</li>
 *   <li>恢复 → 自动关闭该设备的离线活动告警（复用 closeByRuleAndDevice 恢复机制），
 *       并推送恢复通知。</li>
 * </ul>
 *
 * <p>设备级离线通知与规则引擎无关（不是变量条件触发），因此不占规则/动作日志链路。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DeviceOfflineAlarmListener {

    private static final Logger log = LoggerFactory.getLogger(DeviceOfflineAlarmListener.class);

    /** 告警表中的规则编码约定（与规则引擎的规则编码命名空间天然隔离，固定前缀） */
    public static final String RULE_CODE = "DEVICE_OFFLINE";

    private final PlcAlarmRecordService alarmService;

    /** 是否推送设备离线/恢复到钉钉（需 wcs.plc.dingtalk.enabled=true 且配置 access-token） */
    @Value("${wcs.plc.dingtalk.device-offline-notify:true}")
    private boolean dingtalkNotify;

    @Autowired(required = false)
    private DingTalkNotifier dingTalkNotifier;

    public DeviceOfflineAlarmListener(PlcAlarmRecordService alarmService) {
        this.alarmService = alarmService;
    }

    @EventListener
    public void onOffline(DeviceOfflineEvent event) {
        String deviceCode = event.getDeviceCode();
        try {
            // 去重：同一设备已有活动离线告警则不重复创建
            if (alarmService.existsActive(RULE_CODE, deviceCode)) {
                return;
            }
            PlcAlarmRecordEntity record = new PlcAlarmRecordEntity();
            record.setRuleCode(RULE_CODE);
            record.setDeviceCode(deviceCode);
            record.setAlarmLevel("CRITICAL");
            record.setAlarmType("DEVICE_OFFLINE");
            record.setAlarmMessage(String.format("【设备离线】%s 连续 %d 次读取失败，已停止采集：%s",
                    deviceCode, event.getFailCount(), event.getReason()));
            record.setSnapshotValue("{}");
            record.setPayload("{}");
            alarmService.createAlarm(record);
            log.warn("设备离线告警已记录: {}", deviceCode);
        } catch (Exception e) {
            log.error("设备离线告警落库失败 {}: {}", deviceCode, e.getMessage());
        }
        pushDingTalk(String.format("【WCS设备离线】%s 已离线（连续 %d 次读取失败），请检查网络/设备电源",
                deviceCode, event.getFailCount()));
    }

    @EventListener
    public void onOnline(DeviceOnlineEvent event) {
        String deviceCode = event.getDeviceCode();
        try {
            // 自动关闭该设备的活动离线告警
            int closed = alarmService.closeByRuleAndDevice(RULE_CODE, deviceCode);
            if (closed > 0) {
                log.info("设备恢复在线，已自动关闭 {} 条离线告警: {}", closed, deviceCode);
            }
        } catch (Exception e) {
            log.error("设备恢复告警关闭失败 {}: {}", deviceCode, e.getMessage());
        }
        pushDingTalk(String.format("【WCS设备恢复】%s 已恢复在线，采集已自动恢复", deviceCode));
    }

    /**
     * 服务重启兜底：离线判定状态机（offline/failCount）是进程内存，随重启清空。
     * 重启后设备连上会走"全新在线"路径（prev=null），不再触发 DeviceOnlineEvent，
     * 数据库遗留的 DEVICE_OFFLINE 活动告警因此无法自动恢复。
     * 此处启动完成后统一关闭；若设备实际仍离线，轮询引擎会在 fail-threshold 次失败后重新建告警，闭环不破。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        try {
            int closed = alarmService.closeByRule(RULE_CODE);
            if (closed > 0) {
                log.info("启动兜底：关闭 {} 条遗留设备离线活动告警（服务重启导致状态机失同步）", closed);
            }
        } catch (Exception e) {
            log.error("启动兜底关闭遗留离线告警失败: {}", e.getMessage());
        }
    }

    private void pushDingTalk(String message) {
        if (!dingtalkNotify || dingTalkNotifier == null) {
            return;
        }
        try {
            if (dingTalkNotifier.isGlobalConfigured()) {
                dingTalkNotifier.sendTextWithGlobalToken(message);
            }
        } catch (Exception e) {
            // 推送失败不影响主流程，告警表已有记录兜底
            log.warn("设备离线钉钉推送失败: {}", e.getMessage());
        }
    }
}
