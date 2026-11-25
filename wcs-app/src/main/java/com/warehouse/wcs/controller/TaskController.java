package com.warehouse.wcs.controller;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.service.task.TaskCreateService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 通用任务建单接口 — 面向所有上游系统（WMS/MES/ERP/WES...）。
 *
 * <p>POST /api/tasks/{directionCode}，方向码来自 t_direction 字典；
 * 旧 /api/wms/tasks/* 接口保留兼容，内部同样走 TaskCreateService。</p>
 */
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private static final int DEFAULT_PRIORITY = 99;

    private final TaskCreateService taskCreateService;

    public TaskController(TaskCreateService taskCreateService) {
        this.taskCreateService = taskCreateService;
    }

    @PostMapping("/{directionCode}")
    public Map<String, Object> create(@PathVariable String directionCode,
                                      @RequestBody Map<String, String> body) {
        String taskNo = require(body, "taskNo");
        String fromCode = require(body, "fromCode");
        String toCode = body.get("toCode");
        if (toCode != null && toCode.trim().isEmpty()) {
            toCode = null;
        }
        Integer maxHeight = parseMaxHeight(body.get("maxHeight"));
        int priority = parsePriority(body.get("priority"));
        TaskSource source = TaskCreateService.parseSource(body.get("source"));
        return taskCreateService.create(directionCode, taskNo, fromCode, toCode,
                maxHeight, priority, source, true);
    }

    private static Integer parseMaxHeight(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("maxHeight 必须为整数: " + raw);
        }
    }

    private static int parsePriority(String raw) {
        if (raw == null || raw.trim().isEmpty()) return DEFAULT_PRIORITY;
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 0 || value > 999) {
                throw new IllegalArgumentException("priority 必须为 0~999 的整数: " + raw);
            }
            return value;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("priority 必须为整数: " + raw);
        }
    }

    private static String require(Map<String, String> body, String key) {
        String value = body.get(key);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("缺少必要字段: " + key);
        }
        return value;
    }
}
