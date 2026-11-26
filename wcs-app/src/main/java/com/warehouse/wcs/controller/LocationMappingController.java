package com.warehouse.wcs.controller;

import com.warehouse.wcs.entity.LocationCodeMappingEntity;
import com.warehouse.wcs.service.mapping.LocationCodeMappingService;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 库位编码映射管理接口 — 供前端「配置 / 编码映射」页使用
 *
 * 映射表为空时所有转换自动降级为原样透传，不存在"未配置就报错"的问题。
 */
@RestController
@RequestMapping("/api/ops/location-mappings")
public class LocationMappingController {

    private final LocationCodeMappingService service;

    public LocationMappingController(LocationCodeMappingService service) {
        this.service = service;
    }

    @GetMapping("/list")
    public Map<String, Object> list() {
        return ok(service.listAll());
    }

    @PostMapping("/save")
    public Map<String, Object> save(@RequestBody Map<String, Object> body) {
        try {
            return service.save(str(body, "systemType"), str(body, "externalCode"),
                    str(body, "locationCode"), bool(body, "enabled"), str(body, "remark"));
        } catch (Exception e) {
            return err("保存失败: " + e.getMessage());
        }
    }

    @PostMapping("/delete/{id}")
    public Map<String, Object> delete(@PathVariable("id") Long id) {
        try {
            return service.delete(id)
                    ? ok(null, "映射已删除") : err("映射不存在或已被删除");
        } catch (Exception e) {
            return err("删除失败: " + e.getMessage());
        }
    }

    @PostMapping("/import")
    public Map<String, Object> importCsv(@RequestBody Map<String, Object> body) {
        try {
            return service.importCsv(str(body, "csv"));
        } catch (Exception e) {
            return err("导入失败: " + e.getMessage());
        }
    }

    @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
    public String exportCsv() {
        StringBuilder sb = new StringBuilder("\uFEFF系统类型,外部编码,内部库位编码,是否启用,备注\n");
        List<LocationCodeMappingEntity> rows = service.listAll();
        for (LocationCodeMappingEntity e : rows) {
            sb.append(escape(e.getSystemType())).append(',')
                    .append(escape(e.getExternalCode())).append(',')
                    .append(escape(e.getLocationCode())).append(',')
                    .append(Boolean.FALSE.equals(e.getEnabled()) ? "停用" : "启用").append(',')
                    .append(escape(e.getRemark())).append('\n');
        }
        return sb.toString();
    }

    @PostMapping("/reload")
    public Map<String, Object> reload() {
        try {
            service.reloadCache();
            return ok(null, "映射缓存已重载");
        } catch (Exception e) {
            return err("重载失败: " + e.getMessage());
        }
    }

    // ==================== 工具方法（JDK8 兼容，不用 Map.of） ====================

    private static Map<String, Object> ok(Object data) {
        return ok(data, null);
    }

    private static Map<String, Object> ok(Object data, String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        if (message != null) {
            result.put("message", message);
        }
        result.put("data", data);
        return result;
    }

    private static Map<String, Object> err(String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", false);
        result.put("message", message);
        return result;
    }

    private static String str(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? null : String.valueOf(v);
    }

    private static Boolean bool(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null) {
            return Boolean.TRUE;
        }
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        return Boolean.parseBoolean(String.valueOf(v));
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        String s = String.valueOf(value);
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }
}
