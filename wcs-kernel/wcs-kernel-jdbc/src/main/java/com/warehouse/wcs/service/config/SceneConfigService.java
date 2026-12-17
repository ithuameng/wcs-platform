package com.warehouse.wcs.service.config;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.entity.SceneConfigEntity;
import com.warehouse.wcs.mapper.SceneConfigMapper;
import com.warehouse.wcs.model.CompensationMode;
import com.warehouse.wcs.model.CompensationTarget;
import com.warehouse.wcs.model.DockStrategy;
import com.warehouse.wcs.model.SceneConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import com.warehouse.wcs.service.config.spi.SceneConfigProvider;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

/**
 * 场景配置管理服务（单场景模式）
 *
 * 职责：
 *   1. 管理唯一场景配置的读取与保存
 *   2. 维护当前场景的内存缓存（通过 AtomicReference，线程安全）
 *   3. 保存后发布 SceneConfigChangedEvent，由运行时同步器下发配置
 *
 * 数据库是权威数据源，内存缓存仅作为性能优化。
 */
@Service
public class SceneConfigService implements SceneConfigProvider {

    private static final Logger log = LoggerFactory.getLogger(SceneConfigService.class);

    private final SceneConfigMapper sceneConfigMapper;
    private final ApplicationEventPublisher eventPublisher;

    /** 当前场景的缓存（线程安全） */
    private final AtomicReference<SceneConfig> activeSceneRef = new AtomicReference<>();

    public SceneConfigService(SceneConfigMapper sceneConfigMapper,
                              ApplicationEventPublisher eventPublisher) {
        this.sceneConfigMapper = sceneConfigMapper;
        this.eventPublisher = eventPublisher;
    }

    @PostConstruct
    public void init() {
        // 数据库是权威数据源，系统只维护唯一场景；没有场景时等待首次创建
        List<SceneConfigEntity> existing = sceneConfigMapper.selectList(null);
        log.info("数据库已有 {} 个场景配置", existing == null ? 0 : existing.size());

        SceneConfigEntity current = sceneConfigMapper.selectFirst();
        if (current != null) {
            activeSceneRef.set(toModel(current));
            log.info("当前场景: {} ({})", current.getSceneCode(), current.getSceneName());
        } else {
            log.info("暂无场景配置，等待创建第一个场景");
            activeSceneRef.set(SceneConfig.empty());
        }
    }

    // ==================== 查询 ====================

    /**
     * 获取当前激活的场景配置（从缓存获取，缓存为空时从数据库加载）
     */
    public SceneConfig getActiveScene() {
        SceneConfig scene = activeSceneRef.get();
        if (scene == null) {
            SceneConfigEntity entity = sceneConfigMapper.selectFirst();
            if (entity != null) {
                scene = toModel(entity);
                activeSceneRef.set(scene);
            } else {
                log.warn("无激活场景，使用空白场景降级");
                scene = SceneConfig.empty();
                activeSceneRef.set(scene);
            }
        }
        return scene;
    }

    /**
     * 获取所有场景列表
     */
    public List<SceneConfig> listAll() {
        List<SceneConfigEntity> entities = sceneConfigMapper.selectList(null);
        if (entities == null) return Collections.emptyList();
        return entities.stream().map(this::toModel).collect(Collectors.toList());
    }

    /**
     * 获取所有场景实体列表（含数据库ID，供 Controller 返回给前端）
     */
    public List<SceneConfigEntity> listAllEntities() {
        List<SceneConfigEntity> entities = sceneConfigMapper.selectList(null);
        return entities != null ? entities : Collections.emptyList();
    }

    /**
     * 按ID查询场景
     */
    public SceneConfig getById(Long id) {
        SceneConfigEntity entity = sceneConfigMapper.selectById(id);
        return entity != null ? toModel(entity) : null;
    }

    /**
     * 按编码查询场景
     */
    public SceneConfig getByCode(String sceneCode) {
        SceneConfigEntity entity = sceneConfigMapper.selectByCode(sceneCode);
        return entity != null ? toModel(entity) : null;
    }

    /**
     * 按编码查询实体（用于需要ID的场景，如删除）
     */
    public SceneConfigEntity findEntityByCode(String sceneCode) {
        return sceneConfigMapper.selectByCode(sceneCode);
    }

    // ==================== 保存/更新 ====================

    /**
     * 保存或更新唯一场景配置
     */
    public SceneConfig saveOrUpdate(SceneConfig scene) {
        SceneConfigEntity existing = sceneConfigMapper.selectFirst();
        SceneConfigEntity entity = toEntity(scene);

        if (existing != null) {
            entity.setId(existing.getId());
            sceneConfigMapper.updateById(entity);
            log.info("更新场景配置: {}", scene.getSceneCode());
        } else {
            sceneConfigMapper.insert(entity);
            log.info("新增场景配置: {}", scene.getSceneCode());
        }

        // 单场景：保存后刷新缓存并发布事件，由 SceneRuntimeSynchronizer 同步到运行时组件
        SceneConfig old = activeSceneRef.get();
        activeSceneRef.set(scene);
        eventPublisher.publishEvent(new SceneConfigChangedEvent(this, old, scene, "SAVE"));
        return scene;
    }

