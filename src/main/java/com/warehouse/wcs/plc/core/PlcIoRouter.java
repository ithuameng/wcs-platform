package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.entity.PlcDeviceEntity;
import com.warehouse.wcs.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.modbus.ModbusPlcIoService;
import com.warehouse.wcs.plc.s7.S7ReadWriteService;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * PLC I/O 路由（协议无关的门面）
 *
 * 统一 read / write / readVar / writeVar 入口，按设备 protocol 字段路由到
 * S7ReadWriteService（S7）或 ModbusPlcIoService（MODBUS_TCP）。
 * 规则引擎、轮询引擎、写回动作执行器均通过本类访问 PLC，从而一套逻辑同时支持两种协议。
 */
@Service
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcIoRouter {

    private static final Logger log = LoggerFactory.getLogger(PlcIoRouter.class);

    private final S7ReadWriteService s7;
    private final ModbusPlcIoService modbus;
    private final PlcDeviceService deviceService;

    public PlcIoRouter(S7ReadWriteService s7, ModbusPlcIoService modbus, PlcDeviceService deviceService) {
        this.s7 = s7;
        this.modbus = modbus;
        this.deviceService = deviceService;
    }

    private boolean isModbus(String deviceCode) {
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        return dev != null && "MODBUS_TCP".equalsIgnoreCase(dev.getProtocol());
    }

    public Object read(String deviceCode, String address, PlcDataType type, Integer strLength) {
        return isModbus(deviceCode)
                ? modbus.read(deviceCode, address, type, strLength)
                : s7.read(deviceCode, address, type, strLength);
    }

    public void write(String deviceCode, String address, PlcDataType type, Object rawValue) {
        if (isModbus(deviceCode)) {
            modbus.write(deviceCode, address, type, rawValue);
        } else {
            s7.write(deviceCode, address, type, rawValue);
        }
    }

    public Object readVar(String deviceCode, String varName) {
        return isModbus(deviceCode)
                ? modbus.readVar(deviceCode, varName)
                : s7.readVar(deviceCode, varName);
    }

    public void writeVar(String deviceCode, String varName, Object rawValue) {
        if (isModbus(deviceCode)) {
            modbus.writeVar(deviceCode, varName, rawValue);
        } else {
            s7.writeVar(deviceCode, varName, rawValue);
        }
    }

    /**
     * 批量读取同一设备下的多个变量（轮询引擎使用）。
     * 按设备 protocol 路由到 S7（按类型分组多地址读）或 Modbus（逐点读）。
     *
     * @return varName → 读到的原始值
     */
    public Map<String, Object> readVarsBatch(String deviceCode, List<PlcVariableEntity> vars) {
        return isModbus(deviceCode)
                ? modbus.readVarsBatch(deviceCode, vars)
                : s7.readVarsBatch(deviceCode, vars);
    }
}
