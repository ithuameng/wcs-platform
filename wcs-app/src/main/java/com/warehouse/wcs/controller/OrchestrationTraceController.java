package com.warehouse.wcs.controller;

import com.warehouse.wcs.model.OrchestrationTraceRecord;
import com.warehouse.wcs.service.orchestration.OrchestrationTraceStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 编排追踪 API
 *
 * 提供策略链执行全链路追踪的查询接口。
 * 所有追踪数据存储在内存环形缓冲中，重启后清空。
 */
@RestController
@RequestMapping("/api/orchestration/trace")
public class OrchestrationTraceController {

    private static final Logger log = LoggerFactory.getLogger(OrchestrationTraceController.class);

    private final OrchestrationTraceStore traceStore;

    public OrchestrationTraceController(OrchestrationTraceStore traceStore) {
        this.traceStore = traceStore;
    }

    /**
     * 获取最近 N 条追踪记录（摘要）
     */
    @GetMapping("/list")
    public Map<String, Object> list(
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(required = false) String direction,
            @RequestParam(required = false) String taskNo) {

        List<OrchestrationTraceRecord> records;

        if (taskNo != null && !taskNo.isEmpty()) {
            records = traceStore.getByTaskNo(taskNo);
        } else if (direction != null && !direction.isEmpty()) {
            records = traceStore.getByDirection(direction.toUpperCase(), Math.min(limit, 100));
        } else {
            records = traceStore.getRecent(Math.min(limit, 100));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("total", records.size());
        result.put("records", records);
        return result;
    }

    /**
     * 获取单条追踪详情（全量，含候选位列表）
     */
    @GetMapping("/detail/{traceId}")
    public Map<String, Object> detail(@PathVariable String traceId) {
        OrchestrationTraceRecord record = traceStore.getByTraceId(traceId);

        Map<String, Object> result = new LinkedHashMap<>();
        if (record == null) {
            result.put("success", false);
            result.put("message", "追踪记录未找到: " + traceId);
            return result;
        }

        result.put("success", true);
        result.put("record", record);
        return result;
    }

    /**
     * 获取统计概览
     */
    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("stats", traceStore.getStats());
        return result;
    }

    /**
     * 清空所有追踪记录
     */
    @PostMapping("/clear")
    public Map<String, Object> clear() {
        traceStore.clear();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "追踪记录已清空");
        return result;
    }
}
