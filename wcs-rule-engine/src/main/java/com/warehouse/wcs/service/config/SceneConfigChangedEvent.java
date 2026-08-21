package com.warehouse.wcs.service.config;

import com.warehouse.wcs.model.SceneConfig;
import org.springframework.context.ApplicationEvent;

/**
 * 场景配置变更事件。
 * <p>由 SceneConfigService 在"场景激活 / 激活场景保存"后发布，
 * 由下游模块（wcs-accumulation-pool 的 SceneRuntimeSynchronizer）监听，
 * 将配置同步到运行时组件，从而避免 rule-engine 反向依赖蓄单池。
 */
public class SceneConfigChangedEvent extends ApplicationEvent {

    private final SceneConfig oldScene;
    private final SceneConfig newScene;
    private final String trigger; // ACTIVATE / SAVE

    public SceneConfigChangedEvent(Object source, SceneConfig oldScene, SceneConfig newScene, String trigger) {
        super(source);
        this.oldScene = oldScene;
        this.newScene = newScene;
        this.trigger = trigger;
    }

    public SceneConfig getOldScene() { return oldScene; }
    public SceneConfig getNewScene() { return newScene; }
    public String getTrigger() { return trigger; }
}
