package com.warehouse.wcs.plc.opcua;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import org.eclipse.milo.opcua.sdk.client.OpcUaClient;
import org.eclipse.milo.opcua.stack.core.types.builtin.DataValue;
import org.eclipse.milo.opcua.stack.core.types.builtin.NodeId;
import org.eclipse.milo.opcua.stack.core.types.builtin.Variant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OPC UA 读写服务。
 *
 * <p>点表 varAddress 即为 OPC UA NodeId 字符串，支持两种格式：
 * <ul>
 *   <li>标准 NodeId: {@code ns=2;s=Channel1.Device1.Tag1} 或 {@code ns=2;i=12345}</li>
 *   <li>裸字符串: {@code Channel1.Tag1} —— 自动按 {@code ns=2;s=...} 包装（namespace 可在设备 remark 里配 ns= 覆盖）</li>
 * </ul>
 *
 * <p>返回与 PlcDataType 对应的原始 Java 类型，值变换（scale/offset/byteOrder）由 PlcIoRouter 负责。
 */
@Service
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OpcUaReadWriteService {

    private static final Logger log = LoggerFactory.getLogger(OpcUaReadWriteService.class);

    private final OpcUaConnectionManager connectionManager;
    private final PlcDeviceService deviceService;

    public OpcUaReadWriteService(OpcUaConnectionManager connectionManager, PlcDeviceService deviceService) {
        this.connectionManager = connectionManager;
        this.deviceService = deviceService;
    }

    /** 单点读取 */
    public Object read(String deviceCode, String address, PlcDataType type, Integer strLength) {
        OpcUaClient client = connectionManager.getOrConnect(deviceCode);
        try {
            NodeId nodeId = parseNodeId(deviceCode, address);
            DataValue dv = client.readValue(0.0,
                    org.eclipse.milo.opcua.stack.core.types.enumerated.TimestampsToReturn.Both, nodeId).get();
            if (dv == null || dv.getValue() == null || dv.getValue().isNull()) return null;
            return toJavaType(dv.getValue().getValue(), type);
        } catch (Exception e) {
            log.error("OPC UA 读取失败 device={}, node={}, type={}: {}", deviceCode, address, type, e.getMessage());
            throw new RuntimeException("OPC UA读取失败: " + e.getMessage(), e);
        }
    }

    /** 单点写入 */
    public void write(String deviceCode, String address, PlcDataType type, Object rawValue) {
        OpcUaClient client = connectionManager.getOrConnect(deviceCode);
        try {
            NodeId nodeId = parseNodeId(deviceCode, address);
            Object value = toVariantValue(rawValue, type);
            client.writeValue(nodeId, new DataValue(new Variant(value))).get();
        } catch (Exception e) {
            log.error("OPC UA 写入失败 device={}, node={}, type={}: {}", deviceCode, address, type, e.getMessage());
            throw new RuntimeException("OPC UA写入失败: " + e.getMessage(), e);
        }
    }

    /** 批量读取——逐点读（OPC UA 服务端可批量读，但为保持与 S7/Modbus Driver 层一致的简化实现，先逐点） */
    public Map<String, Object> readVarsBatch(String deviceCode, List<PlcVariableEntity> vars) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (PlcVariableEntity v : vars) {
            try {
                result.put(v.getVarName(), read(deviceCode, v.getVarAddress(),
                        PlcDataType.of(v.getDataType()), v.getStrLength()));
            } catch (Exception e) {
                log.warn("OPC UA 批量读取失败 var={}: {}", v.getVarName(), e.getMessage());
                result.put(v.getVarName(), null);
            }
        }
        return result;
    }

    // ==================== NodeId 解析 ====================

    private NodeId parseNodeId(String deviceCode, String address) {
        if (address == null || address.isBlank()) throw new IllegalArgumentException("OPC UA 节点地址不能为空");
        String a = address.trim();
        if (a.startsWith("ns=") || a.startsWith("i=") || a.startsWith("s=") || a.startsWith("g=") || a.startsWith("b=")) {
            NodeId id = NodeId.parse(a);
            if (id == null) throw new IllegalArgumentException("OPC UA 节点地址格式错误: " + a);
            return id;
        }
        // 裸字符串 → ns=2;s=xxx（namespace 可从设备 remark 的 ns= 覆盖）
        int ns = 2;
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev != null && dev.getRemark() != null) {
            String nsRaw = OpcUaConnectionManager.remarkValue(dev.getRemark(), "ns");
            if (nsRaw != null) {
                try { ns = Integer.parseInt(nsRaw); } catch (NumberFormatException ignored) {}
            }
        }
        return new NodeId(ns, a);
    }

    // ==================== 类型转换 ====================

    /** Milo Variant 里的值 → PlcDataType 对应的 Java 原始类型 */
    private Object toJavaType(Object raw, PlcDataType type) {
        if (raw == null) return null;
        switch (type) {
            case BOOL:
                return raw instanceof Boolean ? raw : toBool(String.valueOf(raw));
            case INT:
                return raw instanceof Number ? ((Number) raw).shortValue() : Short.parseShort(String.valueOf(raw).trim());
            case UINT:
                return raw instanceof Number ? ((Number) raw).intValue() & 0xFFFF : Integer.parseInt(String.valueOf(raw).trim());
            case DINT:
                return raw instanceof Number ? ((Number) raw).intValue() : Integer.parseInt(String.valueOf(raw).trim());
            case UDINT:
                return raw instanceof Number ? ((Number) raw).longValue() & 0xFFFFFFFFL : Long.parseLong(String.valueOf(raw).trim());
            case REAL:
                return raw instanceof Number ? ((Number) raw).floatValue() : Float.parseFloat(String.valueOf(raw).trim());
            case LREAL:
                return raw instanceof Number ? ((Number) raw).doubleValue() : Double.parseDouble(String.valueOf(raw).trim());
            case BYTE:
                return raw instanceof Number ? ((Number) raw).byteValue() : Byte.parseByte(String.valueOf(raw).trim());
            case STRING:
                return String.valueOf(raw);
            default:
                return raw;
        }
    }

    /** 写入值 → Milo Variant 接受的类型 */
    private Object toVariantValue(Object rawValue, PlcDataType type) {
        switch (type) {
            case BOOL: return toBool(String.valueOf(rawValue));
            case INT: return toShort(rawValue);
            case UINT: return org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.UInteger.valueOf(toInt(rawValue));
            case DINT: return toInt(rawValue);
            case UDINT: return org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.ULong.valueOf(toLong(rawValue));
            case REAL: return toFloat(rawValue);
            case LREAL: return toDouble(rawValue);
            case BYTE: return toByte(rawValue);
            case STRING: return String.valueOf(rawValue);
            default: return rawValue;
        }
    }

    private static boolean toBool(String s) {
        String v = s == null ? "" : s.trim();
        return "1".equals(v) || "true".equalsIgnoreCase(v);
    }
    private static short toShort(Object v) {
        if (v instanceof Number) return ((Number) v).shortValue();
        try { return Short.parseShort(String.valueOf(v).trim()); }
        catch (NumberFormatException e) { return (short) toInt(v); }
    }
    private static int toInt(Object v) {
        return v instanceof Number ? ((Number) v).intValue() : Integer.parseInt(String.valueOf(v).trim());
    }
    private static long toLong(Object v) {
        return v instanceof Number ? ((Number) v).longValue() : Long.parseLong(String.valueOf(v).trim());
    }
    private static float toFloat(Object v) {
        return v instanceof Number ? ((Number) v).floatValue() : Float.parseFloat(String.valueOf(v).trim());
    }
    private static double toDouble(Object v) {
        return v instanceof Number ? ((Number) v).doubleValue() : Double.parseDouble(String.valueOf(v).trim());
    }
    private static byte toByte(Object v) {
        if (v instanceof Number) return ((Number) v).byteValue();
        return Byte.parseByte(String.valueOf(v).trim());
    }
}
