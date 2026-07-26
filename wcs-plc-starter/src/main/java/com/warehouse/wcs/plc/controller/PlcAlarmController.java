package com.warehouse.wcs.plc.controller;

import com.warehouse.wcs.plc.entity.PlcAlarmRecordEntity;
import com.warehouse.wcs.plc.service.PlcAlarmRecordService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * PLC 告警管理 REST API
 *
 * 路径前缀：/api/plc/alarm
 */
@RestController
@RequestMapping("/api/plc/alarm")
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcAlarmController {

    private final PlcAlarmRecordService alarmService;

    public PlcAlarmController(PlcAlarmRecordService alarmService) {
        this.alarmService = alarmService;
    }

    /**
     * 分页查询告警记录
     */
    @GetMapping("/list")
    public Map<String, Object> list(@RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "20") int size,
                                     @RequestParam(required = false) String deviceCode,
                                     @RequestParam(required = false) String alarmLevel,
                                     @RequestParam(required = false) String alarmStatus,
                                     @RequestParam(required = false) String startTime,
                                     @RequestParam(required = false) String endTime) {
        try {
            Map<String, Object> data = alarmService.pageQuery(page, size, deviceCode,
                    alarmLevel, alarmStatus, startTime, endTime);
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /**
     * 获取活动告警列表（实时面板用）
     */
    @GetMapping("/active")
    public Map<String, Object> activeAlarms() {
        try {
            List<PlcAlarmRecordEntity> list = alarmService.getActiveAlarms();
            List<Map<String, Object>> data = new ArrayList<Map<String, Object>>();
            for (PlcAlarmRecordEntity a : list) {
                data.add(toAlarmMap(a));
            }
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /**
     * 获取活动告警数量（badge 徽标用）
     */
    @GetMapping("/active-count")
    public Map<String, Object> activeCount() {
        try {
            int count = alarmService.getActiveCount();
            Map<String, Object> data = new HashMap<>();
            data.put("count", count);
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /**
     * 确认告警
     */
    @PostMapping("/ack/{id}")
    public Map<String, Object> ack(@PathVariable Long id,
                                    @RequestBody Map<String, String> body) {
        try {
            String operator = body.getOrDefault("operator", "admin");
            String remark = body.getOrDefault("remark", "");
            boolean ok = alarmService.ackAlarm(id, operator, remark);
            return result(ok, ok ? "确认成功" : "操作失败，告警不存在或状态不正确");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /**
     * 批量确认告警
     */
    @PostMapping("/ack-batch")
    public Map<String, Object> ackBatch(@RequestBody Map<String, Object> body) {
        try {
            @SuppressWarnings("unchecked")
            List<Integer> rawIds = (List<Integer>) body.get("ids");
            String operator = (String) body.getOrDefault("operator", "admin");
            String remark = (String) body.getOrDefault("remark", "");

            List<Long> ids = new ArrayList<Long>();
            for (Integer rawId : rawIds) {
                ids.add(rawId.longValue());
            }
            int count = alarmService.ackAlarmBatch(ids, operator, remark);
            return ok("data", Collections.singletonMap("ackCount", count));
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /**
     * 关闭告警（手动恢复）
     */
    @PostMapping("/close/{id}")
    public Map<String, Object> close(@PathVariable Long id) {
        try {
            boolean ok = alarmService.closeAlarm(id);
            return result(ok, ok ? "已关闭" : "操作失败");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /**
     * 告警静默
     */
    @PostMapping("/shelve/{id}")
    public Map<String, Object> shelve(@PathVariable Long id,
                                       @RequestBody Map<String, String> body) {
        try {
            String operator = body.getOrDefault("operator", "admin");
            boolean ok = alarmService.shelveAlarm(id, operator);
            return result(ok, ok ? "已静默" : "操作失败");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /**
     * 今日告警统计
     */
    @GetMapping("/today-stats")
    public Map<String, Object> todayStats() {
        try {
            Map<String, Integer> stats = alarmService.getTodayStats();
            return ok("data", stats);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    // ==================== 工具方法 ====================

    private Map<String, Object> toAlarmMap(PlcAlarmRecordEntity a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getId());
        m.put("ruleCode", a.getRuleCode());
        m.put("deviceCode", a.getDeviceCode());
        m.put("varName", a.getVarName());
        m.put("alarmLevel", a.getAlarmLevel());
        m.put("alarmType", a.getAlarmType());
        m.put("alarmStatus", a.getAlarmStatus());
        m.put("alarmMessage", a.getAlarmMessage());
        m.put("snapshotValue", a.getSnapshotValue());
        m.put("ackBy", a.getAckBy());
        m.put("ackTime", a.getAckTime());
        m.put("ackRemark", a.getAckRemark());
        m.put("recoveredAt", a.getRecoveredAt());
        m.put("createTime", a.getCreateTime());
        return m;
    }

    private Map<String, Object> ok(String key, Object data) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put(key, data);
        return r;
    }

    private Map<String, Object> result(boolean success, String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", success);
        r.put("message", message);
        return r;
    }

    private Map<String, Object> fail(String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", false);
        r.put("message", message);
        return r;
    }
}
