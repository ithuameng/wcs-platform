package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcProductEntity;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcProductService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 驱动注册中心——按协议类型管理所有 PlcDriver 实现。
 *
 * <p>对应 NexIoT 的驱动注册机制：管理平台里所有可用的设备驱动。
 * Spring Boot 启动时自动收集所有 @Component 的 PlcDriver 实现，
 * 按 getProtocol() 返回的协议标识存入 registry map。
 *
 * <p>使用方式：
 * <pre>{@code
 *   PlcDeviceEntity dev = deviceService.getByDeviceCode("PLC-001");
 *   PlcDriver driver = registry.getDriver(dev.getProductCode());
 *   Object value = driver.read("PLC-001", "DB1.DBD0", PlcDataType.REAL, null);
 * }</pre>
 *
 * <p>扩展新协议：只需新增一个 @Component 的 PlcDriver 实现类，
 * 无需修改 DriverRegistry 或 PlcIoRouter。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DriverRegistry {

    private static final Logger log = LoggerFactory.getLogger(DriverRegistry.class);

    /** 协议标识 → 驱动实现 */
    private final Map<String, PlcDriver> driverMap = new LinkedHashMap<>();

    private final PlcDeviceService deviceService;
    private final PlcProductService productService;

    /**
     * Spring 自动注入所有 PlcDriver Bean。
     */
    public DriverRegistry(PlcDeviceService deviceService,
                          PlcProductService productService,
                          List<PlcDriver> drivers) {
        this.deviceService = deviceService;
        this.productService = productService;
        for (PlcDriver driver : drivers) {
            driverMap.put(driver.getProtocol().toUpperCase(), driver);
            log.info("[DriverRegistry] 注册驱动: {} → {}",
                    driver.getProtocol().toUpperCase(), driver.getClass().getSimpleName());
        }
        log.info("[DriverRegistry] 已注册 {} 个驱动: {}", driverMap.size(), driverMap.keySet());
    }

    /**
     * 按协议标识获取驱动。
     */
    public PlcDriver getDriverByProtocol(String protocol) {
        PlcDriver driver = driverMap.get(protocol.toUpperCase());
        if (driver == null) {
            throw new IllegalStateException("未找到协议驱动: " + protocol
                    + "，可用驱动: " + driverMap.keySet());
        }
        return driver;
    }

    /**
     * 按设备编码获取驱动——自动通过 device → product → protocol 链路定位。
     */
    public PlcDriver getDriverByDevice(String deviceCode) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) {
            throw new IllegalArgumentException("设备不存在: " + deviceCode);
        }

        // 优先通过 product_code 查产品 → 获取协议
        if (dev.getProductCode() != null) {
            PlcProductEntity product = productService.getByProductCode(dev.getProductCode());
            if (product != null) {
                return getDriverByProtocol(product.getProtocol());
            }
        }

        // 降级：直接取设备自身的 protocol 字段
        String protocol = dev.getProtocol() != null ? dev.getProtocol() : "S7";
        return getDriverByProtocol(protocol);
    }

    /**
     * 获取已注册的所有协议标识。
     */
    public Set<String> getRegisteredProtocols() {
        return Collections.unmodifiableSet(driverMap.keySet());
    }
}
