package com.warehouse.wcs.plc;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.ComponentScan;

/**
 * PLC 通讯模块自动配置。
 * <p>引入 wcs-plc-starter 依赖即自动注册 S7/Modbus 驱动、轮询引擎、规则引擎及各 PLC 服务
 * （com.warehouse.wcs.plc 包下全部组件），并自动扫描本模块自带的 MyBatis Mapper
 * （com.warehouse.wcs.plc.mapper），宿主应用无需额外配置。
 * <p>宿主若已对 com.warehouse.wcs 做包扫描，Spring 会自动去重，不会重复注册。
 * <p>关闭方式：{@code wcs.plc.enabled=false}——不加载任何 PLC Bean，不轮询、不连接、不暴露接口。
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", matchIfMissing = false)
@ComponentScan(basePackageClasses = PlcAutoConfiguration.class)
@MapperScan("com.warehouse.wcs.plc.mapper")
public class PlcAutoConfiguration {
}
