package com.warehouse.wcs.callback;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * 可靠回调模块自动配置。
 * <p>引入 wcs-reliable-callback 依赖即自动注册 {@link ReliableCallbackService}、
 * {@link ReliableCallbackRetryScheduler}、{@link ReliableCallbackConfig}。
 * <p>注意：重试调度器使用 @Scheduled，宿主应用需开启 @EnableScheduling。
 * <p>若宿主应用已对 com.warehouse.wcs 做包扫描，Spring 会自动去重，不会重复注册。
 */
@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackageClasses = ReliableCallbackAutoConfiguration.class)
public class ReliableCallbackAutoConfiguration {
}
