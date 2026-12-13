package com.warehouse.wcs.callback;

import com.warehouse.wcs.kernel.config.WcsKernelProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;

/**
 * 可靠回调模块自动配置。
 * <p>引入 wcs-reliable-callback 依赖即自动注册 {@link ReliableCallbackService}、
 * {@link ReliableCallbackRetryScheduler}、{@link ReliableCallbackConfig}。
 * <p>注意：重试调度器使用 @Scheduled，宿主应用需开启 @EnableScheduling。
 * <p>关闭方式：{@code wcs.kernel.reliable-callback.enabled=false}。
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "wcs.kernel.reliable-callback", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(WcsKernelProperties.class)
@ComponentScan(basePackageClasses = ReliableCallbackAutoConfiguration.class)
public class ReliableCallbackAutoConfiguration {
}
