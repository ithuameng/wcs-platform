package com.warehouse.wcs.plc.s7.core;

import com.github.xingshuangs.iot.protocol.s7.service.S7PLC;
import com.warehouse.wcs.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.s7.enums.PlcDataType;
import com.warehouse.wcs.plc.s7.service.PlcVariableService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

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

    // ==================== 类型转换 ====================

    private boolean toBool(Object v) {
        if (v instanceof Boolean) return (Boolean) v;
        return Boolean.parseBoolean(String.valueOf(v));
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
