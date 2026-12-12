package com.warehouse.wcs.service.orchestration;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * 任务流规则引擎模块自动配置。
 * <p>引入 wcs-rule-engine 依赖即自动注册 {@link SceneRouter}、{@link StrategyChainFactory}。
 * 编排策略在项目中直接开发：实现 {@link OrchestrationStrategy} 并添加 {@link StrategyMetadata} 注解，由 Spring 自动注册。
 * <p>必需扩展点（SPI，需宿主提供实现）：
 * {@link com.warehouse.wcs.service.config.spi.SceneConfigProvider}、
 * {@link com.warehouse.wcs.service.config.spi.AisleDockProvider}。
 * <p>若宿主应用已对 com.warehouse.wcs 做包扫描，Spring 会自动去重，不会重复注册。
 */
@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackages = {
        "com.warehouse.wcs.service.orchestration",
        "com.warehouse.wcs.service.config"
})
public class RuleEngineAutoConfiguration {
}
