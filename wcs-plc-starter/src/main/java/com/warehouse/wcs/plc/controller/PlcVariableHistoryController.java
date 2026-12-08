package com.warehouse.wcs.plc.controller;

import com.warehouse.wcs.plc.service.PlcVariableHistoryService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PLC 变量值历史数据 REST API（路径前缀 /api/plc/variable/history）
 *
 * 用途：查询某设备某变量在一段时间内的历史值，供前端绘制趋势曲线、事故回溯、趋势分析。
 *
 * 接口：
 *   GET /api/plc/variable/history?deviceCode=DEV-S7-03&varName=motorTemp
 *        &start=2026-08-30 00:00:00&end=2026-08-30 23:59:59&limit=2000
 *   start/end 可省略（默认最近 24 小时），格式 yyyy-MM-dd HH:mm:ss 或 yyyy-MM-dd。
 *
 *   GET /api/plc/variable/history/aggregate?deviceCode=DEV-S7-03&varName=motorTemp
 *        &start=...&end=...&bucketSeconds=60
 *   按时间桶聚合 MIN/MAX/AVG，用于大跨度趋势曲线降采样（点数 = 跨度/桶）。
 *
 * 返回：{success, data:{points:[{time, value}], total}}
 *       聚合返回 {success, data:{points:[{time, minValue, maxValue, avgValue, count}], total}}
 */
@RestController
@RequestMapping("/api/plc/variable/history")
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcVariableHistoryController {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final PlcVariableHistoryService historyService;

    public PlcVariableHistoryController(PlcVariableHistoryService historyService) {
        this.historyService = historyService;
    }

    @GetMapping
    public Map<String, Object> history(@RequestParam("deviceCode") String deviceCode,
                                       @RequestParam("varName") String varName,
                                       @RequestParam(value = "start", required = false) String start,
                                       @RequestParam(value = "end", required = false) String end,
                                       @RequestParam(value = "limit", defaultValue = "0") int limit) {
        LocalDateTime startTime = parseTime(start);
        LocalDateTime endTime = parseTime(end);
        List<Map<String, Object>> points = historyService.queryHistory(
                deviceCode, varName, startTime, endTime, limit);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("deviceCode", deviceCode);
        data.put("varName", varName);
        data.put("points", points);
        data.put("total", points.size());

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("data", data);
        return r;
    }

    /**
     * 按时间桶聚合查询（MIN/MAX/AVG），用于大跨度趋势曲线降采样，点数可控且不丢峰值。
     * bucketSeconds 缺省按 60 秒；start/end 缺省最近 24 小时。
     */
    @GetMapping("/aggregate")
    public Map<String, Object> aggregate(@RequestParam("deviceCode") String deviceCode,
                                         @RequestParam("varName") String varName,
                                         @RequestParam(value = "start", required = false) String start,
                                         @RequestParam(value = "end", required = false) String end,
                                         @RequestParam(value = "bucketSeconds", defaultValue = "60") long bucketSeconds) {
        LocalDateTime startTime = parseTime(start);
        LocalDateTime endTime = parseTime(end);
        List<Map<String, Object>> points = historyService.queryAggregate(
                deviceCode, varName, startTime, endTime, bucketSeconds);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("deviceCode", deviceCode);
        data.put("varName", varName);
        data.put("bucketSeconds", bucketSeconds);
        data.put("points", points);
        data.put("total", points.size());

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("data", data);
        return r;
    }

    /** 解析时间参数，支持 yyyy-MM-dd HH:mm:ss 与 yyyy-MM-dd，空串返回 null（表示默认） */
    private static LocalDateTime parseTime(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String s = raw.trim();
        try {
            if (s.length() == 10) {
                return LocalDateTime.parse(s + " 00:00:00", DT_FMT);
            }
            return LocalDateTime.parse(s, DT_FMT);
        } catch (Exception e) {
            throw new IllegalArgumentException("时间格式不正确: " + raw + "（应为 yyyy-MM-dd HH:mm:ss 或 yyyy-MM-dd）");
        }
    }
}
