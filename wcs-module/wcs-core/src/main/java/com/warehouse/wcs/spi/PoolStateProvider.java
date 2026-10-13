package com.warehouse.wcs.spi;

/**
 * 蓄单池状态查询 SPI。
 * <p>供规则引擎等上游模块在"不依赖 wcs-accumulation-pool"的前提下，
 * 查询蓄单池当前状态（用于场景切换前置校验等场景）。
 * <p>由 wcs-accumulation-pool 的 OrderPoolService 实现。
 */
public interface PoolStateProvider {

    /** 当前蓄单池订单总数 */
    int getCurrentSize();

    /** 蓄单池中是否有未处理的订单 */
    default boolean hasOrders() {
        return getCurrentSize() > 0;
    }
}
