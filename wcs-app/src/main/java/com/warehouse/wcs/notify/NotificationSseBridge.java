package com.warehouse.wcs.notify;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.TaskExceptionEntity;
import com.warehouse.wcs.mapper.TaskExceptionMapper;
import com.warehouse.wcs.model.ExceptionStatus;
import com.warehouse.wcs.plc.entity.PlcAlarmRecordEntity;
import com.warehouse.wcs.plc.core.PlcAlarmLifecycleEvent;
import com.warehouse.wcs.plc.mapper.PlcAlarmRecordMapper;
import com.warehouse.wcs.sse.SsePushService;
import com.warehouse.wcs.service.exception.ExceptionCreatedEvent;
import com.warehouse.wcs.service.exception.ExceptionResolvedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 异常/告警 → SSE 实时推送桥接。
 *
 * <p>链路：底层组件（ExceptionService / PlcAlarmRecordService）发布 Spring 生命周期事件
 * → 本类监听并查询最新计数 → 经 {@link SsePushService} 广播给订阅了
 * {@code exception} / {@code alarm} topic 的浏览器（顶栏铃铛实时刷新）。
 *
 * <p>事件 payload 统一带 {@code count}（服务端算好的最新计数），前端直接赋值，
 * 不做本地加减，避免多端操作时计数漂移；断线重连时由 SSE 连接快照
 * （registerSnapshotProvider 注册的 openCount / activeCount）兜底校正。
 *
 * <p>事件名约定（前端 addEventListener 监听）：
 * <ul>
 *   <li>exception topic：EXCEPTION_CREATED / EXCEPTION_RESOLVED / SNAPSHOT</li>
 *   <li>alarm topic：ALARM_RAISED / ALARM_ACKED / ALARM_SHELVED / ALARM_CLOSED / SNAPSHOT</li>
 * </ul>
 */
@Component
public class NotificationSseBridge {

    private static final Logger log = LoggerFactory.getLogger(NotificationSseBridge.class);

    public static final String TOPIC_EXCEPTION = "exception";
    public static final String TOPIC_ALARM = "alarm";

    private final SsePushService ssePush;
    private final TaskExceptionMapper exceptionMapper;
    private final PlcAlarmRecordMapper alarmMapper;

    public NotificationSseBridge(SsePushService ssePush,
                                 TaskExceptionMapper exceptionMapper,
                                 PlcAlarmRecordMapper alarmMapper) {
        this.ssePush = ssePush;
        this.exceptionMapper = exceptionMapper;
        this.alarmMapper = alarmMapper;

        // 连接快照：新连接建立时立即补发当前计数（解决断线重连/刷新页面后计数校正）
        ssePush.registerSnapshotProvider(TOPIC_EXCEPTION,
                topic -> Map.of("openCount", countOpenExceptions()));
        ssePush.registerSnapshotProvider(TOPIC_ALARM,
                topic -> Map.of("activeCount", countActiveAlarms()));
    }

    // ==================== 异常单事件 ====================

    @EventListener
    public void onExceptionCreated(ExceptionCreatedEvent event) {
        TaskExceptionEntity ex = event.getException();
        ssePush.publish(TOPIC_EXCEPTION, "EXCEPTION_CREATED", payload(
                "count", countOpenExceptions(),
                "exceptionNo", ex.getExceptionNo(),
                "type", ex.getType(),
                "taskNo", ex.getTaskNo(),
                "description", ex.getDescription()));
        log.debug("[SSE] 推送异常新建: {}", ex.getExceptionNo());
    }

    @EventListener
    public void onExceptionResolved(ExceptionResolvedEvent event) {
        TaskExceptionEntity ex = event.getException();
        ssePush.publish(TOPIC_EXCEPTION, "EXCEPTION_RESOLVED", payload(
                "count", countOpenExceptions(),
                "exceptionNo", ex.getExceptionNo(),
                "status", ex.getStatus()));
        log.debug("[SSE] 推送异常处置: {} -> {}", ex.getExceptionNo(), ex.getStatus());
    }

    // ==================== 告警事件 ====================

    @EventListener
    public void onAlarmLifecycle(PlcAlarmLifecycleEvent event) {
        PlcAlarmRecordEntity alarm = event.getAlarm();
        ssePush.publish(TOPIC_ALARM, "ALARM_" + event.getType(), payload(
                "count", countActiveAlarms(),
                "alarmId", alarm.getId(),
                "deviceCode", alarm.getDeviceCode(),
                "alarmLevel", alarm.getAlarmLevel(),
                "alarmMessage", alarm.getAlarmMessage(),
                "ruleCode", alarm.getRuleCode(),
                "status", alarm.getAlarmStatus()));
        log.debug("[SSE] 推送告警{}: id={}", event.getType(), alarm.getId());
    }

    // ==================== 工具 ====================

    /** 待处置异常数（OPEN）——与 /exceptions/summary 的 openCount 同口径 */
    private int countOpenExceptions() {
        Long n = exceptionMapper.selectCount(new LambdaQueryWrapper<TaskExceptionEntity>()
                .eq(TaskExceptionEntity::getStatus, ExceptionStatus.OPEN.name()));
        return n == null ? 0 : n.intValue();
    }

    /** 活动告警数（ACTIVE）——与 /plc/alarm/active-count 同口径 */
    private int countActiveAlarms() {
        Long n = alarmMapper.selectCount(new LambdaQueryWrapper<PlcAlarmRecordEntity>()
                .eq(PlcAlarmRecordEntity::getAlarmStatus, "ACTIVE"));
        return n == null ? 0 : n.intValue();
    }

    private Map<String, Object> payload(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }
}
