package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.kernel.config.WcsKernelProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;

/**
 * 核心编排模块自动配置。
 * <p>注册 {@link TaskOrchestrator}、{@link com.warehouse.wcs.service.task.StepExecutor}、
 * {@link com.warehouse.wcs.service.task.TaskPlanStorePort}、{@link OrchestrationTraceStore}、
 * {@link OrchestrationServiceImpl} 及各步骤处理器（service.task.step 包）。
 * <p>宿主若已对 com.warehouse.wcs 做包扫描（如 wcs-app），Spring 会自动去重，不会重复注册。
 * <p>关闭方式：{@code wcs.kernel.orchestration.enabled=false}。
 *
 * @author WCS Platform
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "wcs.kernel.orchestration", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(WcsKernelProperties.class)
@ComponentScan(basePackages = {
        "com.warehouse.wcs.service.orchestration",
        "com.warehouse.wcs.service.task",
        "com.warehouse.wcs.service.replenish",
        "com.warehouse.wcs.service.setup"
})
public class OrchestrationAutoConfiguration {
}
