package com.warehouse.wcs.plc.s7;

import com.github.xingshuangs.iot.protocol.s7.service.S7PLC;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * S7 读写工具类（核心）
 *
 * 提供：按 deviceCode + 地址 + 类型 的通用读写；以及按"变量名"读写（地址由点表配置决定）。
 * 业务侧绝大多数场景只需要 readVar / writeVar 两个方法。
 */
@Service
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class S7ReadWriteService {

    private static final Logger log = LoggerFactory.getLogger(S7ReadWriteService.class);

    private final S7ConnectionManager connectionManager;
    private final PlcVariableService variableService;

    public S7ReadWriteService(S7ConnectionManager connectionManager, PlcVariableService variableService) {
        this.connectionManager = connectionManager;
        this.variableService = variableService;
    }

    // ==================== 通用读写（按地址） ====================

    /**
     * 读取一个地址的值
     *
     * @param deviceCode 设备编码
     * @param address    PLC 地址，如 DB1.DBX0.0 / DB1.DBD4 / M0.0 / I0.0 / Q0.0
     * @param type       数据类型
     * @param strLength  STRING 类型读取长度（0 或 null 表示按 S7 字符串协议自动解析）
     */
    public Object read(String deviceCode, String address, PlcDataType type, Integer strLength) {
        S7PLC plc = connectionManager.getOrConnect(deviceCode);
        switch (type) {
            case BOOL:   return plc.readBoolean(address);
            case INT:    return plc.readInt16(address);
            case UINT:   return plc.readUInt16(address);
            case DINT:   return plc.readInt32(address);
            case UDINT:  return plc.readUInt32(address);
            case REAL:   return plc.readFloat32(address);
            case LREAL:  return plc.readFloat64(address);
            case BYTE:   return plc.readByte(address);
            case STRING: return (strLength != null && strLength > 0)
                    ? plc.readString(address, strLength) : plc.readString(address);
            default:
                throw new IllegalArgumentException("不支持的数据类型: " + type);
        }
    }

    /**
     * 写入一个地址的值
     *
     * @param rawValue 原始值（可为 String / Number / Boolean，按类型自动转换）
     */
    public void write(String deviceCode, String address, PlcDataType type, Object rawValue) {
        S7PLC plc = connectionManager.getOrConnect(deviceCode);
        switch (type) {
            case BOOL:   plc.writeBoolean(address, toBool(rawValue)); break;
            case INT:    plc.writeInt16(address, toShort(rawValue)); break;
            case UINT:   plc.writeUInt16(address, toInt(rawValue)); break;
            case DINT:   plc.writeInt32(address, toInt(rawValue)); break;
            case UDINT:  plc.writeUInt32(address, toLong(rawValue)); break;
            case REAL:   plc.writeFloat32(address, toFloat(rawValue)); break;
            case LREAL:  plc.writeFloat64(address, toDouble(rawValue)); break;
            case BYTE:   plc.writeByte(address, toByte(rawValue)); break;
            case STRING: plc.writeString(address, rawValue == null ? "" : rawValue.toString()); break;
            default:
                throw new IllegalArgumentException("不支持的数据类型: " + type);
        }
    }

    // ==================== 按变量名读写（推荐） ====================

    /** 按变量名读取（地址/类型取自点表配置） */
    public Object readVar(String deviceCode, String varName) {
        PlcVariableEntity v = variableService.getByVarName(deviceCode, varName);
        if (v == null) {
            throw new IllegalArgumentException("PLC 变量不存在: " + deviceCode + "/" + varName);
        }
        PlcDataType type = PlcDataType.of(v.getDataType());
        Integer len = "STRING".equalsIgnoreCase(v.getDataType()) ? v.getStrLength() : null;
        return read(deviceCode, v.getVarAddress(), type, len);
    }

    /** 按变量名写入（地址/类型取自点表配置） */
    public void writeVar(String deviceCode, String varName, Object rawValue) {
        PlcVariableEntity v = variableService.getByVarName(deviceCode, varName);
        if (v == null) {
            throw new IllegalArgumentException("PLC 变量不存在: " + deviceCode + "/" + varName);
        }
        PlcDataType type = PlcDataType.of(v.getDataType());
        write(deviceCode, v.getVarAddress(), type, rawValue);
    }

    // ==================== 批量读（轮询引擎使用，按类型分组一次请求） ====================

    /**
     * 批量读取同一设备下的多个变量。
     *
     * 将变量按数据类型分组，对每种类型调用 iot-communication 的多地址读取重载
     * （如 readBoolean(String...)），从而把 N 次独立请求压缩为「类型数」次请求，
     * 大幅降低轮询引擎对 PLC 的访问压力。STRING / BYTE 无多地址重载，退化为逐个读取。
     *
     * @return varName → 读到的原始值
     */
    public Map<String, Object> readVarsBatch(String deviceCode, List<PlcVariableEntity> vars) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (vars == null || vars.isEmpty()) {
            return result;
        }
        S7PLC plc = connectionManager.getOrConnect(deviceCode);

        Map<PlcDataType, List<PlcVariableEntity>> byType = new LinkedHashMap<>();
        for (PlcVariableEntity v : vars) {
            PlcDataType t = PlcDataType.of(v.getDataType());
            byType.computeIfAbsent(t, k -> new ArrayList<>()).add(v);
        }

        for (Map.Entry<PlcDataType, List<PlcVariableEntity>> e : byType.entrySet()) {
            PlcDataType type = e.getKey();
            List<PlcVariableEntity> group = e.getValue();
            String[] addrs = group.stream().map(PlcVariableEntity::getVarAddress).toArray(String[]::new);
            switch (type) {
                case BOOL: {
                    List<Boolean> vals = plc.readBoolean(addrs);
                    for (int i = 0; i < group.size(); i++) result.put(group.get(i).getVarName(), vals.get(i));
                    break;
                }
                case INT: {
                    List<Short> vals = plc.readInt16(addrs);
                    for (int i = 0; i < group.size(); i++) result.put(group.get(i).getVarName(), vals.get(i));
                    break;
                }
                case UINT: {
                    List<Integer> vals = plc.readUInt16(addrs);
                    for (int i = 0; i < group.size(); i++) result.put(group.get(i).getVarName(), vals.get(i));
                    break;
                }
                case DINT: {
                    List<Integer> vals = plc.readInt32(addrs);
                    for (int i = 0; i < group.size(); i++) result.put(group.get(i).getVarName(), vals.get(i));
                    break;
                }
                case UDINT: {
                    List<Long> vals = plc.readUInt32(addrs);
                    for (int i = 0; i < group.size(); i++) result.put(group.get(i).getVarName(), vals.get(i));
                    break;
                }
                case REAL: {
                    List<Float> vals = plc.readFloat32(addrs);
                    for (int i = 0; i < group.size(); i++) result.put(group.get(i).getVarName(), vals.get(i));
                    break;
                }
                case LREAL: {
                    List<Double> vals = plc.readFloat64(addrs);
                    for (int i = 0; i < group.size(); i++) result.put(group.get(i).getVarName(), vals.get(i));
                    break;
                }
                case BYTE:
                    for (PlcVariableEntity v : group) {
                        result.put(v.getVarName(), plc.readByte(v.getVarAddress()));
                    }
                    break;
                case STRING:
                    for (PlcVariableEntity v : group) {
                        Integer len = v.getStrLength();
                        result.put(v.getVarName(), (len != null && len > 0)
                                ? plc.readString(v.getVarAddress(), len) : plc.readString(v.getVarAddress()));
                    }
                    break;
                default:
                    throw new IllegalArgumentException("不支持的数据类型: " + type);
            }
        }
        return result;
    }

    // ==================== 类型转换 ====================

    private boolean toBool(Object v) {
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Number) return ((Number) v).intValue() != 0;
        String s = String.valueOf(v).trim();
        // 注意：Boolean.parseBoolean("1") 返回 false，"1"/"0" 必须显式映射（与 Modbus/Sim/Router 实现口径一致）
        if ("1".equals(s) || "true".equalsIgnoreCase(s)) return true;
        if ("0".equals(s) || "false".equalsIgnoreCase(s)) return false;
        return Boolean.parseBoolean(s);
    }

    private short toShort(Object v) {
        if (v instanceof Number) return ((Number) v).shortValue();
        return Short.parseShort(String.valueOf(v).trim());
    }

    private int toInt(Object v) {
        if (v instanceof Number) return ((Number) v).intValue();
        return Integer.parseInt(String.valueOf(v).trim());
    }

    private long toLong(Object v) {
        if (v instanceof Number) return ((Number) v).longValue();
        return Long.parseLong(String.valueOf(v).trim());
    }

    private float toFloat(Object v) {
        if (v instanceof Number) return ((Number) v).floatValue();
        return Float.parseFloat(String.valueOf(v).trim());
    }

    private double toDouble(Object v) {
        if (v instanceof Number) return ((Number) v).doubleValue();
        return Double.parseDouble(String.valueOf(v).trim());
    }

    private byte toByte(Object v) {
        if (v instanceof Number) return ((Number) v).byteValue();
        return (byte) Integer.parseInt(String.valueOf(v).trim());
    }
}
