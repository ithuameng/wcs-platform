package com.warehouse.wcs.service.mapping;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.LocationCodeMappingEntity;
import com.warehouse.wcs.mapper.LocationCodeMappingMapper;
import com.warehouse.wcs.spi.LocationCodeMappingProvider;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 库位编码映射服务
 *
 * <p>从数据库加载映射关系到内存缓存，提供 O(1) 双向查询。
 * 内部全链路始终使用 t_location.location_code，外部码只在系统边界出现：</p>
 * <ul>
 *   <li>WMS 入口：外部码 → 内部码；</li>
 *   <li>RCS 出口：内部码 → RCS 点位码；</li>
 *   <li>WMS 回调出口：内部码 → WMS 码。</li>
 * </ul>
 *
 * <p>映射表为空或未命中时，default 方法回退原值，现有项目行为完全不变。</p>
 */
@Service
public class LocationCodeMappingService implements LocationCodeMappingProvider {

    private static final Logger log = LoggerFactory.getLogger(LocationCodeMappingService.class);

    /** 系统类型：字母开头，2~16 位字母/数字/下划线，覆盖 WMS/RCS/EXTERNAL/MES/ERP/WES 等 */
    private static final Pattern SYSTEM_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{1,15}$");

    private final LocationCodeMappingMapper mapper;

    /** 缓存键：systemType + "|" + code */
    private final ConcurrentHashMap<String, String> externalToInternal = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> internalToExternal = new ConcurrentHashMap<>();

    public LocationCodeMappingService(LocationCodeMappingMapper mapper) {
        this.mapper = mapper;
    }

    @PostConstruct
    public void init() {
        reloadCache();
    }

    // ==================== 双向查询 ====================

    @Override
    public String toInternal(String systemType, String externalCode) {
        if (systemType == null || externalCode == null) {
            return null;
        }
        return externalToInternal.get(cacheKey(systemType, externalCode));
    }

    @Override
    public String toExternal(String systemType, String locationCode) {
        if (systemType == null || locationCode == null) {
            return null;
        }
        return internalToExternal.get(cacheKey(systemType, locationCode));
    }

    // ==================== CRUD ====================

    public List<LocationCodeMappingEntity> listAll() {
        LambdaQueryWrapper<LocationCodeMappingEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.orderByAsc(LocationCodeMappingEntity::getSystemType,
                LocationCodeMappingEntity::getExternalCode,
                LocationCodeMappingEntity::getId);
        return mapper.selectList(wrapper);
    }

    public Map<String, Object> save(String systemType, String externalCode, String locationCode,
                                    Boolean enabled, String remark) {
        String system = requireSystem(systemType);
        String external = requireText(externalCode, "外部编码");
        String internal = requireText(locationCode, "内部库位编码");

        LambdaQueryWrapper<LocationCodeMappingEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(LocationCodeMappingEntity::getSystemType, system)
                .eq(LocationCodeMappingEntity::getExternalCode, external);
        LocationCodeMappingEntity entity = mapper.selectOne(wrapper);
        boolean update = entity != null;
        if (!update) {
            entity = new LocationCodeMappingEntity();
            entity.setSystemType(system);
            entity.setExternalCode(external);
        }
        entity.setLocationCode(internal);
        entity.setEnabled(!Boolean.FALSE.equals(enabled));
        entity.setRemark(remark == null || remark.trim().isEmpty() ? null : remark.trim());

        if (update) {
            mapper.updateById(entity);
        } else {
            mapper.insert(entity);
        }
        reloadCache();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", update ? "映射已更新" : "映射已新增");
        result.put("id", entity.getId());
        return result;
    }

    public boolean delete(Long id) {
        if (id == null) {
            return false;
        }
        int rows = mapper.deleteById(id);
        if (rows > 0) {
            reloadCache();
        }
        return rows > 0;
    }

