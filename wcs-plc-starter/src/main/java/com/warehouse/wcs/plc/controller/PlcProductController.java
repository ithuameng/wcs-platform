package com.warehouse.wcs.plc.controller;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcProductEntity;
import com.warehouse.wcs.plc.entity.PlcProductVariableEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.core.DriverRegistry;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcProductService;
import com.warehouse.wcs.plc.service.PlcProductVariableService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * PLC 产品模板管理 REST API。
 *
 * <p>路径前缀：/api/plc/product
 * <p>提供产品模板的 CRUD、协议列表查询，以及产品物模型点表的查询/替换/同步。
 */
@RestController
@RequestMapping("/api/plc/product")
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcProductController {

    private final PlcProductService productService;
    private final DriverRegistry driverRegistry;
    private final PlcProductVariableService productVariableService;
    private final PlcVariableService variableService;
    private final PlcDeviceService deviceService;

    public PlcProductController(PlcProductService productService,
                                DriverRegistry driverRegistry,
                                PlcProductVariableService productVariableService,
                                PlcVariableService variableService,
                                PlcDeviceService deviceService) {
        this.productService = productService;
        this.driverRegistry = driverRegistry;
        this.productVariableService = productVariableService;
        this.variableService = variableService;
        this.deviceService = deviceService;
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

    /** 获取产品的物模型点表（设备从这里继承） */
    @GetMapping("/{productCode}/variables")
    public Map<String, Object> getProductVariables(@PathVariable String productCode) {
        return ok("data", productVariableService.listByProductCode(productCode));
    }

    /** 整体替换产品的物模型点表（先删后插，幂等） */
    @PostMapping("/{productCode}/variables/replace")
    public Map<String, Object> replaceProductVariables(@PathVariable String productCode,
                                                       @RequestBody List<PlcProductVariableEntity> points) {
        try {
            productVariableService.replaceAll(productCode, points);
            productService.bumpVersion(productCode);
            return result(true, "物模型点表已保存");
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 预览产品物模型与继承设备的点表差异（不落库） */
    @PostMapping("/{productCode}/sync-diff")
    public Map<String, Object> syncDiff(@PathVariable String productCode) {
        try {
            return ok("data", productService.syncDiff(productCode));
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 将产品最新物模型差量同步到所有继承设备 */
    @PostMapping("/{productCode}/sync-apply")
    public Map<String, Object> syncApply(@PathVariable String productCode) {
        try {
            return ok("data", productService.applySync(productCode));
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /**
     * 将产品物模型点表同步到所有继承该产品的设备（覆盖同名点，设备私有额外点保留）。
     * 对应 NexIoT「物模型下发」：改一次产品模板，批量生效到设备，但需人工触发，避免误伤在产线。
     */
    @PostMapping("/{productCode}/sync")
    public Map<String, Object> syncToDevices(@PathVariable String productCode) {
        try {
            List<PlcProductVariableEntity> template = productVariableService.listByProductCode(productCode);
            if (template.isEmpty()) {
                return result(false, "该产品暂无物模型点表");
            }
            int devCount = 0, pointCount = 0;
            for (PlcDeviceEntity d : deviceService.listAll()) {
                if (productCode.equals(d.getProductCode())) {
                    for (PlcProductVariableEntity t : template) {
                        PlcVariableEntity v = new PlcVariableEntity();
                        v.setDeviceCode(d.getDeviceCode());
                        v.setVarName(t.getVarName());
                        v.setVarAddress(t.getVarAddress());
                        v.setDataType(t.getDataType());
                        v.setReadWrite(t.getReadWrite());
                        v.setWriteVerify(t.getWriteVerify());
                        v.setPollEnable(t.getPollEnable());
                        v.setPollInterval(t.getPollInterval());
                        v.setStrLength(t.getStrLength());
                        v.setRemark(t.getRemark());
                        variableService.save(v);
                        pointCount++;
                    }
                    devCount++;
                }
            }
            return result(true, "已同步到 " + devCount + " 台设备，共 " + pointCount + " 个点");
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
