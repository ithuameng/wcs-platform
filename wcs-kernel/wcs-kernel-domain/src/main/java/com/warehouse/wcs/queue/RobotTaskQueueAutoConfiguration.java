package com.warehouse.wcs.queue;

import com.warehouse.wcs.kernel.config.WcsKernelProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;

/**
 * AGV 任务队列模块自动配置。
 * <p>自动注册 {@link AgvTaskQueue}；车队与品类配置由 JDBC 适配器提供。
 * <p>宿主若已对 com.warehouse.wcs 做包扫描，Spring 会自动去重，不会重复注册。
 * <p>关闭方式：{@code wcs.kernel.robot-task-queue.enabled=false}。
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "wcs.kernel.robot-task-queue", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(WcsKernelProperties.class)
@ComponentScan(basePackageClasses = AgvTaskQueue.class)
public class RobotTaskQueueAutoConfiguration {
}
