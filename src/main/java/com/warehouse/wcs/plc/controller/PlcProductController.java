package com.warehouse.wcs.plc.controller;

import com.warehouse.wcs.entity.PlcProductEntity;
import com.warehouse.wcs.plc.core.DriverRegistry;
import com.warehouse.wcs.plc.service.PlcProductService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * PLC 产品模板管理 REST API。
 *
 * <p>路径前缀：/api/plc/product
 * <p>提供产品模板的 CRUD 和协议列表查询。
 */
@RestController
@RequestMapping("/api/plc/product")
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcProductController {

    private final PlcProductService productService;
    private final DriverRegistry driverRegistry;

    public PlcProductController(PlcProductService productService,
                                DriverRegistry driverRegistry) {
        this.productService = productService;
        this.driverRegistry = driverRegistry;
    }

    /** 获取所有已注册的协议类型 */
    @GetMapping("/protocols")
    public Map<String, Object> getProtocols() {
        return ok("data", driverRegistry.getRegisteredProtocols());
    }

    /** 产品列表 */
    @GetMapping("/list")
    public Map<String, Object> list(@RequestParam(required = false) String protocol) {
        List<Map<String, Object>> data = new ArrayList<>();
        for (PlcProductEntity p : productService.listAll()) {
            if (protocol != null && !protocol.equalsIgnoreCase(p.getProtocol())) {
                continue;
            }
            data.add(toMap(p));
        }
        return ok("data", data);
    }

    /** 保存产品（新增或更新） */
    @PostMapping("/save")
    public Map<String, Object> save(@RequestBody PlcProductEntity entity) {
        try {
            PlcProductEntity saved = productService.save(entity);
            return ok("data", toMap(saved));
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 删除产品 */
    @PostMapping("/delete/{productCode}")
    public Map<String, Object> delete(@PathVariable String productCode) {
        try {
            boolean ok = productService.delete(productCode);
            return result(ok, ok ? "删除成功" : "产品不存在");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 刷新产品缓存 */
    @PostMapping("/reload")
    public Map<String, Object> reload() {
        try {
            productService.reloadCache();
            return result(true, "产品缓存已刷新");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    // ==================== 工具 ====================

    private Map<String, Object> toMap(PlcProductEntity p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("productCode", p.getProductCode());
        m.put("productName", p.getProductName());
        m.put("protocol", p.getProtocol());
        m.put("plcType", p.getPlcType());
        m.put("defaultIp", p.getDefaultIp());
        m.put("defaultPort", p.getDefaultPort());
        m.put("defaultRack", p.getDefaultRack());
        m.put("defaultSlot", p.getDefaultSlot());
        m.put("defaultUnitId", p.getDefaultUnitId());
        m.put("defaultPollInterval", p.getDefaultPollInterval());
        m.put("enabled", p.getEnabled());
        m.put("remark", p.getRemark());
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
