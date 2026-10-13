package com.warehouse.wcs.service.config;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.AisleDockConfigEntity;
import com.warehouse.wcs.mapper.AisleDockConfigMapper;
import com.warehouse.wcs.model.AisleDockConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import com.warehouse.wcs.service.config.spi.AisleDockProvider;

import jakarta.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 巷道指定接驳位配置服务
 *
 * 职责：
 *   1. 从数据库加载所有巷道接驳位配置到内存缓存
 *   2. 提供按巷道查询（O(1)）
 *   3. 提供 CRUD 操作，写操作同步刷新缓存
 *
 * 缓存结构：ConcurrentHashMap<aisleCode, AisleDockConfig>
 */
@Service
public class AisleDockConfigService implements AisleDockProvider {

    private static final Logger log = LoggerFactory.getLogger(AisleDockConfigService.class);

    private final AisleDockConfigMapper mapper;

    /** 内存缓存：巷道编码 → 配置 */
    private final ConcurrentHashMap<String, AisleDockConfig> cache = new ConcurrentHashMap<>();

    public AisleDockConfigService(AisleDockConfigMapper mapper) {
        this.mapper = mapper;
    }

    @PostConstruct
    public void init() {
        reloadCache();
    }

    // ==================== 查询 ====================

    /**
     * 获取指定巷道的接驳位配置，若无配置则返回空配置（非 null）
     */
    public AisleDockConfig getByAisle(String aisleCode) {
        AisleDockConfig config = cache.get(aisleCode);
        return config != null ? config : AisleDockConfig.empty(aisleCode);
    }

    /**
     * 获取所有配置列表
     */
    public List<AisleDockConfig> listAll() {
        return new ArrayList<>(cache.values());
    }

    /**
     * 获取所有已配置的巷道编码
     */
    public Set<String> getConfiguredAisles() {
        return new HashSet<>(cache.keySet());
    }

    // ==================== 增删改 ====================

    /**
     * 保存或更新配置（按 aisleCode 唯一键 upsert）
     */
    public AisleDockConfig save(AisleDockConfig config) {
        // 先查询是否已存在
        LambdaQueryWrapper<AisleDockConfigEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(AisleDockConfigEntity::getAisleCode, config.getAisleCode());
        AisleDockConfigEntity existing = mapper.selectOne(wrapper);

        AisleDockConfigEntity entity;
        if (existing != null) {
            entity = existing;
        } else {
            entity = new AisleDockConfigEntity();
            entity.setAisleCode(config.getAisleCode());
        }

        entity.setInboundEnabled(config.isInboundEnabled());
        entity.setInboundDockCodes(setToCsv(config.getInboundDockCodes()));
        entity.setOutboundEnabled(config.isOutboundEnabled());
        entity.setOutboundDockCodes(setToCsv(config.getOutboundDockCodes()));
        entity.setInboundDockCodesByRow(serializeRowConfig(config.getInboundDockCodesByRow()));
        entity.setOutboundDockCodesByRow(serializeRowConfig(config.getOutboundDockCodesByRow()));

        if (existing != null) {
            mapper.update(entity, wrapper);
        } else {
            mapper.insert(entity);
        }

        // 刷新缓存
        AisleDockConfig model = toModel(entity);
        cache.put(model.getAisleCode(), model);
        log.info("巷道接驳位配置已保存: aisle={}, inboundEnabled={}, outboundEnabled={}",
                config.getAisleCode(), config.isInboundEnabled(), config.isOutboundEnabled());
        return model;
    }

    /**
     * 删除指定巷道的配置
     */
    public boolean delete(String aisleCode) {
        LambdaQueryWrapper<AisleDockConfigEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(AisleDockConfigEntity::getAisleCode, aisleCode);
        int rows = mapper.delete(wrapper);
        if (rows > 0) {
            cache.remove(aisleCode);
            log.info("巷道接驳位配置已删除: aisle={}", aisleCode);
            return true;
        }
        return false;
    }

    /**
     * 批量保存配置
     */
    public void saveAll(List<AisleDockConfig> configs) {
        for (AisleDockConfig config : configs) {
            save(config);
        }
    }

    // ==================== 缓存管理 ====================

    /**
     * 从数据库重新加载所有配置到缓存
     */
    public void reloadCache() {
        List<AisleDockConfigEntity> entities = mapper.selectList(null);
        cache.clear();
        if (entities != null) {
            for (AisleDockConfigEntity entity : entities) {
                AisleDockConfig config = toModel(entity);
                cache.put(config.getAisleCode(), config);
            }
        }
        log.info("巷道接驳位配置缓存已刷新，共 {} 条", cache.size());
    }

    // ==================== 工具方法 ====================

    private AisleDockConfig toModel(AisleDockConfigEntity entity) {
        return AisleDockConfig.builder()
                .aisleCode(entity.getAisleCode())
                .inboundEnabled(Boolean.TRUE.equals(entity.getInboundEnabled()))
                .inboundDockCodes(csvToSet(entity.getInboundDockCodes()))
                .outboundEnabled(Boolean.TRUE.equals(entity.getOutboundEnabled()))
                .outboundDockCodes(csvToSet(entity.getOutboundDockCodes()))
                .inboundDockCodesByRow(deserializeRowConfig(entity.getInboundDockCodesByRow()))
                .outboundDockCodesByRow(deserializeRowConfig(entity.getOutboundDockCodesByRow()))
                .build();
    }

    /**
     * 逗号分隔字符串 → Set（去空白）
     */
    private Set<String> csvToSet(String csv) {
        if (csv == null || csv.trim().isEmpty()) {
            return Collections.emptySet();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * Set → 逗号分隔字符串
     */
    private String setToCsv(Set<String> set) {
        if (set == null || set.isEmpty()) {
            return "";
        }
        return String.join(",", set);
    }

    // ==================== 排级 JSON 序列化 ====================

    /**
     * Map(Integer→Set(String)) → JSON 字符串
     */
    private String serializeRowConfig(Map<Integer, Set<String>> map) {
        if (map == null || map.isEmpty()) {
            return null;
        }
        try {
            JSONObject json = new JSONObject();
            for (Map.Entry<Integer, Set<String>> entry : map.entrySet()) {
                JSONArray arr = new JSONArray();
                arr.addAll(entry.getValue());
                json.set(entry.getKey().toString(), arr);
            }
            return json.toString();
        } catch (Exception e) {
            log.error("排级接驳位配置序列化失败", e);
            return null;
        }
    }

    /**
     * JSON 字符串 → Map(Integer→Set(String))
     */
    private Map<Integer, Set<String>> deserializeRowConfig(String jsonStr) {
        if (jsonStr == null || jsonStr.trim().isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            JSONObject json = JSONUtil.parseObj(jsonStr);
            Map<Integer, Set<String>> result = new LinkedHashMap<>();
            for (String key : json.keySet()) {
                JSONArray arr = json.getJSONArray(key);
                Set<String> set = new LinkedHashSet<>();
                for (int i = 0; i < arr.size(); i++) {
                    set.add(arr.getStr(i));
                }
                result.put(Integer.parseInt(key), set);
            }
            return result;
        } catch (Exception e) {
            log.error("排级接驳位配置反序列化失败: {}", jsonStr, e);
            return Collections.emptyMap();
        }
    }
}
