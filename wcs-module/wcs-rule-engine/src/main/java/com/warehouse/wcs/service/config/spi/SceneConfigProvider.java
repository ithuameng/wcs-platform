package com.warehouse.wcs.service.config.spi;

import com.warehouse.wcs.model.SceneConfig;

/**
 * 场景配置提供者 SPI。
 * 规则引擎（SceneRouter）通过此接口获取当前激活场景，
 * 由业务侧（SceneConfigService）实现，避免引擎依赖持久层。
 */
public interface SceneConfigProvider {

    /** 获取当前激活的场景配置（含任务流规则） */
    SceneConfig getActiveScene();
}
