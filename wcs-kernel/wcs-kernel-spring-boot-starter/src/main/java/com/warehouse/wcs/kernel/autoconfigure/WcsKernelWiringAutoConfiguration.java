package com.warehouse.wcs.kernel.autoconfigure;

import com.warehouse.wcs.config.VehicleClassRegistry;
import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.kernel.config.WcsKernelProperties;
import com.warehouse.wcs.kernel.health.WcsKernelHealthIndicator;
import com.warehouse.wcs.kernel.metrics.WcsKernelMetrics;
import com.warehouse.wcs.model.RetryPolicy;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.orchestration.StepBuilder;
import com.warehouse.wcs.service.orchestration.TaskOrchestrator;
import com.warehouse.wcs.service.task.gate.DispatchGate;
import com.warehouse.wcs.spi.RobotTagResolver;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 内核接线自动配置。
 *
 * <p>只负责提供默认 SPI Bean；StepBuilder 等组件通过构造器注入扩展，
 * 不再使用静态全局钩子。API 层的 {@link DirectionRegistry} / {@link RetryPolicy}
 * 不带 Spring 注解，由本类按 {@link WcsKernelProperties} 装配，
 * 宿主可用同类型 Bean 覆盖（{@code @ConditionalOnMissingBean}）。</p>
 */
@AutoConfiguration
@ConditionalOnClass(StepBuilder.class)
@EnableConfigurationProperties(WcsKernelProperties.class)
public class WcsKernelWiringAutoConfiguration {

    /** 纯内核宿主不一定扫描 com.warehouse.wcs.constant，这里补齐方向注册表。 */
    @Bean
    @ConditionalOnMissingBean
    public DirectionRegistry wcsDirectionRegistry() {
        return new DirectionRegistry();
    }

    /** 全局重试策略：参数全部来自 {@code wcs.retry.*}。 */
    @Bean
    @ConditionalOnMissingBean
    public RetryPolicy wcsRetryPolicy(WcsKernelProperties properties) {
        WcsKernelProperties.Retry cfg = properties.getRetry();
        return new RetryPolicy(cfg.isEnabled(), cfg.getMaxAttempts(), cfg.getBackoffBaseMs(),
                cfg.getMultiplier(), cfg.getMaxBackoffMs(), cfg.getRetryableTypes());
    }

    /**
     * 仅当宿主引入 JDBC 适配层时提供基于车辆品类表的默认解析实现。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(VehicleClassRegistry.class)
    static class JdbcRobotTagResolverConfiguration {

        @Bean
        @ConditionalOnMissingBean
        RobotTagResolver wcsRobotTagResolver(ObjectProvider<VehicleClassRegistry> registries) {
            return vehicleClass -> {
                VehicleClassRegistry registry = registries.getIfAvailable();
                return registry == null ? null : registry.robotTag(vehicleClass);
            };
        }
    }

    /** 宿主引入 micrometer 时，指标门面写入真实计量器。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(MeterRegistry.class)
    static class MicrometerMetricsConfiguration {

        @Bean
        @ConditionalOnMissingBean
        WcsKernelMetrics wcsKernelMetrics(ObjectProvider<MeterRegistry> registries) {
            return WcsKernelMetrics.of(registries.getIfAvailable());
        }
    }

    /** 宿主未引入 micrometer 时退化为空实现，内核埋点代码无需判空。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnMissingClass("io.micrometer.core.instrument.MeterRegistry")
    static class NoopMetricsConfiguration {

        @Bean
        @ConditionalOnMissingBean
        WcsKernelMetrics wcsKernelMetrics() {
            return WcsKernelMetrics.noop();
        }
    }

    /** 宿主引入 actuator 时暴露内核健康检查；未引入时不注册。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(HealthIndicator.class)
    static class KernelHealthConfiguration {

        @Bean
        @ConditionalOnMissingBean(name = "wcsKernelHealthIndicator")
        HealthIndicator wcsKernelHealthIndicator(WcsKernelProperties properties,
                                                 ObjectProvider<WcsKernelMetrics> metrics,
                                                 ObjectProvider<TaskOrchestrator> orchestrator,
                                                 ObjectProvider<AgvTaskQueue> taskQueue,
                                                 ObjectProvider<DispatchGate> dispatchGate) {
            return new WcsKernelHealthIndicator(properties,
                    metrics.getIfAvailable(WcsKernelMetrics::noop),
                    orchestrator, taskQueue, dispatchGate);
        }
    }
}
