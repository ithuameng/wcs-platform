package com.warehouse.wcs.kernel.jdbc.autoconfigure;

import org.flywaydb.core.Flyway;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;

/**
 * 库结构版本管理接线（Flyway 可选）。
 *
 * <p>内核的库结构此前只有一个整包脚本，给第三方部署时无法"只升一个版本"。
 * 本配置不强行引入 Flyway：宿主把 {@code flyway-core} 放进依赖后，
 * Spring Boot 的 Flyway 自动配置会接管启动期迁移，本类只补两条基线规则——</p>
 *
 * <ol>
 *   <li><b>存量库直接 baseline</b>：部署现场已有全量脚本建好的库、没有
 *       {@code flyway_schema_history} 表，{@code baselineOnMigrate=true} 让 Flyway
 *       把它标记为 {@code V1}，不会回头重放建表语句；</li>
 *   <li><b>基线版本固定为 1</b>：与 {@code classpath:db/migration/V1__baseline.sql}
 *       对齐，之后的 DDL 变更从 {@code V2__xxx.sql} 开始按序执行。</li>
 * </ol>
 *
 * <p>关闭方式：{@code wcs.kernel.migration.enabled=false}（例如现场由 DBA 独立维护库结构）。
 * 未引入 flyway 依赖时本配置整体不生效。</p>
 *
 * <p>注意：Flyway 对 MySQL 客户端指令 {@code DELIMITER} 不支持，存储过程/函数的初始化
 * 仍由 {@code scripts/sql/wcs-platform.sql} 负责；迁移目录里只放普通 DDL/DML。</p>
 *
 * @author WCS Platform
 */
@AutoConfiguration(before = FlywayAutoConfiguration.class)
@ConditionalOnClass(Flyway.class)
@ConditionalOnProperty(prefix = "wcs.kernel.migration", name = "enabled", matchIfMissing = true)
public class WcsFlywayAutoConfiguration {

    /** 存量库接入 Flyway 时按基线处理，避免重放历史建表脚本。 */
    @Bean
    @ConditionalOnMissingBean
    public FlywayConfigurationCustomizer wcsFlywayBaselineCustomizer() {
        return configuration -> configuration
                .baselineOnMigrate(true)
                .baselineVersion("1")
                .baselineDescription("WCS 内核基线（由 scripts/sql/wcs-platform.sql 建立）");
    }
}
