package com.warehouse.wcs.config;

import com.warehouse.wcs.service.orchestration.StepBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;

/**
 * S1 品类配置化装配：把 {@link VehicleClassRegistry} 注册为 StepBuilder 的
 * robotTag 解析器（RobotTagResolver SPI）。
 *
 * <p>放在组合根的原因：wcs-robot-task-queue 与 wcs-rule-engine 互不依赖，
 * 跨模块装配只能在 wcs-app 完成。</p>
 */
@Configuration
public class RobotTagWiring {

    private static final Logger log = LoggerFactory.getLogger(RobotTagWiring.class);

    private final VehicleClassRegistry registry;

    public RobotTagWiring(VehicleClassRegistry registry) {
        this.registry = registry;
    }

    @PostConstruct
    public void wire() {
        StepBuilder.setRobotTagResolver(registry::robotTag);
        log.info("StepBuilder robotTag 解析器已接入 VehicleClassRegistry（S1 品类配置化）");
    }
}
