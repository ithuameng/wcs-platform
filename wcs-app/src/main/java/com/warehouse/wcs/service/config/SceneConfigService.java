package com.warehouse.wcs.service.config;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.SceneConfigEntity;
import com.warehouse.wcs.entity.TaskPlanEntity;
import com.warehouse.wcs.mapper.SceneConfigMapper;
import com.warehouse.wcs.mapper.TaskPlanMapper;
import com.warehouse.wcs.model.DockStrategy;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.orchestration.OrderPoolOrchestrator;
import com.warehouse.wcs.service.pool.AccumulationTimer;
import com.warehouse.wcs.service.pool.ActiveChannelManager;
import com.warehouse.wcs.service.pool.OrderPoolService;
import com.warehouse.wcs.service.replenish.AutoReplenishScheduler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import com.warehouse.wcs.service.config.spi.SceneConfigProvider;

import javax.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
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
    private final OrderPoolService orderPoolService;

    /** 场景配置同步后的回调（供 GUI 面板刷新 UI），非线程安全，仅 UI 线程注册 */
    private volatile Runnable onSyncCallback;

    /**
     * 注册场景同步回调（由 GUI 面板在初始化时调用，用于刷新自动补空架等 UI 状态）
     */
    public void setOnSyncCallback(Runnable callback) {
        this.onSyncCallback = callback;
    }

    /**
     * 使用 ApplicationContext 延迟获取这些 Bean，而非直接字段注入。
     * 原因：这些 Bean 的依赖链（→ TaskOrchestrator → SceneRouter → SceneConfigService）
     * 会形成循环依赖，Spring Boot 2.6+ 默认禁止。
     * 通过 ctx.getBean() 在运行时按需获取，彻底解除编译/启动时的循环。
     */
    @Autowired
    private org.springframework.context.ApplicationContext ctx;

    /** 当前激活场景的缓存（线程安全） */
    private final AtomicReference<SceneConfig> activeSceneRef = new AtomicReference<>();

    public SceneConfigService(SceneConfigMapper sceneConfigMapper,
                              TaskPlanMapper taskPlanMapper,
                              OrderPoolService orderPoolService) {
        this.sceneConfigMapper = sceneConfigMapper;
        this.taskPlanMapper = taskPlanMapper;
        this.orderPoolService = orderPoolService;
    }

    @PostConstruct
    public void init() {
        // 从 seed 资源加载内置场景（初始数据已外置到 scene-config-seed.json）
        this.builtinScenes = loadBuiltinScenes();

        // 检查数据库中是否已有场景配置
        List<SceneConfigEntity> existing = sceneConfigMapper.selectList(null);
        if (existing == null || existing.isEmpty()) {
            log.info("数据库无场景配置，初始化内置场景...");
            initBuiltinScenes();
        } else {
            log.info("数据库已有 {} 个场景配置", existing.size());
            // 修复策略链为空的场景（旧版初始化可能未写入策略链数据）
            repairEmptyStrategyChains(existing);
        }

        // 加载激活场景到缓存
        SceneConfigEntity activeEntity = sceneConfigMapper.selectActive();
        if (activeEntity != null) {
            activeSceneRef.set(toModel(activeEntity));
            log.info("当前激活场景: {} ({})", activeEntity.getSceneCode(), activeEntity.getSceneName());
        } else {
            // 无激活场景，使用默认标准仓库作为运行时降级
            log.info("暂无激活场景，等待初始化向导完成首次激活");
            activeSceneRef.set(SceneConfig.createStandard());
        }

        // 同步所有场景配置到运行时组件
        // 注意：不在 @PostConstruct 阶段同步，因为此时依赖 SceneConfigService 的 Bean
        // （如 SceneRouter → TaskOrchestrator → AutoReplenishScheduler）尚未创建完毕，
        // 会导致循环依赖异常。同步由 ApplicationReadyEvent 保证在所有 Bean 就绪后执行。
    }

    /**
     * 应用完全启动后再次同步场景配置。
     *
     * 背景：@PostConstruct 阶段某些 Bean（如 AutoReplenishScheduler）可能尚未就绪，
     * ctx.getBean() 会失败导致 syncReplenishConfig 静默跳过。
     * ApplicationReadyEvent 在所有 Bean 初始化完成后触发，确保同步一定生效。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        log.info("应用启动完成，再次同步场景配置到运行时组件...");
        syncAllToRuntime();
    }

    /**
     * 从 classpath 的 scene-config-seed.json 加载内置场景定义。
     * 该文件替代原先写死在 SceneConfig.java 中的 6 个 createXxx() 常量，
     * 使"初始场景数据"成为可外部编辑的配置而非代码。
     * 若 seed 加载失败，降级为空列表（全新库不会预置场景，已有库不受影响）。
     */
    private List<SceneConfig> loadBuiltinScenes() {
        try {
            return SceneSeedLoader.load();
        } catch (Exception e) {
            log.error("加载场景 seed 失败，全新库将不会预置内置场景: {}", e.getMessage(), e);
            return Collections.emptyList();
        }
    }

    /**
     * 初始化内置场景到数据库
     */
    private void initBuiltinScenes() {
        for (SceneConfig scene : builtinScenes) {
            SceneConfigEntity entity = toEntity(scene);
            // 不自动激活任何场景，由初始化向导完成首次激活
            entity.setActive(false);
            sceneConfigMapper.insert(entity);
        }
        log.info("已初始化 {} 个内置场景（均未激活，等待初始化向导）", builtinScenes.size());
    }

    /**
     * 修复策略链为空的场景 — 用内置默认值填充（向后兼容）
     *
     * 旧版 SQL 初始化时策略链字段默认值可能为 '[]'，
     * 导致前端展示"空"。此方法在启动时自动检测并修复。
     */
    private void repairEmptyStrategyChains(List<SceneConfigEntity> existing) {
        int repaired = 0;
        for (SceneConfigEntity entity : existing) {
            // 检查是否有任何一个策略链字段为空
            boolean needsRepair = isEmptyChain(entity.getInboundStrategyChain())
                    && isEmptyChain(entity.getOutboundStrategyChain())
                    && isEmptyChain(entity.getReplenishStrategyChain())
                    && isEmptyChain(entity.getMoveStrategyChain());

            if (!needsRepair) continue;

            // 查找对应的内置场景
            SceneConfig builtin = null;
            for (SceneConfig b : builtinScenes) {
                if (b.getSceneCode().equals(entity.getSceneCode())) {
                    builtin = b;
                    break;
                }
            }
            if (builtin == null) continue;

            entity.setInboundStrategyChain(toJsonList(builtin.getInboundStrategyChain()));
            entity.setOutboundStrategyChain(toJsonList(builtin.getOutboundStrategyChain()));
            entity.setReplenishStrategyChain(toJsonList(builtin.getReplenishStrategyChain()));
            entity.setMoveStrategyChain(toJsonList(builtin.getMoveStrategyChain()));
            sceneConfigMapper.updateById(entity);
            repaired++;
            log.info("修复场景 [{}] 策略链数据", entity.getSceneCode());
        }

        if (repaired > 0) {
            log.info("已修复 {} 个场景的策略链数据", repaired);
        }
    }

    private boolean isEmptyChain(String json) {
        return json == null || json.isEmpty() || "[]".equals(json.trim());
    }

    // ==================== 查询 ====================

    /**
     * 获取当前激活的场景配置（从缓存获取，缓存为空时从数据库加载）
     */
    public SceneConfig getActiveScene() {
        SceneConfig scene = activeSceneRef.get();
        if (scene == null) {
            // 缓存为空，从数据库加载
            SceneConfigEntity entity = sceneConfigMapper.selectActive();
            if (entity != null) {
                scene = toModel(entity);
                activeSceneRef.set(scene);
            } else {
                log.warn("无激活场景，使用默认标准仓库");
                scene = SceneConfig.createStandard();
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
     * 数据来自 scene-config-seed.json，已外置，无需硬编码。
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
        if (orderPoolService != null && orderPoolService.getCurrentSize() > 0) {
            log.warn("切换场景被阻止: 蓄单池中还有 {} 个订单", orderPoolService.getCurrentSize());
            throw new IllegalStateException("蓄单池中还有 " + orderPoolService.getCurrentSize() + " 个订单未处理，无法切换场景。请清空蓄单池后再切换。");
        }

        SceneConfig oldScene = activeSceneRef.get();
        SceneConfig newScene = toModel(entity);

        // ===== 蓄单池兼容性检查 =====
        checkPoolCompatibility(oldScene, newScene);

        sceneConfigMapper.deactivateAll();
        sceneConfigMapper.activateById(id);

        // 刷新缓存
        activeSceneRef.set(newScene);

        // 同步所有场景配置到运行时组件
        syncAllToRuntime();

        log.info("场景已切换: {} -> {} ({})", newScene.getSceneCode(), newScene.getSceneName(), newScene.getDescription());
        return newScene;
    }

    /**
     * 检查场景切换前后蓄单池中订单的兼容性。
     *
     * 当新场景禁用了入库/出库/移库操作时，蓄单池中对应类型的订单
     * 将无法执行，成为死信。此处仅 warn 日志记录，不做强制清空。
     */
    private void checkPoolCompatibility(SceneConfig oldScene, SceneConfig newScene) {
        if (oldScene == null) return;
        if (orderPoolService == null) return;

        int poolSize = orderPoolService.getCurrentSize();
        if (poolSize == 0) return;

        boolean inboundDisabled = oldScene.isInboundEnabled() && !newScene.isInboundEnabled();
        boolean outboundDisabled = oldScene.isOutboundEnabled() && !newScene.isOutboundEnabled();
        boolean moveDisabled = oldScene.isMoveEnabled() && !newScene.isMoveEnabled();

        if (!inboundDisabled && !outboundDisabled && !moveDisabled) {
            return; // 无任务类型被禁用，无需检查
        }

        // 统计蓄单池中受影响的订单数
        int affectedInbound = 0;
        int affectedOutbound = 0;
        int affectedMove = 0;
        for (com.warehouse.wcs.model.PooledOrder order : orderPoolService.getAllOrders()) {
            if (inboundDisabled && order.isInbound()) affectedInbound++;
            if (outboundDisabled && order.isOutbound()) affectedOutbound++;
            if (moveDisabled && order.isMove()) affectedMove++;
        }
        int totalAffected = affectedInbound + affectedOutbound + affectedMove;

        if (totalAffected > 0) {
            log.warn("========== 场景切换蓄单池兼容性告警 ==========");
            log.warn("切换前场景: {} ({})", oldScene.getSceneCode(), oldScene.getSceneName());
            log.warn("切换后场景: {} ({})", newScene.getSceneCode(), newScene.getSceneName());
            log.warn("蓄单池总订单数: {}", poolSize);
            if (affectedInbound > 0) log.warn("  - 入库订单 {} 个（新场景已禁用入库）", affectedInbound);
            if (affectedOutbound > 0) log.warn("  - 出库订单 {} 个（新场景已禁用出库）", affectedOutbound);
            if (affectedMove > 0) log.warn("  - 移库订单 {} 个（新场景已禁用移库）", affectedMove);
            log.warn("以上 {} 个订单将成为死信（在新场景下无法执行），建议清空蓄单池后切换", totalAffected);
            log.warn("================================================");
        }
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

        // 如果是激活场景，刷新缓存
        SceneConfig active = activeSceneRef.get();
        if (active != null && active.getSceneCode().equals(scene.getSceneCode())) {
            activeSceneRef.set(scene);
            // 同步所有场景配置到运行时组件（编辑激活场景可能改变了各项参数）
            syncAllToRuntime();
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

    // ==================== 场景配置 → 运行时组件同步 ====================

    /**
     * 将当前激活场景的所有可同步配置推送到对应运行时组件。
     *
     * 背景：系统存在"双路径"问题——场景配置存入 DB（GUI 可编辑），
     * 但多个运行时组件从 @Value("${wcs.xxx}") 读取 yml 值（启动时一次性注入），
     * 导致 GUI 修改后不生效。
     *
     * 此方法充当桥梁，在以下时机自动调用：
     *   - 启动加载 (init)
     *   - 场景切换 (activateScene)
     *   - 编辑激活场景后保存 (saveOrUpdate)
     */
    private void syncAllToRuntime() {
        SceneConfig active = activeSceneRef.get();
        if (active == null) return;

        syncOrderPoolEnabled(active);
        syncAccumulationSeconds(active);
        syncMaxActiveChannels(active);
        syncOrderPoolParams(active);
        syncReplenishConfig(active);
        syncAislePriority(active);

        // 通知 GUI 面板刷新（如自动补空架开关状态）
        Runnable cb = onSyncCallback;
        if (cb != null) {
            cb.run();
        }
    }

    /** 同步蓄单池总开关 */
    private void syncOrderPoolEnabled(SceneConfig scene) {
        try {
            OrderPoolOrchestrator orchestrator = ctx.getBean(OrderPoolOrchestrator.class);
            boolean sceneEnabled = scene.isOrderPoolEnabled();
            if (sceneEnabled != orchestrator.isEnabled()) {
                orchestrator.setEnabled(sceneEnabled);
                log.info("蓄单池开关已同步: enabled = {} (来自场景 {})", sceneEnabled, scene.getSceneCode());
            }
        } catch (Exception ignored) {
            // Bean 不存在，忽略
        }
    }

    /** 同步蓄单倒计时秒数 */
    private void syncAccumulationSeconds(SceneConfig scene) {
        try {
            AccumulationTimer timer = ctx.getBean(AccumulationTimer.class);
            int sceneVal = scene.getAccumulationSeconds();
            if (sceneVal != timer.getAccumulationSeconds()) {
                timer.setAccumulationSeconds(sceneVal);
                // 若倒计时已在运行（如重启后从数据库恢复的 POOLING 订单），
                // 用场景配置的新时长重新开始，避免沿用 yml 默认值(60s)启动的旧倒计时
                if (timer.isCounting()) {
                    timer.reset();
                    log.info("蓄单倒计时已用新时长重新开始: {}s (来自场景 {})", sceneVal, scene.getSceneCode());
                } else {
                    log.info("蓄单倒计时已同步: {}s (来自场景 {})", sceneVal, scene.getSceneCode());
                }
            }
        } catch (Exception ignored) {
        }
    }

    /** 同步最大活跃通道数 */
    private void syncMaxActiveChannels(SceneConfig scene) {
        try {
            ActiveChannelManager mgr = ctx.getBean(ActiveChannelManager.class);
            int sceneVal = scene.getMaxActiveChannels();
            if (sceneVal != mgr.getMaxActiveChannels()) {
                mgr.setMaxActiveChannels(sceneVal);
                log.info("最大活跃通道数已同步: {} (来自场景 {})", sceneVal, scene.getSceneCode());
            }
        } catch (Exception ignored) {
        }
    }

    private void syncOrderPoolParams(SceneConfig scene) {
        try {
            OrderPoolOrchestrator orchestrator = ctx.getBean(OrderPoolOrchestrator.class);
            int sceneMaxWait = scene.getMaxWaitMinutes();
            long sceneRetryMs = scene.getRetryIntervalMs();
            long sceneTimeoutMs = scene.getTimeoutCheckIntervalMs();

            if (sceneMaxWait != orchestrator.getMaxWaitMinutes()) {
                orchestrator.setMaxWaitMinutes(sceneMaxWait);
                log.info("单巷道最大等待时间已同步: {} 分钟 (来自场景 {})", sceneMaxWait, scene.getSceneCode());
            }
            if (sceneRetryMs != orchestrator.getRetryIntervalMs()) {
                orchestrator.setRetryIntervalMs(sceneRetryMs);
                log.info("编排失败重试间隔已同步: {} ms (来自场景 {})", sceneRetryMs, scene.getSceneCode());
            }
            if (sceneTimeoutMs != orchestrator.getTimeoutCheckIntervalMs()) {
                orchestrator.setTimeoutCheckIntervalMs(sceneTimeoutMs);
                log.info("超时检查间隔已同步: {} ms (来自场景 {})", sceneTimeoutMs, scene.getSceneCode());
            }
        } catch (Exception ignored) {
        }
    }

    /** 同步自动补空架配置（阈值、间隔、自动启动开关） */
    private void syncReplenishConfig(SceneConfig scene) {
        try {
            AutoReplenishScheduler scheduler = ctx.getBean(AutoReplenishScheduler.class);

            int sceneTh = scene.getReplenishThreshold();
            if (sceneTh != scheduler.getThreshold()) {
                scheduler.setThreshold(sceneTh);
                log.info("补空架阈值已同步: {} (来自场景 {})", sceneTh, scene.getSceneCode());
            }

            int sceneInt = scene.getReplenishIntervalSec();
            if (sceneInt != scheduler.getIntervalSec()) {
                scheduler.setIntervalSec(sceneInt);
                log.info("补空架间隔已同步: {}s (来自场景 {})", sceneInt, scene.getSceneCode());
            }

            boolean sceneAuto = scene.isReplenishAutoStart();
            if (sceneAuto != scheduler.isEnabled()) {
                scheduler.setEnabled(sceneAuto);
                log.info("补空架自动启动已同步: {} (来自场景 {})", sceneAuto, scene.getSceneCode());
            }
        } catch (Exception e) {
            log.warn("[场景同步] 同步补空架配置失败 (场景={}): {}", scene.getSceneCode(), e.getMessage());
        }
    }

    /** 同步巷道优先调度配置 */
    private void syncAislePriority(SceneConfig scene) {
        try {
            AgvTaskQueue queue = ctx.getBean(AgvTaskQueue.class);
            queue.setAislePriorityEnabled(scene.isAislePriorityEnabled());
            queue.setAislePriorityMaxWaitMs(scene.getAislePriorityMaxWaitMs());
            log.info("巷道优先已同步: enabled={}, maxWaitMs={}ms (来自场景 {})",
                    scene.isAislePriorityEnabled(), scene.getAislePriorityMaxWaitMs(), scene.getSceneCode());
        } catch (Exception ignored) {
        }
    }

    // ==================== 模型转换 ====================

    private SceneConfig toModel(SceneConfigEntity entity) {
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
                .directAisles(entity.getDirectAisles() != null ? entity.getDirectAisles() : "")
                .globalDirect(Boolean.TRUE.equals(entity.getGlobalDirect()))
                .dockStrategy(DockStrategy.fromOrDefault(entity.getDockStrategy()))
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
        entity.setDirectAisles(scene.getDirectAisles());
        entity.setGlobalDirect(scene.isGlobalDirect());
        entity.setDockStrategy(scene.getDockStrategy().name());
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
}