    // ==================== 模型转换 ====================

    private SceneConfig toModel(SceneConfigEntity entity) {
        List<String> enabledDirections = parseJsonList(entity.getEnabledDirections());
        enabledDirections.removeIf(s -> s == null || s.trim().isEmpty());
        Map<String, List<String>> strategyChains = parseJsonMap(entity.getStrategyChains());
        if (enabledDirections.isEmpty()) {
            if (Boolean.TRUE.equals(entity.getInboundEnabled())) enabledDirections.add("INBOUND");
            if (Boolean.TRUE.equals(entity.getOutboundEnabled())) enabledDirections.add("OUTBOUND");
            if (Boolean.TRUE.equals(entity.getMoveEnabled())) enabledDirections.add("MOVE");
        }
        if (strategyChains.isEmpty()) {
            putIfNotEmpty(strategyChains, "INBOUND", parseJsonList(entity.getInboundStrategyChain()));
            putIfNotEmpty(strategyChains, "OUTBOUND", parseJsonList(entity.getOutboundStrategyChain()));
            putIfNotEmpty(strategyChains, "MOVE", parseJsonList(entity.getMoveStrategyChain()));
        }
        return SceneConfig.builder()
                .sceneCode(entity.getSceneCode())
                .sceneName(entity.getSceneName())
                .description(entity.getDescription())
                .latentEnabled(Boolean.TRUE.equals(entity.getLatentEnabled()))
                .carryEnabled(Boolean.TRUE.equals(entity.getCarryEnabled()))
                .inboundEnabled(Boolean.TRUE.equals(entity.getInboundEnabled()))
                .outboundEnabled(Boolean.TRUE.equals(entity.getOutboundEnabled()))
                .moveEnabled(Boolean.TRUE.equals(entity.getMoveEnabled()))
                .inboundStrategyChain(parseJsonList(entity.getInboundStrategyChain()))
                .outboundStrategyChain(parseJsonList(entity.getOutboundStrategyChain()))
                .moveStrategyChain(parseJsonList(entity.getMoveStrategyChain()))
                .enabledDirections(enabledDirections)
                .strategyChains(strategyChains)
                .dockStrategy(DockStrategy.fromOrDefault(entity.getDockStrategy()))
                .noRackMode(Boolean.TRUE.equals(entity.getNoRackMode()))
                .compensationMode(CompensationMode.fromOrDefault(entity.getCompensationMode()))
                .compensationTarget(CompensationTarget.fromOrDefault(entity.getCompensationTarget()))
                .orderPoolEnabled(Boolean.TRUE.equals(entity.getOrderPoolEnabled()))
                .accumulationSeconds(entity.getAccumulationSeconds() != null ? entity.getAccumulationSeconds() : 300)
                .maxActiveChannels(entity.getMaxActiveChannels() != null ? entity.getMaxActiveChannels() : 1)
                .maxWaitMinutes(entity.getMaxWaitMinutes() != null ? entity.getMaxWaitMinutes() : 30)
                .retryIntervalMs(entity.getRetryIntervalMs() != null ? entity.getRetryIntervalMs() : 3000L)
                .timeoutCheckIntervalMs(entity.getTimeoutCheckIntervalMs() != null ? entity.getTimeoutCheckIntervalMs() : 30000L)
                .aislePriorityEnabled(Boolean.TRUE.equals(entity.getAislePriorityEnabled()))
                .aislePriorityMaxWaitMs(entity.getAislePriorityMaxWaitMs() != null ? entity.getAislePriorityMaxWaitMs() : 600000L)
                .hotAisleEnabled(Boolean.TRUE.equals(entity.getHotAisleEnabled()))
                .highPriorityAisles(entity.getHighPriorityAisles() != null ? entity.getHighPriorityAisles() : "")
                .hotAisleBoostFactor(entity.getHotAisleBoostFactor() != null ? entity.getHotAisleBoostFactor() : 2)
                .taskFlowRules(entity.getTaskFlowRules() != null ? entity.getTaskFlowRules() : "{}")
                .inboundTaskLabels(entity.getInboundTaskLabels() != null ? entity.getInboundTaskLabels() : "{}")
                .build();
    }

