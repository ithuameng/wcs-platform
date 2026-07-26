package com.warehouse.wcs.service.pool;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * 蓄单池模块自动配置。
 * <p>引入 wcs-accumulation-pool 依赖即自动注册 {@link OrderPoolService}、
 * {@link AccumulationTimer}、{@link ActiveChannelManager}。
 * <p>可选扩展点（SPI，宿主实现后自动生效）：
 * {@link com.warehouse.wcs.spi.PositionRollback}、
 * {@link com.warehouse.wcs.spi.HotAisleProvider}。
 * <p>若宿主应用已对 com.warehouse.wcs 做包扫描，Spring 会自动去重，不会重复注册。
 */
@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackageClasses = AccumulationPoolAutoConfiguration.class)
public class AccumulationPoolAutoConfiguration {
}
