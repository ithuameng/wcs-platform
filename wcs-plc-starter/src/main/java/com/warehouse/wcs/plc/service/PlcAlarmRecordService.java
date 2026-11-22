package com.warehouse.wcs.plc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.warehouse.wcs.plc.core.PlcAlarmLifecycleEvent;
import com.warehouse.wcs.plc.entity.PlcAlarmRecordEntity;
import com.warehouse.wcs.plc.mapper.PlcAlarmRecordMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 告警管理服务
 */
@Service
public class PlcAlarmRecordService {

    private final PlcAlarmRecordMapper alarmMapper;

    /** 生命周期事件发布（RAISED/ACKED/SHELVED/CLOSED → NotificationSseBridge 转 SSE 推送顶栏铃铛） */
    private final ApplicationEventPublisher eventPublisher;

    public PlcAlarmRecordService(PlcAlarmRecordMapper alarmMapper, ApplicationEventPublisher eventPublisher) {
        this.alarmMapper = alarmMapper;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 创建告警记录
     */
    public PlcAlarmRecordEntity createAlarm(PlcAlarmRecordEntity record) {
        record.setAlarmStatus("ACTIVE");
        alarmMapper.insert(record);
        eventPublisher.publishEvent(new PlcAlarmLifecycleEvent("RAISED", record));
        return record;
    }

    /**
     * 确认告警
     */
    public boolean ackAlarm(Long id, String operator, String remark) {
        PlcAlarmRecordEntity record = alarmMapper.selectById(id);
        if (record == null || !"ACTIVE".equals(record.getAlarmStatus())) {
            return false;
        }
        record.setAlarmStatus("ACK");
        record.setAckBy(operator);
        record.setAckTime(LocalDateTime.now());
        record.setAckRemark(remark);
        alarmMapper.updateById(record);
        eventPublisher.publishEvent(new PlcAlarmLifecycleEvent("ACKED", record));
        return true;
    }

    /**
     * 批量确认告警
     */
    public int ackAlarmBatch(List<Long> ids, String operator, String remark) {
        int count = 0;
        for (Long id : ids) {
            if (ackAlarm(id, operator, remark)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 关闭告警（自动恢复）
     */
    public boolean closeAlarm(Long id) {
        PlcAlarmRecordEntity record = alarmMapper.selectById(id);
        if (record == null || "CLOSED".equals(record.getAlarmStatus())) {
            return false;
        }
        record.setAlarmStatus("CLOSED");
        record.setRecoveredAt(LocalDateTime.now());
        alarmMapper.updateById(record);
        eventPublisher.publishEvent(new PlcAlarmLifecycleEvent("CLOSED", record));
        return true;
    }

    /**
     * 告警静默
     */
    public boolean shelveAlarm(Long id, String operator) {
        PlcAlarmRecordEntity record = alarmMapper.selectById(id);
        if (record == null || !"ACTIVE".equals(record.getAlarmStatus())) {
            return false;
        }
        record.setAlarmStatus("SHELVED");
        record.setAckBy(operator);
        record.setAckTime(LocalDateTime.now());
        alarmMapper.updateById(record);
        eventPublisher.publishEvent(new PlcAlarmLifecycleEvent("SHELVED", record));
        return true;
    }

    /**
     * 根据规则编码和设备编码关闭所有活动告警（设备恢复时自动调用）
     */
    public int closeByRuleAndDevice(String ruleCode, String deviceCode) {
        LambdaQueryWrapper<PlcAlarmRecordEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcAlarmRecordEntity::getRuleCode, ruleCode)
               .eq(PlcAlarmRecordEntity::getDeviceCode, deviceCode)
               .in(PlcAlarmRecordEntity::getAlarmStatus, "ACTIVE", "ACK");
        List<PlcAlarmRecordEntity> activeAlarms = alarmMapper.selectList(wrapper);
        for (PlcAlarmRecordEntity alarm : activeAlarms) {
            alarm.setAlarmStatus("CLOSED");
            alarm.setRecoveredAt(LocalDateTime.now());
            alarmMapper.updateById(alarm);
            eventPublisher.publishEvent(new PlcAlarmLifecycleEvent("CLOSED", alarm));
        }
        return activeAlarms.size();
    }

    /**
     * 根据规则编码关闭该规则下所有活动告警（服务重启后状态机失同步的兜底恢复）
     */
    public int closeByRule(String ruleCode) {
        LambdaQueryWrapper<PlcAlarmRecordEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcAlarmRecordEntity::getRuleCode, ruleCode)
               .in(PlcAlarmRecordEntity::getAlarmStatus, "ACTIVE", "ACK");
        List<PlcAlarmRecordEntity> activeAlarms = alarmMapper.selectList(wrapper);
        for (PlcAlarmRecordEntity alarm : activeAlarms) {
            alarm.setAlarmStatus("CLOSED");
            alarm.setRecoveredAt(LocalDateTime.now());
            alarmMapper.updateById(alarm);
            eventPublisher.publishEvent(new PlcAlarmLifecycleEvent("CLOSED", alarm));
        }
        return activeAlarms.size();
    }

    /**
     * 分页查询告警记录
     */
    public Map<String, Object> pageQuery(int page, int size, String deviceCode,
                                          String alarmLevel, String alarmStatus,
                                          String startTime, String endTime) {
        LambdaQueryWrapper<PlcAlarmRecordEntity> wrapper = new LambdaQueryWrapper<>();
        if (deviceCode != null && !deviceCode.isEmpty()) {
            wrapper.eq(PlcAlarmRecordEntity::getDeviceCode, deviceCode);
        }
        if (alarmLevel != null && !alarmLevel.isEmpty()) {
            wrapper.eq(PlcAlarmRecordEntity::getAlarmLevel, alarmLevel);
        }
        if (alarmStatus != null && !alarmStatus.isEmpty()) {
            wrapper.eq(PlcAlarmRecordEntity::getAlarmStatus, alarmStatus);
        }
        if (startTime != null && !startTime.isEmpty()) {
            wrapper.ge(PlcAlarmRecordEntity::getCreateTime, startTime + " 00:00:00");
        }
        if (endTime != null && !endTime.isEmpty()) {
            wrapper.le(PlcAlarmRecordEntity::getCreateTime, endTime + " 23:59:59");
        }
        wrapper.orderByDesc(PlcAlarmRecordEntity::getCreateTime);

        Page<PlcAlarmRecordEntity> resultPage = alarmMapper.selectPage(new Page<>(page, size), wrapper);

        Map<String, Object> result = new HashMap<>();
        result.put("records", resultPage.getRecords());
        result.put("total", resultPage.getTotal());
        result.put("page", resultPage.getCurrent());
        result.put("size", resultPage.getSize());
        return result;
    }

    /**
     * 获取活动告警列表
     */
    public List<PlcAlarmRecordEntity> getActiveAlarms() {
        LambdaQueryWrapper<PlcAlarmRecordEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.in(PlcAlarmRecordEntity::getAlarmStatus, "ACTIVE", "ACK")
               .orderByDesc(PlcAlarmRecordEntity::getCreateTime);
        return alarmMapper.selectList(wrapper);
    }

    /**
     * 获取今日告警统计
     */
    public Map<String, Integer> getTodayStats() {
        LocalDateTime todayStart = LocalDateTime.now().withHour(0).withMinute(0).withSecond(0).withNano(0);

        LambdaQueryWrapper<PlcAlarmRecordEntity> totalWrapper = new LambdaQueryWrapper<>();
        totalWrapper.ge(PlcAlarmRecordEntity::getCreateTime, todayStart);
        int total = alarmMapper.selectCount(totalWrapper).intValue();

        LambdaQueryWrapper<PlcAlarmRecordEntity> activeWrapper = new LambdaQueryWrapper<>();
        activeWrapper.ge(PlcAlarmRecordEntity::getCreateTime, todayStart)
                     .in(PlcAlarmRecordEntity::getAlarmStatus, "ACTIVE", "ACK");
        int active = alarmMapper.selectCount(activeWrapper).intValue();

        Map<String, Integer> stats = new HashMap<>();
        stats.put("total", total);
        stats.put("active", active);
        return stats;
    }

    /**
     * 获取活动告警数量（用于 badge 提醒）
     */
    public int getActiveCount() {
        LambdaQueryWrapper<PlcAlarmRecordEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcAlarmRecordEntity::getAlarmStatus, "ACTIVE");
        return alarmMapper.selectCount(wrapper).intValue();
    }

    /**
     * 是否已存在同源活动告警（同规则+同设备），用于 LEVEL 模式去重
     */
    public boolean existsActive(String ruleCode, String deviceCode) {
        if (ruleCode == null || deviceCode == null) {
            return false;
        }
        LambdaQueryWrapper<PlcAlarmRecordEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcAlarmRecordEntity::getRuleCode, ruleCode)
               .eq(PlcAlarmRecordEntity::getDeviceCode, deviceCode)
               .in(PlcAlarmRecordEntity::getAlarmStatus, "ACTIVE", "ACK");
        return alarmMapper.selectCount(wrapper) > 0;
    }
}
