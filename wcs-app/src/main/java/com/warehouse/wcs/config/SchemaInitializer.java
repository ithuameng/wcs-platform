package com.warehouse.wcs.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

/**
 * 嵌入模式（SQLite）启动时自动初始化数据库表结构。
 * <p>
 * 实现 ApplicationRunner 确保在 Spring 容器完全就绪后执行 DDL，
 * 避免与 DataSource / MyBatis-Plus 自动配置产生竞争条件。
 */
@Component
@Profile("embedded")
public class SchemaInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaInitializer.class);

    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    @Override
    public void run(ApplicationArguments args) {
        initDatabase();
    }

    private void initDatabase() {
        log.info("========== 嵌入模式启动，开始初始化 SQLite 数据库 ==========");
        log.info("数据库文件路径: {}", datasourceUrl.replace("jdbc:sqlite:", ""));

        try {
            // 确保 data 目录存在
            String dbPath = datasourceUrl.replace("jdbc:sqlite:", "");
            java.io.File dbFile = new java.io.File(dbPath);
            java.io.File parentDir = dbFile.getParentFile();
            if (parentDir != null && !parentDir.exists()) {
                parentDir.mkdirs();
                log.info("已创建数据目录: {}", parentDir.getAbsolutePath());
            }

            // 读取 DDL 文件
            ClassPathResource resource = new ClassPathResource("schema-sqlite.sql");
            StringBuilder sql = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (trimmed.isEmpty() || trimmed.startsWith("--")) {
                        continue;
                    }
                    sql.append(line).append("\n");
                }
            }

            // 逐条执行
            String ddlContent = sql.toString();
            try (Connection conn = DriverManager.getConnection(datasourceUrl);
                 Statement stmt = conn.createStatement()) {

                // 开启 WAL 模式提升并发性能
                stmt.execute("PRAGMA journal_mode=WAL");
                stmt.execute("PRAGMA busy_timeout=5000");
                stmt.execute("PRAGMA foreign_keys=ON");

                String[] statements = ddlContent.split(";");
                int executedCount = 0;
                for (String statement : statements) {
                    String trimmedStatement = statement.trim();
                    if (trimmedStatement.isEmpty()) {
                        continue;
                    }
                    try {
                        stmt.execute(trimmedStatement);
                        executedCount++;
                    } catch (Exception e) {
                        // 表已存在等错误，静默跳过
                        log.debug("SQL 语句跳过: {}", e.getMessage());
                    }
                }
                log.info("DDL 初始化完成，共执行 {} 条语句", executedCount);
            }

            log.info("========== SQLite 数据库初始化成功 ==========");
        } catch (Exception e) {
            log.error("SQLite 数据库初始化失败: {}", e.getMessage(), e);
        }
    }
}
