package com.warehouse.wcs.service.pool;

import com.warehouse.wcs.kernel.port.OrderPoolProvider;
import com.warehouse.wcs.model.PooledOrder;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.config.SceneConfigChangedEvent;
import com.warehouse.wcs.service.config.spi.SceneConfigProvider;
import com.warehouse.wcs.service.orchestration.OrderPoolOrchestrator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

/**
 * 场景配置 → 运行时组件同步协调器。
 * <p>从原 SceneConfigService 拆出。位于 wcs-accumulation-pool，
 * 因为同步目标（OrderPoolOrchestrator/AccumulationTimer/ActiveChannelManager/AgvTaskQueue/AutoReplenishScheduler）
 * 均在该模块或其依赖链上。
 * <p>触发时机：应用启动完成 + 场景激活/保存（SceneConfigChangedEvent）。
 */
@Service
public class SceneRuntimeSynchronizer {

    private static final Logger log = LoggerFactory.getLogger(SceneRuntimeSynchronizer.class);

    private final OrderPoolProvider orderPoolService;
    private final ObjectProvider<SceneConfigProvider> sceneConfigProvider;

    /** 场景配置同步后的回调（供前端面板刷新 UI），非线程安全，仅 UI 线程注册 */
    private volatile Runnable onSyncCallback;

    /** 使用 ApplicationContext 延迟获取 Bean，避免与上游模块形成循环依赖 */
    @Autowired
    private ApplicationContext ctx;

    public SceneRuntimeSynchronizer(OrderPoolProvider orderPoolService,
                                    ObjectProvider<SceneConfigProvider> sceneConfigProvider) {
        this.orderPoolService = orderPoolService;
        this.sceneConfigProvider = sceneConfigProvider;
    }

    public void setOnSyncCallback(Runnable callback) {
        this.onSyncCallback = callback;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        log.info("应用启动完成，同步场景配置到运行时组件...");
        syncAllToRuntime();
    }

    @EventListener(SceneConfigChangedEvent.class)
    public void onSceneChanged(SceneConfigChangedEvent event) {
        SceneConfig newScene = event.getNewScene();
        if (newScene == null) return;
        checkPoolCompatibility(event.getOldScene(), newScene);
        syncAllToRuntime();
        log.info("场景变更已同步: {} ({})，触发: {}", newScene.getSceneCode(), newScene.getSceneName(), event.getTrigger());
    }

    public void syncAllToRuntime() {
        // 获取当前激活场景
        SceneConfig active = getActiveScene();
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

    private SceneConfig getActiveScene() {
        try {
            SceneConfigProvider provider = sceneConfigProvider.getIfAvailable();
            return provider != null ? provider.getActiveScene() : null;
        } catch (Exception e) {
            log.warn("获取激活场景失败: {}", e.getMessage());
            return null;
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
            // AutoReplenishScheduler 在 wcs-orchestration 模块，使用 ctx.getBean 延迟获取
            Object scheduler = ctx.getBean(Class.forName("com.warehouse.wcs.service.replenish.AutoReplenishScheduler"));

            int sceneTh = scene.getReplenishThreshold();
            java.lang.reflect.Method getThreshold = scheduler.getClass().getMethod("getThreshold");
            int currentTh = (int) getThreshold.invoke(scheduler);
            if (sceneTh != currentTh) {
                java.lang.reflect.Method setThreshold = scheduler.getClass().getMethod("setThreshold", int.class);
                setThreshold.invoke(scheduler, sceneTh);
                log.info("补空架阈值已同步: {} (来自场景 {})", sceneTh, scene.getSceneCode());
            }

            int sceneInt = scene.getReplenishIntervalSec();
            java.lang.reflect.Method getIntervalSec = scheduler.getClass().getMethod("getIntervalSec");
            int currentInt = (int) getIntervalSec.invoke(scheduler);
            if (sceneInt != currentInt) {
                java.lang.reflect.Method setIntervalSec = scheduler.getClass().getMethod("setIntervalSec", int.class);
                setIntervalSec.invoke(scheduler, sceneInt);
                log.info("补空架间隔已同步: {}s (来自场景 {})", sceneInt, scene.getSceneCode());
            }

            boolean sceneAuto = scene.isReplenishAutoStart();
            java.lang.reflect.Method isEnabled = scheduler.getClass().getMethod("isEnabled");
            boolean currentAuto = (boolean) isEnabled.invoke(scheduler);
            if (sceneAuto != currentAuto) {
                java.lang.reflect.Method setEnabled = scheduler.getClass().getMethod("setEnabled", boolean.class);
                setEnabled.invoke(scheduler, sceneAuto);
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

    /**
     * 检查场景切换前后蓄单池中订单的兼容性。
     *
     * 当新场景禁用了入库/出库/移库操作时，蓄单池中对应类型的订单
     * 将无法执行，成为死信。此处仅 warn 日志记录，不做强制清空。
     */
    private void checkPoolCompatibility(SceneConfig oldScene, SceneConfig newScene) {
        if (oldScene == null) return;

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
        for (PooledOrder order : orderPoolService.getAllOrders()) {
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
}
