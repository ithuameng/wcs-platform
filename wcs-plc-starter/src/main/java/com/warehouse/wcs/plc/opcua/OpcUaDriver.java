package com.warehouse.wcs.plc.opcua;

import com.warehouse.wcs.plc.core.PlcDriver;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * OPC UA 协议驱动——实现 PlcDriver 接口，由 DriverRegistry 自动注册。
 *
 * <p>协议标识 OPC_UA，对应 t_plc_product.protocol。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OpcUaDriver implements PlcDriver {

    private static final Logger log = LoggerFactory.getLogger(OpcUaDriver.class);

    private final OpcUaReadWriteService opcuaService;

    public OpcUaDriver(OpcUaReadWriteService opcuaService) {
        this.opcuaService = opcuaService;
    }

    @Override
    public String getProtocol() {
        return "OPC_UA";
    }

    @Override
    public Object read(String deviceCode, String address, PlcDataType type, Integer strLength) {
        try {
            return opcuaService.read(deviceCode, address, type, strLength);
        } catch (Exception e) {
            log.error("OpcUaDriver 读取失败 device={}, address={}: {}", deviceCode, address, e.getMessage());
            throw new RuntimeException("OPC UA读取失败: " + e.getMessage(), e);
        }
    }

    @Override
    public void write(String deviceCode, String address, PlcDataType type, Object rawValue) {
        try {
            opcuaService.write(deviceCode, address, type, rawValue);
        } catch (Exception e) {
            log.error("OpcUaDriver 写入失败 device={}, address={}: {}", deviceCode, address, e.getMessage());
            throw new RuntimeException("OPC UA写入失败: " + e.getMessage(), e);
        }
    }

    @Override
    public Map<String, Object> readVarsBatch(String deviceCode, java.util.List<PlcVariableEntity> vars) {
        return opcuaService.readVarsBatch(deviceCode, vars);
    }
}
