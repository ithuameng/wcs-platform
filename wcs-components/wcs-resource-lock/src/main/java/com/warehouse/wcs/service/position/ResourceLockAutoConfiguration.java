package com.warehouse.wcs.service.position;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * 库位资源锁模块自动配置。
 * <p>引入 wcs-resource-lock 依赖即自动注册 {@link PositionService}（CAS 库位锁引擎，
 * 同时实现蓄单池 SPI {@code PositionRollback}）。
 * <p>若宿主应用已对 com.warehouse.wcs 做包扫描，Spring 会自动去重，不会重复注册。
 */
@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackages = {
        "com.warehouse.wcs.service.position",
        "com.warehouse.wcs.service.config"
})
public class ResourceLockAutoConfiguration {
}
