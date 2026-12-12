package com.warehouse.wcs.kernel.port;

/**
 * AGV 车队品类解析端口：编排器按 robotId 推导车辆品类，不依赖车队配置实体。
 */
public interface AgvClassResolver {

    String classOfAgv(String robotId);
}
