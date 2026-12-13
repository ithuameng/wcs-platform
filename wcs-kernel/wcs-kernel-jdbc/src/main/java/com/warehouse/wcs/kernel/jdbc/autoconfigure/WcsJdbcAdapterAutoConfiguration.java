package com.warehouse.wcs.kernel.jdbc.autoconfigure;

import org.mybatis.spring.annotation.MapperScan;
import com.warehouse.wcs.kernel.config.WcsKernelProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;

/**
 * JDBC 适配器自动配置。
 *
 * <p>将实体、Mapper、仓储服务与端口适配器注册到 Spring，使宿主只需启用内核 Starter
 * 即可获得完整持久化能力，无需自行声明 {@code @MapperScan}。</p>
 *
 * <p>替换持久化实现：{@code wcs.kernel.jdbc.enabled=false} 关闭本适配器，
 * 宿主自行提供 {@code PositionPort} / {@code TaskPlanStorePort} / {@code OrderPoolProvider}
 * 等端口实现即可，无需从依赖中排除本模块。</p>
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "wcs.kernel.jdbc", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(WcsKernelProperties.class)
@MapperScan("com.warehouse.wcs.mapper")
@ComponentScan(basePackages = {
        "com.warehouse.wcs.callback",
        "com.warehouse.wcs.config",
        "com.warehouse.wcs.entity",
        "com.warehouse.wcs.mapper",
        "com.warehouse.wcs.service.audit",
        "com.warehouse.wcs.service.config",
        "com.warehouse.wcs.service.exception",
        "com.warehouse.wcs.service.impl",
        "com.warehouse.wcs.service.mapping",
        "com.warehouse.wcs.service.orchestration.graph",
        "com.warehouse.wcs.service.pool",
        "com.warehouse.wcs.service.position",
        "com.warehouse.wcs.service.task",
        "com.warehouse.wcs.service.task.watchdog",
        "com.warehouse.wcs.service.wms"
})
public class WcsJdbcAdapterAutoConfiguration {
}
