package com.warehouse.wcs.service.config.spi;

import com.warehouse.wcs.model.AisleDockConfig;

/**
 * 巷道-接驳位配置提供者 SPI。
 * 规则引擎（内置策略）通过此接口获取巷道对应的接驳位配置，
 * 由业务侧（AisleDockConfigService）实现，避免引擎依赖持久层。
 */
public interface AisleDockProvider {

    /** 按巷道编码获取接驳位配置，不存在返回 null */
    AisleDockConfig getByAisle(String aisleCode);
}
