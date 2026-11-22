package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcAlarmRecordEntity;

/**
 * PLC 告警生命周期事件 —— PlcAlarmRecordService 在状态变更落库后发布。
 *
 * <p>type 取值：
 * <ul>
 *   <li>{@code RAISED} — 新告警创建（createAlarm）；</li>
 *   <li>{@code ACKED} — 人工确认（ackAlarm）；</li>
 *   <li>{@code SHELVED} — 静默（shelveAlarm）；</li>
 *   <li>{@code CLOSED} — 关闭/自动恢复（closeAlarm / closeByRuleAndDevice / closeByRule）。</li>
 * </ul>
 *
 * <p>订阅方式：{@code @EventListener} 监听本类。
 * 系统内置订阅者：NotificationSseBridge（转 SSE 实时推送顶栏铃铛）。
 */
public class PlcAlarmLifecycleEvent {

    /** 生命周期动作 */
    private final String type;
    /** 变更后的完整记录（状态字段已是新值） */
    private final PlcAlarmRecordEntity alarm;
    private final long timestamp;

    public PlcAlarmLifecycleEvent(String type, PlcAlarmRecordEntity alarm) {
        this.type = type;
        this.alarm = alarm;
        this.timestamp = System.currentTimeMillis();
    }

    public String getType() {
        return type;
    }

    public PlcAlarmRecordEntity getAlarm() {
        return alarm;
    }

    public long getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return "PlcAlarmLifecycleEvent{type=" + type + ", id=" + alarm.getId()
                + ", device='" + alarm.getDeviceCode() + "', rule='" + alarm.getRuleCode() + "'}";
    }
}