    private SceneConfigEntity toEntity(SceneConfig scene) {
        SceneConfigEntity entity = new SceneConfigEntity();
        entity.setSceneCode(scene.getSceneCode());
        entity.setSceneName(scene.getSceneName());
        entity.setDescription(scene.getDescription());
        entity.setLatentEnabled(scene.isLatentEnabled());
        entity.setCarryEnabled(scene.isCarryEnabled());
        entity.setInboundEnabled(scene.isInboundEnabled());
        entity.setOutboundEnabled(scene.isOutboundEnabled());
        entity.setMoveEnabled(scene.isMoveEnabled());
        entity.setInboundStrategyChain(toJsonList(scene.getInboundStrategyChain()));
        entity.setOutboundStrategyChain(toJsonList(scene.getOutboundStrategyChain()));
        entity.setMoveStrategyChain(toJsonList(scene.getMoveStrategyChain()));
        entity.setEnabledDirections(toJsonList(scene.getEnabledDirections()));
        entity.setStrategyChains(toJsonMap(scene.getStrategyChains()));
        // 旧四列同步为新 Map 的投影，保证老版本/外部脚本读取一致
        entity.setInboundEnabled(scene.isDirectionEnabled("INBOUND"));
        entity.setOutboundEnabled(scene.isDirectionEnabled("OUTBOUND"));
        entity.setMoveEnabled(scene.isDirectionEnabled("MOVE"));
        entity.setInboundStrategyChain(toJsonList(scene.getStrategyChainFor("INBOUND")));
        entity.setOutboundStrategyChain(toJsonList(scene.getStrategyChainFor("OUTBOUND")));
        entity.setMoveStrategyChain(toJsonList(scene.getStrategyChainFor("MOVE")));
        entity.setDockStrategy(scene.getDockStrategy().name());
        entity.setNoRackMode(scene.isNoRackMode());
        entity.setCompensationMode(scene.getCompensationMode() != null
                ? scene.getCompensationMode().name() : CompensationMode.NONE.name());
        entity.setCompensationTarget(scene.getCompensationTarget() != null
                ? scene.getCompensationTarget().name() : CompensationTarget.ORIGIN.name());
        entity.setOrderPoolEnabled(scene.isOrderPoolEnabled());
        entity.setAccumulationSeconds(scene.getAccumulationSeconds());
        entity.setMaxActiveChannels(scene.getMaxActiveChannels());
        entity.setMaxWaitMinutes(scene.getMaxWaitMinutes());
        entity.setRetryIntervalMs(scene.getRetryIntervalMs());
        entity.setTimeoutCheckIntervalMs(scene.getTimeoutCheckIntervalMs());
        entity.setAislePriorityEnabled(scene.isAislePriorityEnabled());
        entity.setAislePriorityMaxWaitMs(scene.getAislePriorityMaxWaitMs());
        entity.setHotAisleEnabled(scene.isHotAisleEnabled());
        entity.setHighPriorityAisles(scene.getHighPriorityAisles());
        entity.setHotAisleBoostFactor(scene.getHotAisleBoostFactor());
        entity.setTaskFlowRules(scene.getTaskFlowRules());
        entity.setInboundTaskLabels(scene.getInboundTaskLabels());
        return entity;
    }

    @SuppressWarnings("unchecked")
    private List<String> parseJsonList(String json) {
        if (json == null || json.isEmpty() || "[]".equals(json)) {
            return new ArrayList<>();
        }
        try {
            return JSONUtil.toList(json, String.class);
        } catch (Exception e) {
            log.warn("解析策略链JSON失败: {}", json, e);
            return new ArrayList<>();
        }
    }

    private String toJsonList(List<String> list) {
        if (list == null || list.isEmpty()) return "[]";
        return JSONUtil.toJsonStr(list);
    }

    @SuppressWarnings("unchecked")
    private Map<String, List<String>> parseJsonMap(String json) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        if (json == null || json.trim().isEmpty() || "{}".equals(json.trim())) {
            return result;
        }
        try {
            JSONObject obj = JSONUtil.parseObj(json);
            for (Map.Entry<String, Object> entry : obj.entrySet()) {
                Object value = entry.getValue();
                if (value == null) continue;
                List<String> list;
                if (value instanceof java.util.Collection) {
                    list = new ArrayList<>();
                    for (Object item : (java.util.Collection<Object>) value) {
                        if (item != null) list.add(String.valueOf(item));
                    }
                } else {
                    list = parseJsonList(String.valueOf(value));
                }
                result.put(entry.getKey(), list);
            }
        } catch (Exception e) {
            log.warn("解析方向策略链JSON失败: {}", json, e);
        }
        return result;
    }

    private String toJsonMap(Map<String, List<String>> map) {
        JSONObject obj = JSONUtil.createObj();
        if (map != null) {
            for (Map.Entry<String, List<String>> entry : map.entrySet()) {
                obj.set(entry.getKey(), entry.getValue() == null ? Collections.emptyList() : entry.getValue());
            }
        }
        return obj.toString();
    }

    private void putIfNotEmpty(Map<String, List<String>> map, String key, List<String> list) {
        if (list != null && !list.isEmpty()) {
            map.put(key, list);
        }
    }
}
