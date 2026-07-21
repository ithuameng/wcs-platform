package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.modbus.ModbusConnectionManager;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 协议无关的 IO 路由层（产品化重构版）。
 *
 * <p>对外暴露统一接口 readVar / writeVar / read / write，
 * 内部通过 {@link DriverRegistry} 按设备所属产品协议自动路由到对应的 PlcDriver。
 *
 * <p>相比旧版硬编码 if-else (S7 vs Modbus)：
 *   - 零分支：新增协议只需新增 PlcDriver 实现，无需改本类
 *   - 统一：S7、Modbus、Modbus IO 走同一路由入口
 *
 * @see DriverRegistry
 * @see com.warehouse.wcs.plc.s7.S7Driver
 * @see com.warehouse.wcs.plc.modbus.ModbusDriver
 * @see com.warehouse.wcs.plc.modbus.IoModuleDriver
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcIoRouter {

    private static final Logger log = LoggerFactory.getLogger(PlcIoRouter.class);

    private final DriverRegistry driverRegistry;
    private final PlcVariableService variableService;
    @SuppressWarnings("unused")
    private final ModbusConnectionManager modbusConnectionManager;

    public PlcIoRouter(DriverRegistry driverRegistry,
                       PlcVariableService variableService,
                       ModbusConnectionManager modbusConnectionManager) {
        this.driverRegistry = driverRegistry;
        this.variableService = variableService;
        this.modbusConnectionManager = modbusConnectionManager;
        log.info("[PlcIoRouter] 初始化完成，已注册驱动: {}",
                driverRegistry.getRegisteredProtocols());
    }

    /**
     * 按变量名读取（走设备→产品→协议链路）。
     */
    public Object readVar(String deviceCode, String varName) {
        PlcVariableEntity v = variableService.getByVarName(deviceCode, varName);
        if (v == null) {
            throw new IllegalArgumentException("该设备下无此变量: " + deviceCode + "." + varName);
        }
        PlcDriver driver = driverRegistry.getDriverByDevice(deviceCode);
        return driver.read(deviceCode, v.getVarAddress(),
                PlcDataType.of(v.getDataType()), v.getStrLength());
    }

    /**
     * 按变量名写入。
     */
    public void writeVar(String deviceCode, String varName, Object value) {
        PlcVariableEntity v = variableService.getByVarName(deviceCode, varName);
        if (v == null) {
            throw new IllegalArgumentException("该设备下无此变量: " + deviceCode + "." + varName);
        }
        PlcDriver driver = driverRegistry.getDriverByDevice(deviceCode);
        driver.write(deviceCode, v.getVarAddress(),
                PlcDataType.of(v.getDataType()), value);
    }

    /**
     * 按地址读取。
     */
    public Object read(String deviceCode, String address, PlcDataType type, Integer length) {
        PlcDriver driver = driverRegistry.getDriverByDevice(deviceCode);
        return driver.read(deviceCode, address, type, length);
    }

    /**
     * 按地址写入。
     */
    public void write(String deviceCode, String address, PlcDataType type, Object value) {
        PlcDriver driver = driverRegistry.getDriverByDevice(deviceCode);
        driver.write(deviceCode, address, type, value);
    }

    /**
     * 批量读取设备变量（轮询引擎调用）。
     */
    public Map<String, Object> readVarsBatch(String deviceCode, List<PlcVariableEntity> vars) {
        PlcDriver driver = driverRegistry.getDriverByDevice(deviceCode);
        return driver.readVarsBatch(deviceCode, vars);
    }

    /**
     * 按设备编码获取对应的驱动。
     */
    public PlcDriver getDriver(String deviceCode) {
        return driverRegistry.getDriverByDevice(deviceCode);
    }
}
