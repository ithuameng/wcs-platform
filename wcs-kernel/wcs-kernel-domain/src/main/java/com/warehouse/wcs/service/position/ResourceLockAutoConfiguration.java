package com.warehouse.wcs.service.position;

import com.warehouse.wcs.kernel.config.WcsKernelProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;

/**
 * 库位资源锁模块自动配置。
 * <p>引入 wcs-resource-lock 依赖即自动注册 {@link PositionPort}（CAS 库位锁引擎，
 * 同时实现蓄单池 SPI {@code PositionRollback}）。
 * <p>宿主若已对 com.warehouse.wcs 做包扫描，Spring 会自动去重，不会重复注册。
 * <p>关闭方式：{@code wcs.kernel.resource-lock.enabled=false}（宿主需自备 {@code PositionPort} 实现）。
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "wcs.kernel.resource-lock", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(WcsKernelProperties.class)
@ComponentScan(basePackages = {
        "com.warehouse.wcs.service.position",
        "com.warehouse.wcs.service.config"
})
public class ResourceLockAutoConfiguration {
}
