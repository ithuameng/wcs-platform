package com.warehouse.wcs.service.pool;

import com.warehouse.wcs.kernel.config.WcsKernelProperties;
import com.warehouse.wcs.kernel.port.OrderPoolProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;

/**
 * 蓄单池模块自动配置。
 * <p>引入 wcs-accumulation-pool 依赖即自动注册 {@link OrderPoolProvider} 的实现、
 * {@link AccumulationTimer}、{@link ActiveChannelManager}。
 * <p>蓄单池编排调度器 {@link com.warehouse.wcs.service.orchestration.OrderPoolOrchestrator}
 * 也随本模块提供（依赖 wcs-orchestration，由其自动配置在 service.orchestration 包扫描注册）。
 * <p>可选扩展点（SPI，宿主实现后自动生效）：
 * {@link com.warehouse.wcs.spi.PositionRollback}、
 * {@link com.warehouse.wcs.spi.HotAisleProvider}。
 * <p>关闭方式：{@code wcs.kernel.accumulation-pool.enabled=false}。
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "wcs.kernel.accumulation-pool", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(WcsKernelProperties.class)
@ComponentScan(basePackageClasses = AccumulationPoolAutoConfiguration.class)
public class AccumulationPoolAutoConfiguration {
}
