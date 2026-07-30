package com.warehouse.wcs.config;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusPropertiesCustomizer;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.TypeHandlerRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import javax.annotation.PostConstruct;
import java.time.LocalDateTime;

/**
 * SQLite 嵌入模式 MyBatis-Plus 配置。
 * <p>
 * 注册 SQLite 专用的 LocalDateTime TypeHandler，
 * 解决 SQLite 不原生支持 DATETIME 类型的问题。
 */
@Configuration
@Profile("embedded")
public class SqliteMybatisPlusConfig {

    private static final Logger log = LoggerFactory.getLogger(SqliteMybatisPlusConfig.class);

    private final SqlSessionFactory sqlSessionFactory;

    public SqliteMybatisPlusConfig(SqlSessionFactory sqlSessionFactory) {
        this.sqlSessionFactory = sqlSessionFactory;
    }

    @PostConstruct
    public void registerTypeHandlers() {
        TypeHandlerRegistry registry = sqlSessionFactory.getConfiguration().getTypeHandlerRegistry();
        registry.register(LocalDateTime.class, new SqliteLocalDateTimeTypeHandler());
        registry.register(LocalDateTime.class, JdbcType.VARCHAR, new SqliteLocalDateTimeTypeHandler());
        log.info("[嵌入模式] 已注册 SQLite LocalDateTime TypeHandler");
    }
}
