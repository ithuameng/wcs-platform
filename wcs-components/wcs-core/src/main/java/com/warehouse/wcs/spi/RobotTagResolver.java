package com.warehouse.wcs.spi;

/**
 * 车辆品类 → RCS robotTag 解析器（S1 品类配置化）。
 *
 * <p>由 {@code VehicleClassRegistry} 在启动时注册到 {@code StepBuilder} 的静态钩子，
 * 取代 StepBuilder 中 LATENT/CARRY 的三元表达式硬编码；未注册或解析不到时
 * StepBuilder 回退存量硬编码行为，保证零配置兼容。</p>
 */
@FunctionalInterface
public interface RobotTagResolver {

    /**
     * 解析车辆品类对应的 RCS robotTag。
     *
     * @param vehicleClass 车辆品类编码，如 LATENT / CARRY / CTU
     * @return robotTag（如 "1"/"2"）；品类未知返回 null（调用方回退存量映射）
     */
    String robotTag(String vehicleClass);
}
