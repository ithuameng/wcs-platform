package com.warehouse.wcs.queue;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * AGV 任务队列模块自动配置。
 * <p>自动注册 {@link AgvTaskQueue}；车队与品类配置由 JDBC 适配器提供。
 * <p>若宿主应用已对 com.warehouse.wcs 做包扫描，Spring 会自动去重，不会重复注册。
 */
@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackageClasses = AgvTaskQueue.class)
public class RobotTaskQueueAutoConfiguration {
}
