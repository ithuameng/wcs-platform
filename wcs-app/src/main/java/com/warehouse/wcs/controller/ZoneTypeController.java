package com.warehouse.wcs.controller;

import com.warehouse.wcs.entity.ZoneTypeEntity;
import com.warehouse.wcs.mapper.ZoneTypeMapper;
import com.warehouse.wcs.model.ZoneTypeConfig;
import com.warehouse.wcs.service.config.ZoneTypeConfigService;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 库位区域类型管理 REST API
 *
 * 提供区域类型的查询、新增、修改、删除功能。
 * 保存/删除操作后会自动刷新内存缓存。
 * 路径前缀：/api/zone-type
 */
@RestController
@RequestMapping("/api/zone-type")
public class ZoneTypeController {

    private final ZoneTypeConfigService zoneTypeConfigService;
    private final ZoneTypeMapper zoneTypeMapper;

    public ZoneTypeController(ZoneTypeConfigService zoneTypeConfigService,
                              ZoneTypeMapper zoneTypeMapper) {
        this.zoneTypeConfigService = zoneTypeConfigService;
        this.zoneTypeMapper = zoneTypeMapper;
    }

    /**
     * 获取所有区域类型（内存快照）
     */
    @GetMapping("/list")
    public Map<String, Object> listAll() {
        List<ZoneTypeConfig> configs = zoneTypeConfigService.getAll();
        List<Map<String, Object>> list = new ArrayList<>();
        for (ZoneTypeConfig c : configs) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("zoneCode", c.getZoneCode());
            m.put("zoneName", c.getZoneName());
            m.put("zoneCategory", c.getZoneCategory());
            m.put("allowedStates", c.getAllowedStates());
            m.put("sortOrder", c.getSortOrder());
            m.put("enabled", c.isEnabled());
            list.add(m);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", list);
        return result;
    }

    /**
     * 获取所有区域类型（数据库原始数据，供编辑使用）
     */
    @GetMapping("/db-list")
    public Map<String, Object> listFromDb() {
        List<ZoneTypeEntity> entities = zoneTypeMapper.selectList(null);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", entities != null ? entities : Collections.emptyList());
        return result;
    }

    /**
     * 按ID获取区域类型详情
     */
    @GetMapping("/{id}")
    public Map<String, Object> getById(@PathVariable Long id) {
        ZoneTypeEntity entity = zoneTypeMapper.selectById(id);
        Map<String, Object> result = new LinkedHashMap<>();
        if (entity == null) {
            result.put("success", false);
            result.put("message", "区域类型不存在: " + id);
        } else {
            result.put("success", true);
            result.put("data", entity);
        }
        return result;
    }

    /**
     * 保存或更新区域类型
     */
    @PostMapping("/save")
    public Map<String, Object> save(@RequestBody ZoneTypeEntity entity) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            if (entity.getZoneCode() == null || entity.getZoneCode().isEmpty()) {
                result.put("success", false);
                result.put("message", "区域编码不能为空");
                return result;
            }
            if (entity.getZoneName() == null || entity.getZoneName().isEmpty()) {
                result.put("success", false);
                result.put("message", "区域名称不能为空");
                return result;
            }
            if (entity.getZoneCategory() == null || entity.getZoneCategory().isEmpty()) {
                result.put("success", false);
                result.put("message", "区域大类不能为空");
                return result;
            }
            // 设置默认值
            if (entity.getEnabled() == null) entity.setEnabled(true);
            if (entity.getSortOrder() == null) entity.setSortOrder(0);

            if (entity.getId() != null) {
                zoneTypeMapper.updateById(entity);
            } else {
                zoneTypeMapper.insert(entity);
            }
            // 保存后自动刷新内存缓存，无需手动 reload
            zoneTypeConfigService.reload();
            result.put("success", true);
            result.put("message", "区域类型已保存: " + entity.getZoneName());
            result.put("data", entity);
        } catch (Exception e) {
            result.put("success", false);
            result.put("message", "保存失败: " + e.getMessage());
        }
        return result;
    }

    /**
     * 删除区域类型
     */
    @PostMapping("/delete/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        Map<String, Object> result = new LinkedHashMap<>();
        ZoneTypeEntity entity = zoneTypeMapper.selectById(id);
        if (entity == null) {
            result.put("success", false);
            result.put("message", "区域类型不存在: " + id);
        } else {
            zoneTypeMapper.deleteById(id);
            // 删除后自动刷新内存缓存
            zoneTypeConfigService.reload();
            result.put("success", true);
            result.put("message", "已删除区域类型: " + entity.getZoneName());
        }
        return result;
    }

    /**
     * 重新加载区域类型配置到内存
     */
    @PostMapping("/reload")
    public Map<String, Object> reload() {
        zoneTypeConfigService.reload();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "区域类型配置已重新加载，当前共 " + zoneTypeConfigService.getAllZoneCodes().size() + " 个区域");
        return result;
    }

    /**
     * 获取区域大类枚举（供前端下拉框使用）
     */
    @GetMapping("/categories")
    public Map<String, Object> categories() {
        Set<String> categories = new LinkedHashSet<>();
        for (ZoneTypeConfig c : zoneTypeConfigService.getAll()) {
            categories.add(c.getZoneCategory());
        }
        // 补充所有已知大类
        categories.add("BUFFER");
        categories.add("DOCK");
        categories.add("CONVEYOR");
        categories.add("STORAGE");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", new ArrayList<>(categories));
        return result;
    }
}
