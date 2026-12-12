package com.warehouse.wcs.kernel.port;

/**
 * 车辆品类启用状态端口。
 */
public interface VehicleClassStateProvider {

    boolean isEnabled(String vehicleClass);
}
