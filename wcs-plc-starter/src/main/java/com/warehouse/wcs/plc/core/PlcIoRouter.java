package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcVariableEntity;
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
     *
     * <p>读出后应用点表级变换：byteOrder 字序重排 + scale/offset 工程量换算，
     * 返回值为<b>工程值</b>（未配置则等于原始值）。
     */
    public Object readVar(String deviceCode, String varName) {
        PlcVariableEntity v = variableService.getByVarName(deviceCode, varName);
        if (v == null) {
            throw new IllegalArgumentException("该设备下无此变量: " + deviceCode + "." + varName);
        }
        PlcDriver driver = driverRegistry.getDriverByDevice(deviceCode);
        Object raw = driver.read(deviceCode, v.getVarAddress(),
                PlcDataType.of(v.getDataType()), v.getStrLength());
        return PlcValueTransformer.transform(raw, v, PlcDataType.of(v.getDataType()));
    }

    /**
     * 按变量名写入。
     *
     * <p>若变量开启了 {@code writeVerify}，写入后回读比对；
     * 不一致则抛出 IllegalStateException，使调用方（控制器/规则引擎）感知写入未生效。
     * 注意：MODBUS_IO 设备的 read 返回离散输入（只读），与写入的线圈并非同一地址空间，
     * 回读校验无意义，故对该协议跳过。
     */
    public void writeVar(String deviceCode, String varName, Object value) {
        PlcVariableEntity v = variableService.getByVarName(deviceCode, varName);
        if (v == null) {
            throw new IllegalArgumentException("该设备下无此变量: " + deviceCode + "." + varName);
        }
        // 写入方向安全校验：READ(只读) 变量禁止写入，防止误写现场只读点位
        if (!isWritable(v.getReadWrite())) {
            throw new IllegalStateException(String.format(
                    "禁止写入只读变量 device=%s var=%s 方向=%s（可在变量点表改为 WRITE/READ_WRITE）",
                    deviceCode, varName, v.getReadWrite()));
        }
        PlcDriver driver = driverRegistry.getDriverByDevice(deviceCode);
        PlcDataType type = PlcDataType.of(v.getDataType());
        // 写入前把工程值逆变换回设备原始值（字序变换自逆、线性换算取逆），与读取对称
        Object rawToWrite = PlcValueTransformer.reverse(value, v, type);
        driver.write(deviceCode, v.getVarAddress(), type, rawToWrite);

        if (Boolean.TRUE.equals(v.getWriteVerify()) && isWritable(v.getReadWrite())
                && !"MODBUS_IO".equalsIgnoreCase(driver.getProtocol())) {
            // 回读拿到的是原始值，与实际下发的原始值比对
            Object actual = driver.read(deviceCode, v.getVarAddress(), type, v.getStrLength());
            if (!canonicalEquals(type, rawToWrite, actual)) {
                throw new IllegalStateException(String.format(
                        "写后回读校验失败 device=%s var=%s 地址=%s 写入=%s 回读=%s",
                        deviceCode, varName, v.getVarAddress(), rawToWrite, actual));
            }
            log.info("写后回读校验通过 device={} var={}", deviceCode, varName);
        }
    }

    /** 变量是否可写 */
    private boolean isWritable(String rw) {
        return "WRITE".equalsIgnoreCase(rw) || "READ_WRITE".equalsIgnoreCase(rw);
    }

    /**
     * 按数据类型把写入值与回读值归一到可比较形式后比对。
     * BOOL 按布尔比较；STRING 按字符串(去空白)比较；其余按数值(容差 1e-6)比较。
     */
    private boolean canonicalEquals(PlcDataType type, Object input, Object actual) {
        if (input == null && actual == null) return true;
        if (input == null || actual == null) return false;
        if (type == PlcDataType.BOOL) {
            return toBool(input) == toBool(actual);
        }
        if (type == PlcDataType.STRING) {
            return String.valueOf(input).trim().equals(String.valueOf(actual).trim());
        }
        try {
            double a = toNumber(input).doubleValue();
            double b = toNumber(actual).doubleValue();
            return Math.abs(a - b) < 1e-6;
        } catch (Exception e) {
            return String.valueOf(input).equals(String.valueOf(actual));
        }
    }

    private boolean toBool(Object o) {
        if (o instanceof Boolean) return (Boolean) o;
        if (o instanceof Number) return ((Number) o).intValue() != 0;
        if (o instanceof String) {
            String s = ((String) o).trim().toLowerCase();
            return s.equals("true") || s.equals("1") || s.equals("on");
        }
        return false;
    }

    private Number toNumber(Object o) {
        if (o instanceof Number) return (Number) o;
        if (o instanceof Boolean) return (Boolean) o ? 1 : 0;
        if (o instanceof String) return Double.parseDouble(((String) o).trim());
        throw new IllegalArgumentException("无法转为数值: " + o);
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
     *
     * <p>读出后逐变量应用字序重排与工程量换算，返回值为<b>工程值</b>。
     */
    public Map<String, Object> readVarsBatch(String deviceCode, List<PlcVariableEntity> vars) {
        PlcDriver driver = driverRegistry.getDriverByDevice(deviceCode);
        Map<String, Object> raw = driver.readVarsBatch(deviceCode, vars);
        Map<String, Object> result = new java.util.LinkedHashMap<>(raw.size());
        for (PlcVariableEntity v : vars) {
            Object value = raw.get(v.getVarName());
            result.put(v.getVarName(), PlcValueTransformer.transform(
                    value, v, PlcDataType.of(v.getDataType())));
        }
        return result;
    }

    /**
     * 按设备编码获取对应的驱动。
     */
    public PlcDriver getDriver(String deviceCode) {
        return driverRegistry.getDriverByDevice(deviceCode);
    }
}
