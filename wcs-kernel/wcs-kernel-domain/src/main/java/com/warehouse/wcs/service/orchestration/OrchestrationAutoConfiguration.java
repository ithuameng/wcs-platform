package com.warehouse.wcs.service.orchestration;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * 核心编排模块自动配置。
 * <p>注册 {@link TaskOrchestrator}、{@link com.warehouse.wcs.service.task.StepExecutor}、
 * {@link com.warehouse.wcs.service.task.TaskPlanStorePort}、{@link OrchestrationTraceStore}、
 * {@link OrchestrationServiceImpl} 及各步骤处理器（service.task.step 包）。
 * <p>本模块未注册 spring.factories，由 {@code @EnableWcs} 聚合导入激活；
 * 宿主若已对 com.warehouse.wcs 做包扫描（如 wcs-app），Spring 会自动去重，不会重复注册。
 *
 * @author WCS Platform
 */
@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackages = {
        "com.warehouse.wcs.service.orchestration",
        "com.warehouse.wcs.service.task",
        "com.warehouse.wcs.service.replenish",
        "com.warehouse.wcs.service.setup"
})
public class OrchestrationAutoConfiguration {
}
