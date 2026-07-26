package com.warehouse.wcs.plc.s7;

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
 * Siemens S7 协议驱动——实现 PlcDriver 接口。
 *
 * <p>将原有 S7ReadWriteService 的方法适配为统一 Driver 接口，
 * 通过 {@link com.warehouse.wcs.plc.core.DriverRegistry} 注册使用。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class S7Driver implements PlcDriver {

    private static final Logger log = LoggerFactory.getLogger(S7Driver.class);

    private final S7ReadWriteService s7Service;

    public S7Driver(S7ReadWriteService s7Service) {
        this.s7Service = s7Service;
    }

    @Override
    public String getProtocol() {
        return "S7";
    }

    @Override
    public Object read(String deviceCode, String address, PlcDataType type, Integer strLength) {
        try {
            return s7Service.read(deviceCode, address, type, strLength);
        } catch (Exception e) {
            log.error("S7Driver 读取失败 device={}, address={}, type={}: {}",
                    deviceCode, address, type, e.getMessage());
            throw new RuntimeException("S7读取失败: " + e.getMessage(), e);
        }
    }

    @Override
    public void write(String deviceCode, String address, PlcDataType type, Object rawValue) {
        try {
            s7Service.write(deviceCode, address, type, rawValue);
        } catch (Exception e) {
            log.error("S7Driver 写入失败 device={}, address={}, type={}: {}",
                    deviceCode, address, type, e.getMessage());
            throw new RuntimeException("S7写入失败: " + e.getMessage(), e);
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
                log.warn("S7Driver批量读取失败 varName={}: {}", v.getVarName(), e.getMessage());
                result.put(v.getVarName(), null);
            }
        }
        return result;
    }
}
