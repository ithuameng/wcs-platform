package com.warehouse.wcs;

import com.warehouse.wcs.ui.GuiMain;
import org.mybatis.spring.annotation.MapperScan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

/**
 * AGV 仓储 WCS 调度系统 - Spring Boot 启动入口
 *
 * 架构说明：
 *   1. Spring Boot 作为后端框架，管理 Bean 生命周期，提供 REST API
 *   2. JavaFX 作为 GUI 前端，通过 SpringContextHolder 获取业务 Bean
 *   3. 两者共享同一个 Spring 容器，统一管理 PositionService / TaskOrchestrator 等组件
 *   4. MySQL + MyBatis-Plus 持久化库位数据
 *
 * 启动方式：
 *   mvn spring-boot:run
 *   或
 *   java -jar agv-wcs-3.0.0.jar
 *
 * 启动参数：
 *   --gui  启动 JavaFX 图形界面（默认仅启动后端 REST API）
 */
@SpringBootApplication
@MapperScan("com.warehouse.wcs.mapper")
@EnableScheduling
public class WcsApplication {

    private static final Logger log = LoggerFactory.getLogger(WcsApplication.class);

    public static void main(String[] args) {
        // 嵌入模式：在 Spring 启动前确保数据目录存在，避免 SQLite 连接失败
        ensureDataDirExists(args);

        // 判断是否启动 GUI
        boolean guiMode = false;
        for (String arg : args) {
            if ("--gui".equalsIgnoreCase(arg)) {
                guiMode = true;
                break;
            }
        }

        if (guiMode) {
            // GUI 模式：后台启动 Spring Boot，主线程立即启动 JavaFX（显示 Splash）
            new Thread(() -> {
                SpringApplication.run(WcsApplication.class, args);
            }, "spring-boot-loader").start();

            // 启动 JavaFX（Application.launch 会阻塞直到窗口关闭）
            javafx.application.Application.launch(GuiMain.class, args);
        } else {
            // 后端模式（默认）：启动 Spring Boot REST API，配合 wcs-desktop 前端
            SpringApplication.run(WcsApplication.class, args);
            log.info("============================================");
            log.info("  AGV WCS 调度系统 v3.0 (Spring Boot)");
            log.info("  后端 API: http://localhost:12000");
            log.info("  前端界面: cd wcs-desktop && npm run dev");
            log.info("  Actuator: http://localhost:12000/actuator");
            log.info("============================================");
        }
    }

    /**
     * 嵌入模式：在 Spring 容器启动前完成 SQLite 的全部初始化工作。
     * <p>
     * 必须在 SpringApplication.run() 之前执行，否则 AisleDockConfigService 等
     * Bean 的 @PostConstruct 会在表还没建好时就尝试查询数据库，导致启动失败。
     * <p>
     * 执行顺序：创建数据目录 → 连接 SQLite → 执行 DDL → 关闭连接 → 启动 Spring
     */
    private static void ensureDataDirExists(String[] args) {
        boolean isEmbedded = isEmbeddedProfile(args);

        if (!isEmbedded) {
            return;
        }

        // 1. 创建数据目录
        File dataDir = new File("./data");
        if (!dataDir.exists()) {
            boolean created = dataDir.mkdirs();
            if (created) {
                log.info("[嵌入模式] 已创建数据目录: {}", dataDir.getAbsolutePath());
            }
        }

        // 2. 连接 SQLite 并执行 DDL（Spring 启动前完成）
        String dbUrl = "jdbc:sqlite:./data/wcs.db";
        try (Connection conn = DriverManager.getConnection(dbUrl);
             Statement stmt = conn.createStatement()) {

            // 开启 WAL 模式
            stmt.execute("PRAGMA journal_mode=WAL");
            stmt.execute("PRAGMA busy_timeout=5000");
            stmt.execute("PRAGMA foreign_keys=ON");

            // 读取 DDL 文件
            String ddlContent = readSchemaSql();
            String[] statements = ddlContent.split(";");
            int count = 0;
            for (String statement : statements) {
                String trimmed = statement.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                try {
                    stmt.execute(trimmed);
                    count++;
                } catch (Exception e) {
                    // 表已存在等错误，静默跳过
                    log.debug("[嵌入模式] DDL 跳过: {}", e.getMessage());
                }
            }
            log.info("[嵌入模式] DDL 初始化完成，已执行 {} 条语句", count);

        } catch (Exception e) {
            log.error("[嵌入模式] 数据库初始化失败: {}", e.getMessage(), e);
        }
    }

    private static boolean isEmbeddedProfile(String[] args) {
        for (String arg : args) {
            if (arg.contains("spring.profiles.active") && arg.contains("embedded")) {
                return true;
            }
        }
        String profiles = System.getProperty("spring.profiles.active");
        if (profiles == null) {
            profiles = System.getenv("SPRING_PROFILES_ACTIVE");
        }
        return profiles != null && profiles.contains("embedded");
    }

    private static String readSchemaSql() {
        StringBuilder sql = new StringBuilder();
        try (InputStream is = WcsApplication.class.getClassLoader().getResourceAsStream("schema-sqlite.sql")) {
            if (is == null) {
                log.error("[嵌入模式] 找不到 schema-sqlite.sql，请检查 classpath");
                return "";
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (trimmed.isEmpty() || trimmed.startsWith("--")) {
                        continue;
                    }
                    sql.append(line).append("\n");
                }
            }
        } catch (Exception e) {
            log.error("[嵌入模式] 读取 DDL 文件失败: {}", e.getMessage(), e);
        }
        return sql.toString();
    }
}
