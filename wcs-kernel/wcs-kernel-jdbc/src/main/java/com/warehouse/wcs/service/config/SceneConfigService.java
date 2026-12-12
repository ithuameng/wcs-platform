package com.warehouse.wcs.service.config;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.SceneConfigEntity;
import com.warehouse.wcs.entity.TaskPlanEntity;
import com.warehouse.wcs.mapper.SceneConfigMapper;
import com.warehouse.wcs.mapper.TaskPlanMapper;
import com.warehouse.wcs.model.CompensationMode;
import com.warehouse.wcs.model.CompensationTarget;
import com.warehouse.wcs.model.DockStrategy;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.spi.PoolStateProvider;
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
 * 场景配置管理服务
 *
 * 职责：
 *   1. 管理场景配置的增删改查
 *   2. 维护当前激活场景的内存缓存（通过 AtomicReference，线程安全）
 *   3. 提供场景切换能力（切换后刷新缓存）
 *   4. 首次启动时自动初始化内置场景到数据库
 *
 * 数据库是权威数据源，内存缓存仅作为性能优化。
 *
 * 运行时同步已拆分到 wcs-accumulation-pool 的 SceneRuntimeSynchronizer，
 * 通过 SceneConfigChangedEvent 事件解耦。
 */
@Service
public class SceneConfigService implements SceneConfigProvider {

    private static final Logger log = LoggerFactory.getLogger(SceneConfigService.class);

    /**
     * 内置场景列表 — 数据源已从 Java 常量改为 classpath 下的 scene-config-seed.json。
     * 启动时从 seed 加载；若 seed 加载失败则降级为空列表（全新库不会预置场景，
     * 但已有库不受影响，因为数据库是权威数据源）。
     */
    private volatile List<SceneConfig> builtinScenes = Collections.emptyList();

    private final SceneConfigMapper sceneConfigMapper;
    private final TaskPlanMapper taskPlanMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final PoolStateProvider poolStateProvider; // 可选注入，core SPI

    /** 当前激活场景的缓存（线程安全） */
    private final AtomicReference<SceneConfig> activeSceneRef = new AtomicReference<>();

    public SceneConfigService(SceneConfigMapper sceneConfigMapper,
                              TaskPlanMapper taskPlanMapper,
                              ApplicationEventPublisher eventPublisher,
                              @org.springframework.beans.factory.annotation.Autowired(required = false) PoolStateProvider poolStateProvider) {
        this.sceneConfigMapper = sceneConfigMapper;
        this.taskPlanMapper = taskPlanMapper;
        this.eventPublisher = eventPublisher;
        this.poolStateProvider = poolStateProvider;
    }

    @PostConstruct
    public void init() {
        // 从 seed 资源加载内置场景模板（产品框架化：seed 已清空，场景由用户在初始化向导中创建）
        this.builtinScenes = loadBuiltinScenes();
        if (!builtinScenes.isEmpty()) {
            log.info("加载 {} 个内置场景模板（seed）", builtinScenes.size());
        }

        // 全新库不再预置内置场景（数据库是权威数据源，场景由初始化向导创建）
        List<SceneConfigEntity> existing = sceneConfigMapper.selectList(null);
        log.info("数据库已有 {} 个场景配置", existing == null ? 0 : existing.size());

        // 加载激活场景到缓存
        SceneConfigEntity activeEntity = sceneConfigMapper.selectActive();
        if (activeEntity != null) {
            activeSceneRef.set(toModel(activeEntity));
            log.info("当前激活场景: {} ({})", activeEntity.getSceneCode(), activeEntity.getSceneName());
        } else {
            // 无激活场景：使用空白场景降级（所有任务类型关闭，等待初始化向导完成首次配置）
            log.info("暂无激活场景，等待初始化向导完成首次激活");
            activeSceneRef.set(SceneConfig.empty());
        }

        // 运行时同步已迁移到 SceneRuntimeSynchronizer，通过 ApplicationReadyEvent 触发
    }

    /**
     * 从 classpath 的 scene-config-seed.json 加载内置场景模板定义。
     * <p>产品框架化后 seed 为空，此处返回空列表（场景由用户在初始化向导中创建）。
     */
    private List<SceneConfig> loadBuiltinScenes() {
        try {
            return SceneSeedLoader.load();
        } catch (Exception e) {
            log.error("加载场景 seed 失败: {}", e.getMessage(), e);
            return Collections.emptyList();
        }
    }

    // ==================== 查询 ====================

