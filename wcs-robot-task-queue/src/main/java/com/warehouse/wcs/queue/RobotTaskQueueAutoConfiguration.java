package com.warehouse.wcs.queue;

import com.warehouse.wcs.config.AgvFleetConfig;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * AGV 任务队列模块自动配置。
 * <p>引入 wcs-robot-task-queue 依赖即自动注册 {@link AgvTaskQueue} 与 {@link AgvFleetConfig}。
 * <p>若宿主应用已对 com.warehouse.wcs 做包扫描，Spring 会自动去重，不会重复注册。
 */
@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackageClasses = {AgvTaskQueue.class, AgvFleetConfig.class})
public class RobotTaskQueueAutoConfiguration {
}
