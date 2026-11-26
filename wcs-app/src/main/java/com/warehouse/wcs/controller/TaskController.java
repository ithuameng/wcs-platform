package com.warehouse.wcs.controller;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.service.task.TaskCreateService;
import com.warehouse.wcs.spi.LocationCodeMappingProvider;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;
import java.util.Map;

/**
 * 通用任务建单接口 — 面向所有上游系统（WMS/MES/ERP/WES...）。
 *
 * <p>POST /api/tasks/{directionCode}，方向码来自 t_direction 字典；
 * 可选 system 参数指定上游系统标识（MES / ERP / WES 等），用于库位编码映射，
 * 未传时按 source 推导（WMS / EXTERNAL / SYSTEM）。
 * 旧 /api/wms/tasks/* 接口保留兼容，内部同样走 TaskCreateService。</p>
 */
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private static final int DEFAULT_PRIORITY = 99;

    private final TaskCreateService taskCreateService;
    private final LocationCodeMappingProvider mappingProvider;

    public TaskController(TaskCreateService taskCreateService,
                          LocationCodeMappingProvider mappingProvider) {
        this.taskCreateService = taskCreateService;
        this.mappingProvider = mappingProvider;
    }

    @PostMapping("/{directionCode}")
    public Map<String, Object> create(@PathVariable String directionCode,
                                      @RequestBody Map<String, String> body) {
        String taskNo = require(body, "taskNo");
        TaskSource source = TaskCreateService.parseSource(body.get("source"));
        String system = resolveSystem(body.get("system"), source);
        String fromCode = mappingProvider.toInternalOrDefault(system, require(body, "fromCode"));
        String toCode = body.get("toCode");
        if (toCode != null && toCode.trim().isEmpty()) {
            toCode = null;
        } else if (toCode != null) {
            toCode = mappingProvider.toInternalOrDefault(system, toCode);
        }
        Integer maxHeight = parseMaxHeight(body.get("maxHeight"));
        int priority = parsePriority(body.get("priority"));
        Map<String, Object> result = taskCreateService.create(directionCode, taskNo, fromCode, toCode,
                maxHeight, priority, source, true);
        return externalize(result, system);
    }

    /**
     * 上游系统标识：优先取显式 system 参数（MES / ERP / WES 等），
     * 未传时按 source 推导（WMS / EXTERNAL / SYSTEM），与映射表的 system_type 对应。
     */
    private static String resolveSystem(String raw, TaskSource source) {
        if (raw == null || raw.trim().isEmpty()) {
            return source.name();
        }
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    /** 建单响应里的 fromCode / toCode 是内部码，回给上游前转回其外部码 */
    private Map<String, Object> externalize(Map<String, Object> result, String system) {
        if (result == null) {
            return result;
        }
        Object from = result.get("fromCode");
        if (from instanceof String && !((String) from).isEmpty()) {
            result.put("fromCode", mappingProvider.toExternalOrDefault(system, (String) from));
        }
        Object to = result.get("toCode");
        if (to instanceof String && !((String) to).isEmpty()) {
            result.put("toCode", mappingProvider.toExternalOrDefault(system, (String) to));
        }
        return result;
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
