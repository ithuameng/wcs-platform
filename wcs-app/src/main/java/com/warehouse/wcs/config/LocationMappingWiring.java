package com.warehouse.wcs.config;

import com.warehouse.wcs.service.orchestration.StepBuilder;
import com.warehouse.wcs.spi.LocationCodeMappingProvider;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;

/**
 * 把编码映射 SPI 装配进静态编排工具类 StepBuilder。
 *
 * 与 RobotTagWiring 同一模式：编排策略是静态工具，无法直接注入 Spring Bean；
 * 组合根在启动时把可选 Provider 塞进去。宿主未注册任何实现时保持 null，
 * StepBuilder 的 toRcsCode 直接返回原值（未配置映射的项目行为不变）。
 */
@Configuration
public class LocationMappingWiring {

    private final ObjectProvider<LocationCodeMappingProvider> provider;

    public LocationMappingWiring(ObjectProvider<LocationCodeMappingProvider> provider) {
        this.provider = provider;
    }

    @PostConstruct
    public void wire() {
        LocationCodeMappingProvider mappingProvider = provider.getIfAvailable();
        if (mappingProvider != null) {
            StepBuilder.setLocationCodeMappingProvider(mappingProvider);
        }
    }
}