    /**
     * 获取当前激活的场景配置（从缓存获取，缓存为空时从数据库加载）
     */
    public SceneConfig getActiveScene() {
        SceneConfig scene = activeSceneRef.get();
        if (scene == null) {
            SceneConfigEntity entity = sceneConfigMapper.selectActive();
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
     * 获取内置场景模板列表（供前端新建场景向导）。
     */
    public List<SceneConfig> listBuiltinTemplates() {
        return builtinScenes;
    }

    /**
     * 按编码查询实体（用于需要ID的场景，如删除）
     */
    public SceneConfigEntity findEntityByCode(String sceneCode) {
        return sceneConfigMapper.selectByCode(sceneCode);
    }

    // ==================== 切换场景 ====================

    /**
     * 切换到指定场景（按ID）
     *
     * 切换前会检查蓄单池状态，如果新场景禁用了某些任务类型，
     * 会 warn 日志提示蓄单池中可能受影响的订单数。
     *
     * @return 切换后的场景配置，null=切换失败
     */
    public SceneConfig activateScene(Long id) {
        SceneConfigEntity entity = sceneConfigMapper.selectById(id);
        if (entity == null) {
            log.error("切换场景失败: 场景ID {} 不存在", id);
            return null;
        }

        // ===== 前置检查：是否有未完成的任务（CREATED/EXECUTING/FAILED） =====
        Long activeCount = taskPlanMapper.selectCount(
                new LambdaQueryWrapper<TaskPlanEntity>()
                        .in(TaskPlanEntity::getStatus, "CREATED", "EXECUTING", "FAILED"));
        if (activeCount != null && activeCount > 0) {
            log.warn("切换场景被阻止: 存在 {} 个未完成的任务（CREATED/EXECUTING/FAILED）", activeCount);
            throw new IllegalStateException("存在 " + activeCount + " 个未完成的任务（创建中/执行中/失败），无法切换场景。请等待所有任务完成后再切换。");
        }

        // ===== 前置检查：蓄单池中是否有未处理的订单 =====
        if (poolStateProvider != null && poolStateProvider.hasOrders()) {
            log.warn("切换场景被阻止: 蓄单池中还有 {} 个订单", poolStateProvider.getCurrentSize());
            throw new IllegalStateException("蓄单池中还有 " + poolStateProvider.getCurrentSize() + " 个订单未处理，无法切换场景。请清空蓄单池后再切换。");
        }

        SceneConfig oldScene = activeSceneRef.get();
        SceneConfig newScene = toModel(entity);

        sceneConfigMapper.deactivateAll();
        sceneConfigMapper.activateById(id);

        // 刷新缓存
        activeSceneRef.set(newScene);

        // 发布事件，由 SceneRuntimeSynchronizer 监听并同步到运行时组件
        eventPublisher.publishEvent(new SceneConfigChangedEvent(this, oldScene, newScene, "ACTIVATE"));

        log.info("场景已切换: {} -> {} ({})", newScene.getSceneCode(), newScene.getSceneName(), newScene.getDescription());
        return newScene;
    }

    /**
     * 切换到指定场景（按编码）
     */
    public SceneConfig activateSceneByCode(String sceneCode) {
        SceneConfigEntity entity = sceneConfigMapper.selectByCode(sceneCode);
        if (entity == null) {
            log.error("切换场景失败: 场景编码 {} 不存在", sceneCode);
            return null;
        }
        return activateScene(entity.getId());
    }

    // ==================== 保存/更新 ====================

    /**
     * 保存或更新场景配置
     */
    public SceneConfig saveOrUpdate(SceneConfig scene) {
        SceneConfigEntity existing = sceneConfigMapper.selectByCode(scene.getSceneCode());
        SceneConfigEntity entity = toEntity(scene);

        if (existing != null) {
            entity.setId(existing.getId());
            entity.setActive(existing.getActive());
            sceneConfigMapper.updateById(entity);
            log.info("更新场景配置: {}", scene.getSceneCode());
        } else {
            entity.setActive(false);
            sceneConfigMapper.insert(entity);
            log.info("新增场景配置: {}", scene.getSceneCode());
        }

        // 如果是激活场景，刷新缓存并发布事件
        SceneConfig active = activeSceneRef.get();
        if (active != null && active.getSceneCode().equals(scene.getSceneCode())) {
            activeSceneRef.set(scene);
            // 发布事件，由 SceneRuntimeSynchronizer 监听并同步到运行时组件
            eventPublisher.publishEvent(new SceneConfigChangedEvent(this, active, scene, "SAVE"));
        }

        return scene;
    }

    /**
     * 删除场景
     */
    public boolean deleteScene(Long id) {
        SceneConfigEntity entity = sceneConfigMapper.selectById(id);
        if (entity == null) return false;
        if (Boolean.TRUE.equals(entity.getActive())) {
            log.warn("不能删除当前激活的场景: {}", entity.getSceneCode());
            return false;
        }
        sceneConfigMapper.deleteById(id);
        log.info("已删除场景: {}", entity.getSceneCode());
        return true;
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
            if (Boolean.TRUE.equals(entity.getReplenishEnabled())) enabledDirections.add("REPLENISH");
        }
        if (strategyChains.isEmpty()) {
            putIfNotEmpty(strategyChains, "INBOUND", parseJsonList(entity.getInboundStrategyChain()));
            putIfNotEmpty(strategyChains, "OUTBOUND", parseJsonList(entity.getOutboundStrategyChain()));
            putIfNotEmpty(strategyChains, "REPLENISH", parseJsonList(entity.getReplenishStrategyChain()));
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
                .replenishEnabled(Boolean.TRUE.equals(entity.getReplenishEnabled()))
                .inboundStrategyChain(parseJsonList(entity.getInboundStrategyChain()))
                .outboundStrategyChain(parseJsonList(entity.getOutboundStrategyChain()))
                .replenishStrategyChain(parseJsonList(entity.getReplenishStrategyChain()))
                .moveStrategyChain(parseJsonList(entity.getMoveStrategyChain()))
                .enabledDirections(enabledDirections)
                .strategyChains(strategyChains)
                .directAisles(entity.getDirectAisles() != null ? entity.getDirectAisles() : "")
                .globalDirect(Boolean.TRUE.equals(entity.getGlobalDirect()))
                .dockStrategy(DockStrategy.fromOrDefault(entity.getDockStrategy()))
                .noRackMode(Boolean.TRUE.equals(entity.getNoRackMode()))
                .compensationMode(CompensationMode.fromOrDefault(entity.getCompensationMode()))
                .compensationTarget(CompensationTarget.fromOrDefault(entity.getCompensationTarget()))
                .replenishAutoStart(Boolean.TRUE.equals(entity.getReplenishAutoStart()))
                .replenishThreshold(entity.getReplenishThreshold() != null ? entity.getReplenishThreshold() : 3)
                .replenishIntervalSec(entity.getReplenishIntervalSec() != null ? entity.getReplenishIntervalSec() : 30)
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
        entity.setReplenishEnabled(scene.isReplenishEnabled());
        entity.setInboundStrategyChain(toJsonList(scene.getInboundStrategyChain()));
        entity.setOutboundStrategyChain(toJsonList(scene.getOutboundStrategyChain()));
        entity.setReplenishStrategyChain(toJsonList(scene.getReplenishStrategyChain()));
        entity.setMoveStrategyChain(toJsonList(scene.getMoveStrategyChain()));
        entity.setEnabledDirections(toJsonList(scene.getEnabledDirections()));
        entity.setStrategyChains(toJsonMap(scene.getStrategyChains()));
        // 旧四列同步为新 Map 的投影，保证老版本/外部脚本读取一致
        entity.setInboundEnabled(scene.isDirectionEnabled("INBOUND"));
        entity.setOutboundEnabled(scene.isDirectionEnabled("OUTBOUND"));
        entity.setMoveEnabled(scene.isDirectionEnabled("MOVE"));
        entity.setReplenishEnabled(scene.isDirectionEnabled("REPLENISH"));
        entity.setInboundStrategyChain(toJsonList(scene.getStrategyChainFor("INBOUND")));
        entity.setOutboundStrategyChain(toJsonList(scene.getStrategyChainFor("OUTBOUND")));
        entity.setMoveStrategyChain(toJsonList(scene.getStrategyChainFor("MOVE")));
        entity.setReplenishStrategyChain(toJsonList(scene.getStrategyChainFor("REPLENISH")));;
        entity.setDirectAisles(scene.getDirectAisles());
        entity.setGlobalDirect(scene.isGlobalDirect());
        entity.setDockStrategy(scene.getDockStrategy().name());
        entity.setNoRackMode(scene.isNoRackMode());
        entity.setCompensationMode(scene.getCompensationMode() != null
                ? scene.getCompensationMode().name() : CompensationMode.NONE.name());
        entity.setCompensationTarget(scene.getCompensationTarget() != null
                ? scene.getCompensationTarget().name() : CompensationTarget.ORIGIN.name());
        entity.setReplenishAutoStart(scene.isReplenishAutoStart());
        entity.setReplenishThreshold(scene.getReplenishThreshold());
        entity.setReplenishIntervalSec(scene.getReplenishIntervalSec());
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