    /**
     * CSV 批量导入。表头：系统类型,外部编码,内部库位编码,是否启用,备注
     * 首行含「系统类型」时自动跳过；UTF-8 BOM 自动剥离。
     */
    public Map<String, Object> importCsv(String csv) {
        if (csv == null || csv.trim().isEmpty()) {
            throw new IllegalArgumentException("CSV 内容为空");
        }
        String text = csv.startsWith("\uFEFF") ? csv.substring(1) : csv;
        String[] lines = text.split("\\r?\\n");

        int success = 0;
        int skip = 0;
        int fail = 0;
        List<String> errors = new ArrayList<>();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            if (i == 0 && (line.contains("系统类型") || line.toLowerCase(Locale.ROOT).startsWith("system"))) {
                skip++;
                continue;
            }
            String[] parts = line.split(",", -1);
            if (parts.length < 3) {
                fail++;
                errors.add("第 " + (i + 1) + " 行：列数不足，至少需要 3 列");
                continue;
            }
            try {
                String system = requireSystem(parts[0]);
                String external = requireText(parts[1], "外部编码");
                String internal = requireText(parts[2], "内部库位编码");
                Boolean enabled = parts.length >= 4 ? parseBool(parts[3]) : Boolean.TRUE;
                String remark = parts.length >= 5 ? parts[4].trim() : null;
                saveWithoutReload(system, external, internal, enabled, remark);
                success++;
            } catch (Exception e) {
                fail++;
                errors.add("第 " + (i + 1) + " 行：" + e.getMessage());
            }
        }
        reloadCache();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("successCount", success);
        result.put("skipCount", skip);
        result.put("errorCount", fail);
        result.put("errors", errors);
        result.put("message", "导入完成：成功 " + success + " 条，跳过 " + skip + " 条，失败 " + fail + " 条");
        return result;
    }

    /** 从数据库全量重建缓存 */
    public void reloadCache() {
        List<LocationCodeMappingEntity> entities = mapper.selectList(null);
        externalToInternal.clear();
        internalToExternal.clear();
        if (entities != null) {
            for (LocationCodeMappingEntity entity : entities) {
                if (!Boolean.FALSE.equals(entity.getEnabled())) {
                    externalToInternal.put(cacheKey(entity.getSystemType(), entity.getExternalCode()),
                            entity.getLocationCode());
                    // 一个内部库位可能对应多个外部码，保留 id 最小（表按 id 升序返回）的记录
                    internalToExternal.putIfAbsent(
                            cacheKey(entity.getSystemType(), entity.getLocationCode()),
                            entity.getExternalCode());
                }
            }
        }
        log.info("库位编码映射缓存已刷新，外部码→内部码 {} 条，内部码→外部码 {} 条",
                externalToInternal.size(), internalToExternal.size());
    }

    // ==================== 工具方法 ====================

    private void saveWithoutReload(String system, String external, String internal,
                                   Boolean enabled, String remark) {
        LambdaQueryWrapper<LocationCodeMappingEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(LocationCodeMappingEntity::getSystemType, system)
                .eq(LocationCodeMappingEntity::getExternalCode, external);
        LocationCodeMappingEntity entity = mapper.selectOne(wrapper);
        boolean update = entity != null;
        if (!update) {
            entity = new LocationCodeMappingEntity();
            entity.setSystemType(system);
            entity.setExternalCode(external);
        }
        entity.setLocationCode(internal);
        entity.setEnabled(!Boolean.FALSE.equals(enabled));
        entity.setRemark(remark == null || remark.trim().isEmpty() ? null : remark.trim());
        if (update) {
            mapper.updateById(entity);
        } else {
            mapper.insert(entity);
        }
    }

    private static String cacheKey(String systemType, String code) {
        return systemType.trim().toUpperCase(Locale.ROOT) + "|" + code;
    }

    private static String requireSystem(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("系统类型不能为空（WMS / RCS）");
        }
        String system = raw.trim().toUpperCase(Locale.ROOT);
        if (!SYSTEM_PATTERN.matcher(system).matches()) {
            throw new IllegalArgumentException("系统类型须为 2~16 位字母/数字/下划线且以字母开头：" + raw);
        }
        return system;
    }

    private static String requireText(String raw, String label) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException(label + "不能为空");
        }
        return raw.trim();
    }

    private static Boolean parseBool(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return Boolean.TRUE;
        }
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if ("0".equals(s) || "false".equals(s) || "否".equals(s) || "停用".equals(s) || "禁用".equals(s)) {
            return Boolean.FALSE;
        }
        return Boolean.TRUE;
    }
}
