package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.kernel.config.WcsKernelProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;

/**
 * 任务流规则引擎模块自动配置。
 * <p>引入 wcs-rule-engine 依赖即自动注册 {@link SceneRouter}、{@link StrategyChainFactory}。
 * 编排策略在项目中直接开发：实现 {@link OrchestrationStrategy} 并添加 {@link StrategyMetadata} 注解，由 Spring 自动注册。
 * <p>必需扩展点（SPI，需宿主提供实现）：
 * {@link com.warehouse.wcs.service.config.spi.SceneConfigProvider}、
 * {@link com.warehouse.wcs.service.config.spi.AisleDockProvider}。
 * <p>关闭方式：{@code wcs.kernel.rule-engine.enabled=false}。
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "wcs.kernel.rule-engine", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(WcsKernelProperties.class)
@ComponentScan(basePackages = {
        "com.warehouse.wcs.service.orchestration",
        "com.warehouse.wcs.service.config"
})
public class RuleEngineAutoConfiguration {
}
