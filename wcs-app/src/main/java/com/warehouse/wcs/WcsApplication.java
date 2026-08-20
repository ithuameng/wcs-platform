package com.warehouse.wcs;

import com.warehouse.wcs.annotation.EnableWcs;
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
 *   2. MySQL + MyBatis-Plus 持久化库位数据
 *
 * 启动方式：
 *   mvn spring-boot:run
 *   或
 *   java -jar agv-wcs-3.0.0.jar
 */
@SpringBootApplication
@MapperScan("com.warehouse.wcs.mapper")
@EnableScheduling
@EnableWcs
public class WcsApplication {

    private static final Logger log = LoggerFactory.getLogger(WcsApplication.class);

    public static void main(String[] args) {
        // 启动 Spring Boot REST API，配合 wcs-desktop 前端
        SpringApplication.run(WcsApplication.class, args);
        log.info("============================================");
        log.info("  AGV WCS 调度系统 v3.0 (Spring Boot)");
        log.info("  后端 API: http://localhost:12000");
        log.info("  前端界面: cd wcs-desktop && npm run dev");
        log.info("  Actuator: http://localhost:12000/actuator");
        log.info("============================================");
    }
}
