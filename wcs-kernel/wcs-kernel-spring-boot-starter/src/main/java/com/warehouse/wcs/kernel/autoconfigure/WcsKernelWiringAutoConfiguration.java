package com.warehouse.wcs.kernel.autoconfigure;

import com.warehouse.wcs.config.VehicleClassRegistry;
import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.model.RetryPolicy;
import com.warehouse.wcs.service.orchestration.StepBuilder;
import com.warehouse.wcs.spi.RobotTagResolver;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 内核接线自动配置。
 *
 * <p>只负责提供默认 SPI Bean；StepBuilder 等组件通过构造器注入扩展，
 * 不再使用静态全局钩子。</p>
 */
@AutoConfiguration
@ConditionalOnClass(StepBuilder.class)
public class WcsKernelWiringAutoConfiguration {

    /** 纯内核宿主不一定扫描 com.warehouse.wcs.constant，这里补齐方向注册表。 */
    @Bean
    @ConditionalOnMissingBean
    public DirectionRegistry wcsDirectionRegistry() {
        return new DirectionRegistry();
    }

    /** 纯内核宿主不一定扫描 com.warehouse.wcs.model，这里补齐全局重试策略。 */
    @Bean
    @ConditionalOnMissingBean
    public RetryPolicy wcsRetryPolicy(
            @Value("${wcs.retry.enabled:true}") boolean enabled,
            @Value("${wcs.retry.max-attempts:3}") int maxAttempts,
            @Value("${wcs.retry.backoff-base-ms:30000}") long backoffBaseMs,
            @Value("${wcs.retry.multiplier:2.0}") double multiplier,
            @Value("${wcs.retry.max-backoff-ms:300000}") long maxBackoffMs,
            @Value("${wcs.retry.retryable-types:DISPATCH_FAIL,TIMEOUT,DEVICE_OFFLINE}") String retryableTypes) {
        return new RetryPolicy(enabled, maxAttempts, backoffBaseMs, multiplier, maxBackoffMs, retryableTypes);
    }

    /** 仅在宿主引入 JDBC 适配层时提供基于车辆品类表的默认解析实现。 */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.warehouse.wcs.config.VehicleClassRegistry")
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
}
