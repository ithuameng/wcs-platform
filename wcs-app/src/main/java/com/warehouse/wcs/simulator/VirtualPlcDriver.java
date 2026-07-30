package com.warehouse.wcs.simulator;

import com.warehouse.wcs.plc.core.PlcDriver;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 虚拟 PLC 驱动：仿真环境中模拟 PLC 设备 IO 信号。
 * <p>
 * 使用 ConcurrentHashMap 存储所有设备寄存器值。
 * 与规则引擎无缝对接，可根据任务状态自动翻转 IO 信号。
 *
 * <h3>用法</h3>
 * <pre>
 *   // 设置设备信号
 *   virtualPlcDriver.setDeviceValue("DEV01", "DB1.DBX0.0", true);
 *   // 读取设备信号
 *   Object val = virtualPlcDriver.read("DEV01", "DB1.DBX0.0", PlcDataType.BOOL, null);
 * </pre>
 */
@Component
@ConditionalOnProperty(prefix = "wcs.simulation", name = "enabled", havingValue = "true")
public class VirtualPlcDriver implements PlcDriver {

    private static final Logger log = LoggerFactory.getLogger(VirtualPlcDriver.class);

    /** 设备内存：deviceCode → (address → value) */
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, Object>> deviceMemory = new ConcurrentHashMap<>();

    public VirtualPlcDriver() {
        log.info("[VirtualPlcDriver] 虚拟PLC驱动已初始化");
    }

    @Override
    public String getProtocol() {
        return "VIRTUAL";
    }

    @Override
    public Object read(String deviceCode, String address, PlcDataType type, Integer strLen) {
        String key = deviceCode + ":" + address;
        ConcurrentHashMap<String, Object> dev = deviceMemory.get(deviceCode);
        if (dev == null) return null;
        return dev.get(address);
    }

    @Override
    public void write(String deviceCode, String address, PlcDataType type, Object rawValue) {
        ConcurrentHashMap<String, Object> dev = deviceMemory.computeIfAbsent(deviceCode, k -> new ConcurrentHashMap<>());
        dev.put(address, rawValue);
        log.debug("[VirtualPlcDriver] write: {}:{} = {}", deviceCode, address, rawValue);
    }

    @Override
    public Map<String, Object> readVarsBatch(String deviceCode, List<PlcVariableEntity> vars) {
        ConcurrentHashMap<String, Object> dev = deviceMemory.get(deviceCode);
        Map<String, Object> result = new HashMap<>();
        if (dev == null) return result;
        for (PlcVariableEntity var : vars) {
            String addr = var.getVarAddress();
            if (addr != null) {
                Object val = dev.get(addr);
                if (val != null) {
                    result.put(addr, val);
                }
            }
        }
        return result;
    }

    // ========== 便捷方法 ==========

    /**
     * 直接设置设备某个地址的值（方便测试/仿真场景编程式控制）。
     */
    public void setDeviceValue(String deviceCode, String address, Object value) {
        write(deviceCode, address, null, value);
    }

    /**
     * 获取设备某个地址的值。
     */
    public Object getDeviceValue(String deviceCode, String address) {
        return read(deviceCode, address, null, null);
    }

    /**
     * 清空所有设备数据。
     */
    public void clearAll() {
        deviceMemory.clear();
        log.info("[VirtualPlcDriver] 所有设备数据已清空");
    }

    /**
     * 获取设备地址数量。
     */
    public int getDeviceValueCount() {
        int count = 0;
        for (ConcurrentHashMap<String, Object> dev : deviceMemory.values()) {
            count += dev.size();
        }
        return count;
    }
}
