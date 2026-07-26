package com.warehouse.wcs.service.config.spi;

import com.warehouse.wcs.model.CustomStrategy;

import java.util.List;

/**
 * 自定义策略提供者 SPI。
 * 规则引擎（StrategyChainFactory）通过此接口获取自定义策略定义，
 * 由业务侧（CustomStrategyService）实现，避免引擎依赖持久层。
 */
public interface CustomStrategyProvider {

    /** 获取所有已启用的自定义策略 */
    List<CustomStrategy> listEnabled();

    /** 按策略名获取自定义策略，不存在返回 null */
    CustomStrategy getByName(String strategyName);
}
