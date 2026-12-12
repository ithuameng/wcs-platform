package com.warehouse.wcs.service.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

/**
 * 启动时把 t_direction 字典灌入 DirectionRegistry。
 *
 * <p>数据库未升级或表不存在时静默保留内置方向兜底，不影响旧库启动。</p>
 */
@Component
public class DirectionRegistryBootstrap {

    private static final Logger log = LoggerFactory.getLogger(DirectionRegistryBootstrap.class);

    private final DirectionService directionService;

    public DirectionRegistryBootstrap(DirectionService directionService) {
        this.directionService = directionService;
    }

    @PostConstruct
    public void load() {
        try {
            directionService.reloadRegistry();
        } catch (Exception e) {
            log.warn("[方向注册表] 数据库加载失败，使用内置方向兜底: {}", e.getMessage());
        }
    }
}
