package com.warehouse.wcs.kernel.jdbc.autoconfigure;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;

/**
 * JDBC 适配器自动配置。
 *
 * <p>将实体、Mapper、仓储服务与端口适配器注册到 Spring，使宿主只需启用内核 Starter
 * 即可获得完整持久化能力，无需自行声明 {@code @MapperScan}。</p>
 */
@AutoConfiguration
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
