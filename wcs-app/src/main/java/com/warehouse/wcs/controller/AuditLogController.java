package com.warehouse.wcs.controller;

import com.warehouse.wcs.entity.AuditLogEntity;
import com.warehouse.wcs.service.audit.AuditLogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 操作审计日志查询接口（审计查看页用，GET 读操作不触发审计）
 */
@RestController
@RequestMapping("/api/audit")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @GetMapping("/logs")
    public Map<String, Object> logs(
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String module,
            @RequestParam(required = false) Integer success,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "500") int limit) {
        List<AuditLogEntity> logs = auditLogService.query(
                parseTime(startTime), parseTime(endTime), username, module, success, keyword, limit);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", logs.size());
        data.put("logs", logs);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("data", data);
        return r;
    }

    private LocalDateTime parseTime(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return LocalDateTime.parse(s.trim());
        } catch (Exception e) {
            return null;
        }
    }
}
