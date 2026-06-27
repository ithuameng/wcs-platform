package com.warehouse.simulator;

import com.warehouse.simulator.ui.GuiMain;
import javafx.application.Application;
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
 *   --nogui  纯后端模式（不启动 JavaFX 窗口），仅提供 REST API
 */
@SpringBootApplication
@MapperScan("com.warehouse.simulator.mapper")
@EnableScheduling
public class AgvSimulatorApplication {

    private static final Logger log = LoggerFactory.getLogger(AgvSimulatorApplication.class);

    public static void main(String[] args) {
        // 判断是否启动 GUI
        boolean guiMode = true;
        for (String arg : args) {
            if ("--nogui".equalsIgnoreCase(arg)) {
                guiMode = false;
                break;
            }
        }

        if (guiMode) {
            // GUI 模式：后台启动 Spring Boot，主线程立即启动 JavaFX（显示 Splash）
            new Thread(() -> {
                SpringApplication.run(AgvSimulatorApplication.class, args);
            }, "spring-boot-loader").start();

            // 启动 JavaFX（Application.launch 会阻塞直到窗口关闭）
            Application.launch(GuiMain.class, args);
        } else {
            // 纯后端模式：仅启动 Spring Boot REST API
            SpringApplication.run(AgvSimulatorApplication.class, args);
            log.info("============================================");
            log.info("  AGV WCS 调度系统 v3.0 (Spring Boot)");
            log.info("  模式: 纯后端 REST API");
            log.info("  Actuator: http://localhost:12000/actuator");
            log.info("============================================");
        }
    }
}
