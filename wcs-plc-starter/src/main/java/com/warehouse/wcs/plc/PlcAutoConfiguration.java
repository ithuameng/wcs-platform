package com.warehouse.wcs.plc;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * PLC 通讯模块自动配置。
 * <p>引入 wcs-plc-starter 依赖即自动注册 S7/Modbus 驱动、轮询引擎、规则引擎及各 PLC 服务
 * （com.warehouse.wcs.plc 包下全部组件），并自动扫描本模块自带的 MyBatis Mapper
 * （com.warehouse.wcs.plc.mapper），宿主应用无需额外配置。
 * <p>若宿主应用已对 com.warehouse.wcs 做包扫描，Spring 会自动去重，不会重复注册。
 */
@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackageClasses = PlcAutoConfiguration.class)
@MapperScan("com.warehouse.wcs.plc.mapper")
public class PlcAutoConfiguration {
}
