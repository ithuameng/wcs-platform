package com.warehouse.wcs;

import com.warehouse.wcs.ui.GuiMain;
import org.mybatis.spring.annotation.MapperScan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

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
}
