package com.warehouse.wcs.controller;

import com.warehouse.wcs.service.AuditLogService;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 审计日志 REST API
 *
 * 路径前缀：/api/audit-log
 */
@RestController
@RequestMapping("/api/audit-log")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    /**
     * 分页查询审计日志
     */
    @GetMapping("/list")
    public Map<String, Object> list(@RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "20") int size,
                                     @RequestParam(required = false) String operator,
                                     @RequestParam(required = false) String operateType,
                                     @RequestParam(required = false) String targetType,
                                     @RequestParam(required = false) String startTime,
                                     @RequestParam(required = false) String endTime) {
        try {
            Map<String, Object> data = auditLogService.pageQuery(page, size, operator,
                    operateType, targetType, startTime, endTime);
            return ok("data", data);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    private Map<String, Object> ok(String key, Object data) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put(key, data);
        return r;
    }

    private Map<String, Object> fail(String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", false);
        r.put("message", message);
        return r;
    }
}
