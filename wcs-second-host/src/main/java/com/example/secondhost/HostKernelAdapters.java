package com.example.secondhost;

import com.warehouse.wcs.kernel.port.AgvClassResolver;
import com.warehouse.wcs.kernel.port.AgvFleetProvider;
import com.warehouse.wcs.kernel.port.LocationLockProvider;
import com.warehouse.wcs.kernel.port.VehicleClassStateProvider;
import com.warehouse.wcs.model.LocationLock;
import com.warehouse.wcs.service.config.spi.SceneConfigProvider;
import com.warehouse.wcs.spi.RobotTagResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

/**
 * 宿主自己的适配器 — 演示内核端口由宿主实现、内核不绑定具体存储或设备。
 *
 * <p>{@link RobotTagResolver} 是 @ConditionalOnMissingBean 的默认 SPI：宿主声明后即覆盖
 * Starter 的默认实现，无需排除自动配置。其余端口同样由宿主注册，内核只按接口注入。</p>
 */
@Configuration(proxyBeanMethods = false)
public class HostKernelAdapters {

    /** 覆盖内核默认 SPI：宿主自定义车辆标签 */
    @Bean
    public RobotTagResolver hostRobotTagResolver() {
        return vehicleClass -> "HOST_" + vehicleClass;
    }

    @Bean
    public AgvFleetProvider hostAgvFleetProvider() {
        return Map::of;
    }

    @Bean
    public VehicleClassStateProvider hostVehicleClassStateProvider() {
        return vehicleClass -> true;
    }

    @Bean
    public AgvClassResolver hostAgvClassResolver() {
        return robotId -> "CARRY";
    }

    /** 无场景配置时内核使用内置流向规则默认值 */
    @Bean
    public SceneConfigProvider hostSceneConfigProvider() {
        return () -> null;
    }

    @Bean
    public LocationLockProvider hostLocationLockProvider() {
        return new LocationLockProvider() {
            @Override
            public boolean hasLock(String locationCode) {
                return false;
            }

            @Override
            public String summary(String locationCode) {
                return null;
            }

            @Override
            public List<LocationLock> listByLocation(String locationCode) {
                return List.of();
            }
        };
    }
}
