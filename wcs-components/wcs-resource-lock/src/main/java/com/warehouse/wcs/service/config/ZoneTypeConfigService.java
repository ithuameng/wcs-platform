package com.warehouse.wcs.service.config;

import com.warehouse.wcs.entity.ZoneTypeEntity;
import com.warehouse.wcs.event.ZoneTypeConfigReloadedEvent;
import com.warehouse.wcs.mapper.ZoneTypeMapper;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneTypeConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 库位区域类型配置服务
 *
 * 替代硬编码的 ZoneType 枚举，运行时从 t_zone_type 表加载。
 * 新增区域只需 INSERT 一行，无需改代码。
 */
@Service
public class ZoneTypeConfigService {

    private static final Logger log = LoggerFactory.getLogger(ZoneTypeConfigService.class);

    private final ZoneTypeMapper zoneTypeMapper;

    /** 配置变更事件发布：通知库位服务刷新 Position 的配置快照（使页面改动即时生效） */
    private final ApplicationEventPublisher eventPublisher;

    /** 区域编码 → 配置快照（线程安全） */
    private volatile Map<String, ZoneTypeConfig> configMap = Collections.emptyMap();

    public ZoneTypeConfigService(ZoneTypeMapper zoneTypeMapper,
                                 ApplicationEventPublisher eventPublisher) {
        this.zoneTypeMapper = zoneTypeMapper;
        this.eventPublisher = eventPublisher;
    }

    @PostConstruct
    public void init() {
        reload();
    }

    /**
     * 重新从数据库加载所有区域配置
     */
    public synchronized void reload() {
        List<ZoneTypeEntity> entities = zoneTypeMapper.selectList(null);
        if (entities == null || entities.isEmpty()) {
            log.error("t_zone_type 表为空，无法加载区域类型配置！");
            return;
        }
        Map<String, ZoneTypeConfig> map = new LinkedHashMap<>();
        for (ZoneTypeEntity e : entities) {
            if (!Boolean.TRUE.equals(e.getEnabled())) continue;

            Set<PositionState> states = parseStates(e.getAllowedStates());
            ZoneTypeConfig config = ZoneTypeConfig.builder()
                    .zoneCode(e.getZoneCode())
                    .zoneName(e.getZoneName())
                    .zoneCategory(e.getZoneCategory())
                    .allowedStates(states)
                    .sortOrder(e.getSortOrder() != null ? e.getSortOrder() : 0)
                    .enabled(true)
                    .build();
            map.put(e.getZoneCode(), config);
        }
        this.configMap = Collections.unmodifiableMap(map);
        log.info("ZoneTypeConfigService 加载完成，共 {} 个区域类型: {}", map.size(), map.keySet());
        // 通知库位服务逐个刷新 Position 的区域配置快照，使 allowedStates 改动即时生效
        eventPublisher.publishEvent(new ZoneTypeConfigReloadedEvent(map.size()));
    }

    /**
     * 获取所有启用的区域配置（按 sortOrder 排序）
     */
    public List<ZoneTypeConfig> getAll() {
        return configMap.values().stream()
                .sorted(Comparator.comparingInt(ZoneTypeConfig::getSortOrder))
                .collect(Collectors.toList());
    }

    /**
     * 根据编码获取区域配置
     */
    public ZoneTypeConfig getByCode(String zoneCode) {
        return configMap.get(zoneCode);
    }

    /**
     * 获取所有区域编码
     */
    public Set<String> getAllZoneCodes() {
        return configMap.keySet();
    }

    /**
     * 判断区域编码是否有效
     */
    public boolean isValidZone(String zoneCode) {
        return configMap.containsKey(zoneCode);
    }

    /**
     * 获取所有缓冲区类型的区域编码
     */
    public Set<String> getBufferZoneCodes() {
        return configMap.values().stream()
                .filter(ZoneTypeConfig::isBuffer)
                .map(ZoneTypeConfig::getZoneCode)
                .collect(Collectors.toSet());
    }

    /**
     * 获取所有接驳位类型的区域编码
     */
    public Set<String> getDockZoneCodes() {
        return configMap.values().stream()
                .filter(ZoneTypeConfig::isDock)
                .map(ZoneTypeConfig::getZoneCode)
                .collect(Collectors.toSet());
    }

    /**
     * 判断区域编码是否为指定大类
     */
    public boolean isCategory(String zoneCode, String category) {
        ZoneTypeConfig config = configMap.get(zoneCode);
        return config != null && category.equals(config.getZoneCategory());
    }

    /**
     * 判断状态在指定区域是否合法
     */
    public boolean isValidState(String zoneCode, PositionState state) {
        ZoneTypeConfig config = configMap.get(zoneCode);
        return config != null && config.isValidState(state);
    }

    private Set<PositionState> parseStates(String statesStr) {
        if (statesStr == null || statesStr.isEmpty()) return EnumSet.allOf(PositionState.class);
        return Arrays.stream(statesStr.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(PositionState::valueOf)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(PositionState.class)));
    }
}
