package com.warehouse.wcs.controller;

import com.warehouse.wcs.service.position.LocationVersionService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 库位版本管控 REST 接口。
 *
 * <p>前端入口在「表格管理」页：工具栏仓库下拉 + 版本管理抽屉。</p>
 */
@RestController
@RequestMapping("/api/ops/location-versions")
public class LocationVersionController {

    private final LocationVersionService service;

    public LocationVersionController(LocationVersionService service) {
        this.service = service;
    }

    /** 版本列表 + 当前现场概况 */
    @GetMapping("/list")
    public Map<String, Object> list() {
        return service.list();
    }

    /** 上传 / 覆盖仓库版本（只入库不生效，需显式切换） */
    @PostMapping("/import")
    public Map<String, Object> importVersion(@RequestBody Map<String, String> body) {
        String code = body.get("warehouseCode");
        String name = body.get("warehouseName");
        String csv = body.get("csv");
        if (csv == null || csv.trim().isEmpty()) {
            return error("CSV 内容为空");
        }
        return service.importCsv(code, name, csv);
    }

    /** 新建空仓库并立即切换过去（随后在表格里逐个新增库位） */
    @PostMapping("/create-empty")
    public Map<String, Object> createEmpty(@RequestBody Map<String, String> body) {
        String code = body.get("warehouseCode");
        String name = body.get("warehouseName");
        if (code == null || code.trim().isEmpty()) return error("仓库编码不能为空");
        return service.createEmptyAndSwitch(code, name);
    }

    /** 切换到指定仓库（硬守卫：未完成任务/蓄单订单/活锁） */
    @PostMapping("/switch")
    public Map<String, Object> switchVersion(@RequestBody Map<String, String> body) {
        String code = body.get("warehouseCode");
        if (code == null || code.trim().isEmpty()) return error("仓库编码不能为空");
        return service.switchTo(code);
    }

    /** 回退到切换前现场（可反复来回） */
    @PostMapping("/rollback")
    public Map<String, Object> rollback() {
        return service.rollback();
    }

    /** 删除版本（当前生效版本禁止删除） */
    @DeleteMapping("/{warehouseCode}")
    public Map<String, Object> delete(@PathVariable String warehouseCode) {
        return service.delete(warehouseCode);
    }

    private Map<String, Object> error(String message) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("success", false);
        m.put("message", message);
        return m;
    }
}
