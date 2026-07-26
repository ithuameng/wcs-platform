package com.warehouse.wcs.plc.modbus;

import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.core.PlcDriver;
import com.warehouse.wcs.plc.enums.PlcDataType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Modbus TCP 协议驱动——实现 PlcDriver 接口。
 *
 * <p>将原有 ModbusPlcIoService 的方法适配为统一 Driver 接口，
 * 通过 {@link com.warehouse.wcs.plc.core.DriverRegistry} 注册使用。
 *
 * <p>支持功能码 03（保持寄存器）/ 04（输入寄存器）读，
 * 以及 06（写单寄存器）/ 16（写多寄存器）。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ModbusDriver implements PlcDriver {

    private static final Logger log = LoggerFactory.getLogger(ModbusDriver.class);

    private final ModbusPlcIoService modbusService;

    public ModbusDriver(ModbusPlcIoService modbusService) {
        this.modbusService = modbusService;
    }

    @Override
    public String getProtocol() {
        return "MODBUS_TCP";
    }

    @Override
    public Object read(String deviceCode, String address, PlcDataType type, Integer strLength) {
        try {
            return modbusService.read(deviceCode, address, type, strLength);
        } catch (Exception e) {
            log.error("ModbusDriver 读取失败 device={}, address={}, type={}: {}",
                    deviceCode, address, type, e.getMessage());
            throw new RuntimeException("Modbus读取失败: " + e.getMessage(), e);
        }
    }

    @Override
    public void write(String deviceCode, String address, PlcDataType type, Object rawValue) {
        try {
            modbusService.write(deviceCode, address, type, rawValue);
        } catch (Exception e) {
            log.error("ModbusDriver 写入失败 device={}, address={}, type={}: {}",
                    deviceCode, address, type, e.getMessage());
            throw new RuntimeException("Modbus写入失败: " + e.getMessage(), e);
        }
    }

    @Override
    public Map<String, Object> readVarsBatch(String deviceCode, List<PlcVariableEntity> vars) {
        Map<String, Object> result = new HashMap<>();
        for (PlcVariableEntity v : vars) {
            try {
                Object value = read(deviceCode, v.getVarAddress(),
                        PlcDataType.of(v.getDataType()), v.getStrLength());
                result.put(v.getVarName(), value);
            } catch (Exception e) {
                log.warn("ModbusDriver批量读取失败 varName={}: {}", v.getVarName(), e.getMessage());
                result.put(v.getVarName(), null);
            }
        }
        return result;
    }
}
