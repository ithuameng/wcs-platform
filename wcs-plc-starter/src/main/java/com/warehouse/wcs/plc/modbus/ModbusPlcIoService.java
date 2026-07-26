package com.warehouse.wcs.plc.modbus;

import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcp;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.warehouse.wcs.plc.enums.PlcDataType.STRING;

/**
 * Modbus TCP 读写服务
 *
 * 与 S7ReadWriteService 接口形态一致：read / write / readVar / writeVar。
 * 地址约定（var_address 字段）：
 *   0x偏移  → 线圈 Coil（BOOL，可读写）
 *   1x偏移  → 离散输入 DiscreteInput（BOOL，只读）
 *   3x偏移  → 输入寄存器 InputRegister（数值，只读）
 *   4x偏移  → 保持寄存器 HoldingRegister（数值/BOOL，可读写）
 * 偏移为 0 基址（如 4x100 表示第 100 号保持寄存器）。unitId 取自设备配置的 modbus_unit_id。
 */
@Service
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ModbusPlcIoService {

    private static final Logger log = LoggerFactory.getLogger(ModbusPlcIoService.class);
    private static final Pattern ADDR = Pattern.compile("^([0-4])[xX]([0-9]+)$");

    private final ModbusConnectionManager connectionManager;
    private final PlcVariableService variableService;
    private final PlcDeviceService deviceService;

    public ModbusPlcIoService(ModbusConnectionManager connectionManager,
                              PlcVariableService variableService,
                              PlcDeviceService deviceService) {
        this.connectionManager = connectionManager;
        this.variableService = variableService;
        this.deviceService = deviceService;
    }

    // ==================== 地址解析 ====================

    private static final class Parsed {
        final int area;   // 0=coil,1=discrete,3=inputReg,4=holdReg
        final int offset; // 0-based

        Parsed(int area, int offset) {
            this.area = area;
            this.offset = offset;
        }
    }

    private Parsed parse(String address) {
        if (address == null || address.trim().isEmpty()) {
            throw new IllegalArgumentException("Modbus 地址为空");
        }
        Matcher m = ADDR.matcher(address.trim().toUpperCase());
        if (!m.matches()) {
            throw new IllegalArgumentException("Modbus 地址格式应为 0x/1x/3x/4x + 偏移, 如 4x100, 实际: " + address);
        }
        return new Parsed(m.group(1).charAt(0) - '0', Integer.parseInt(m.group(2)));
    }

    private int unitId(String deviceCode) {
        com.warehouse.wcs.plc.entity.PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev == null) {
            throw new IllegalArgumentException("PLC 设备不存在: " + deviceCode);
        }
        return dev.getModbusUnitId() != null ? dev.getModbusUnitId() : 1;
    }

    // ==================== 通用读写（按地址） ====================

    public Object read(String deviceCode, String address, PlcDataType type, Integer strLength) {
        ModbusTcp plc = connectionManager.getOrConnect(deviceCode);
        int uid = unitId(deviceCode);
        Parsed p = parse(address);
        switch (type) {
            case BOOL:
                boolean b;
                if (p.area == 0) {
                    b = plc.readCoil(uid, p.offset).get(0);
                } else if (p.area == 1) {
                    b = plc.readDiscreteInput(uid, p.offset).get(0);
                } else { // 3x/4x 寄存器按非0即真
                    b = readRegInt(plc, uid, p.area, p.offset) != 0;
                }
                return b;
            case BYTE:
                return (byte) (readRegInt(plc, uid, p.area, p.offset) & 0xFF);
            case INT:
                return (short) readRegInt(plc, uid, p.area, p.offset);
            case UINT:
                return readRegInt(plc, uid, p.area, p.offset) & 0xFFFF;
            case DINT:
                return readRegLong(plc, uid, p.area, p.offset) & 0xFFFFFFFFL;
            case UDINT:
                return readRegLong(plc, uid, p.area, p.offset);
            case REAL:
                return Float.intBitsToFloat((int) (readRegLong(plc, uid, p.area, p.offset) & 0xFFFFFFFFL));
            case LREAL:
                return Double.longBitsToDouble(readRegLong64(plc, uid, p.area, p.offset));
            case STRING: {
                int len = strLength != null && strLength > 0 ? strLength : 16;
                if (p.area == 4) {
                    return plc.readString(p.offset, len);
                }
                throw new IllegalArgumentException("Modbus STRING 仅支持 4x 保持寄存器");
            }
            default:
                throw new IllegalArgumentException("不支持的 Modbus 数据类型: " + type);
        }
    }

    public void write(String deviceCode, String address, PlcDataType type, Object rawValue) {
        ModbusTcp plc = connectionManager.getOrConnect(deviceCode);
        int uid = unitId(deviceCode);
        Parsed p = parse(address);
        switch (type) {
            case BOOL: {
                boolean v = toBool(rawValue);
                if (p.area == 0) {
                    plc.writeCoil(uid, p.offset, v);
                } else if (p.area == 4) {
                    plc.writeInt16(uid, p.offset, v ? (short) 1 : (short) 0);
                } else {
                    throw new IllegalArgumentException("Modbus 地址区域不支持写入: " + address);
                }
                return;
            }
            case BYTE:
                plc.writeInt16(uid, p.offset, (short) (toInt(rawValue) & 0xFF));
                return;
            case INT:
                plc.writeInt16(uid, p.offset, (short) toInt(rawValue));
                return;
            case UINT:
                plc.writeUInt16(uid, p.offset, toInt(rawValue));
                return;
            case DINT:
                plc.writeInt32(uid, p.offset, toInt(rawValue));
                return;
            case UDINT:
                plc.writeUInt32(uid, p.offset, toLong(rawValue));
                return;
            case REAL:
                plc.writeFloat32(uid, p.offset, toFloat(rawValue));
                return;
            case LREAL:
                plc.writeFloat64(uid, p.offset, toDouble(rawValue));
                return;
            case STRING:
                if (p.area == 4) {
                    plc.writeString(p.offset, rawValue == null ? "" : rawValue.toString());
                } else {
                    throw new IllegalArgumentException("Modbus STRING 仅支持 4x 保持寄存器");
                }
                return;
            default:
                throw new IllegalArgumentException("不支持的 Modbus 数据类型: " + type);
        }
    }

    // ==================== 按变量名读写（推荐） ====================

    public Object readVar(String deviceCode, String varName) {
        PlcVariableEntity v = variableService.getByVarName(deviceCode, varName);
        if (v == null) {
            throw new IllegalArgumentException("PLC 变量不存在: " + deviceCode + "/" + varName);
        }
        PlcDataType type = PlcDataType.of(v.getDataType());
        Integer len = "STRING".equalsIgnoreCase(v.getDataType()) ? v.getStrLength() : null;
        return read(deviceCode, v.getVarAddress(), type, len);
    }

    public void writeVar(String deviceCode, String varName, Object rawValue) {
        PlcVariableEntity v = variableService.getByVarName(deviceCode, varName);
        if (v == null) {
            throw new IllegalArgumentException("PLC 变量不存在: " + deviceCode + "/" + varName);
        }
        write(deviceCode, v.getVarAddress(), PlcDataType.of(v.getDataType()), rawValue);
    }

    // ==================== 批量读（与 S7 同签名，供轮询引擎统一调用） ====================

    /**
     * 批量读取同一设备下的多个变量（连续区合并优化）。
     *
     * 策略：按「区域 + unitId」分组，组内按偏移排序后合并成连续区间，
     * 对每段连续区只发一次多点读取：
     *   - 线圈 / 离散输入：readCoil / readDiscreteInput(offset, count)
     *   - 保持 / 输入寄存器：readHoldRegister / readInputRegister(offset, count) 的连续多寄存器读
     * 随后按各变量偏移从返回的字节块 / 布尔列表中切片，大幅减少请求次数。
     * STRING 长度不定，仍按点逐个读；非连续区自动拆成多段。
     *
     * @return varName → 读到的原始值
     */
    public Map<String, Object> readVarsBatch(String deviceCode, List<PlcVariableEntity> vars) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (vars == null || vars.isEmpty()) {
            return result;
        }
        int uid = unitId(deviceCode);
        ModbusTcp plc = connectionManager.getOrConnect(deviceCode);

        // 按 区域+unitId 分组（STRING 单独逐点读，避免长度破坏连续合并）
        Map<String, List<BatchItem>> groups = new LinkedHashMap<>();
        for (PlcVariableEntity v : vars) {
            PlcDataType type = PlcDataType.of(v.getDataType());
            if (type == STRING) {
                Integer len = v.getStrLength();
                result.put(v.getVarName(), read(deviceCode, v.getVarAddress(), type, len));
                continue;
            }
            Parsed p = parse(v.getVarAddress());
            String key = p.area + "@" + uid;
            groups.computeIfAbsent(key, k -> new ArrayList<>())
                    .add(new BatchItem(v, p, type, registerSpan(type)));
        }

        for (List<BatchItem> items : groups.values()) {
            items.sort(Comparator.comparingInt(i -> i.parsed.offset));
            int i = 0;
            while (i < items.size()) {
                BatchItem first = items.get(i);
                int runStart = first.parsed.offset;
                int runEnd = first.parsed.offset + first.span; // 半开区间 [runStart, runEnd)
                int j = i + 1;
                while (j < items.size() && items.get(j).parsed.offset <= runEnd) {
                    runEnd = Math.max(runEnd, items.get(j).parsed.offset + items.get(j).span);
                    j++;
                }
                readBlock(plc, uid, first.parsed.area, runStart, runEnd - runStart, items.subList(i, j), result);
                i = j;
            }
        }
        return result;
    }

    /** 一段连续区（含线圈/寄存器）的单次多点读取与切片 */
    private void readBlock(ModbusTcp plc, int uid, int area, int runStart, int count,
                           List<BatchItem> items, Map<String, Object> result) {
        if (area == 0) { // 线圈：readCoil(count) 返回 List<Boolean>
            List<Boolean> vals = plc.readCoil(uid, runStart, count);
            for (BatchItem it : items) {
                result.put(it.var.getVarName(), vals.get(it.parsed.offset - runStart));
            }
        } else if (area == 1) { // 离散输入：readDiscreteInput(count)
            List<Boolean> vals = plc.readDiscreteInput(uid, runStart, count);
            for (BatchItem it : items) {
                result.put(it.var.getVarName(), vals.get(it.parsed.offset - runStart));
            }
        } else { // 3x/4x 寄存器：连续多寄存器读，再按偏移切片
            byte[] block = (area == 4)
                    ? plc.readHoldRegister(uid, runStart, count)
                    : plc.readInputRegister(uid, runStart, count);
            for (BatchItem it : items) {
                int byteIdx = (it.parsed.offset - runStart) * 2;
                result.put(it.var.getVarName(), parseRegValue(block, byteIdx, it.type));
            }
        }
    }

    /** 从连续寄存器字节块中按类型解析单个变量 */
    private Object parseRegValue(byte[] block, int byteIdx, PlcDataType type) {
        ByteBuffer bb = ByteBuffer.wrap(block, byteIdx, registerSpan(type) * 2).order(ByteOrder.BIG_ENDIAN);
        switch (type) {
            case BOOL:   return (bb.getShort() & 0xFFFF) != 0;
            case BYTE:   return (byte) (bb.getShort() & 0xFF);
            case INT:    return bb.getShort();
            case UINT:   return bb.getShort() & 0xFFFF;
            case DINT:   return bb.getInt();
            case UDINT:  return bb.getInt() & 0xFFFFFFFFL;
            case REAL:   return Float.intBitsToFloat(bb.getInt());
            case LREAL:  return Double.longBitsToDouble(bb.getLong());
            default:     throw new IllegalArgumentException("批量读不支持的 Modbus 类型: " + type);
        }
    }

    /** 变量占用的寄存器/点位数量（线圈/离散输入按点位计，寄存器按 2 字节/个计） */
    private int registerSpan(PlcDataType type) {
        switch (type) {
            case DINT:
            case UDINT:
            case REAL:   return 2;
            case LREAL:  return 4;
            default:     return 1; // BOOL/BYTE/INT/UINT 等 1 个寄存器/点位
        }
    }

    private static final class BatchItem {
        final PlcVariableEntity var;
        final Parsed parsed;
        final PlcDataType type;
        final int span;

        BatchItem(PlcVariableEntity var, Parsed parsed, PlcDataType type, int span) {
            this.var = var;
            this.parsed = parsed;
            this.type = type;
            this.span = span;
        }
    }

    // ==================== 寄存器读取辅助 ====================

    /** 读 1 个寄存器(2字节) 返回有符号 int（0x 用 typed，3x 用 byte[]） */
    private int readRegInt(ModbusTcp plc, int uid, int area, int offset) {
        if (area == 4) {
            return plc.readInt16(uid, offset);
        }
        // 3x 输入寄存器：读 1 寄存器(2字节) 解码
        byte[] b = plc.readInputRegister(uid, offset);
        return ByteBuffer.wrap(b).order(ByteOrder.BIG_ENDIAN).getShort() & 0xFFFF;
    }

    /** 读 2 个寄存器(4字节) 返回 long（用于 DINT/UDINT） */
    private long readRegLong(ModbusTcp plc, int uid, int area, int offset) {
        if (area == 4) {
            return plc.readInt32(uid, offset) & 0xFFFFFFFFL;
        }
        byte[] b0 = plc.readInputRegister(uid, offset);
        byte[] b1 = plc.readInputRegister(uid, offset + 1);
        byte[] all = new byte[4];
        System.arraycopy(b0, 0, all, 0, 2);
        System.arraycopy(b1, 0, all, 2, 2);
        return ByteBuffer.wrap(all).order(ByteOrder.BIG_ENDIAN).getInt() & 0xFFFFFFFFL;
    }

    /** 读 4 个寄存器(8字节) 返回 long（用于 LREAL 的 bits） */
    private long readRegLong64(ModbusTcp plc, int uid, int area, int offset) {
        byte[] b0 = plc.readInputRegister(uid, offset);
        byte[] b1 = plc.readInputRegister(uid, offset + 1);
        byte[] b2 = plc.readInputRegister(uid, offset + 2);
        byte[] b3 = plc.readInputRegister(uid, offset + 3);
        byte[] all = new byte[8];
        System.arraycopy(b0, 0, all, 0, 2);
        System.arraycopy(b1, 0, all, 2, 2);
        System.arraycopy(b2, 0, all, 4, 2);
        System.arraycopy(b3, 0, all, 6, 2);
        return ByteBuffer.wrap(all).order(ByteOrder.BIG_ENDIAN).getLong();
    }

    // ==================== 类型转换 ====================

    private boolean toBool(Object v) {
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Number) return ((Number) v).intValue() != 0;
        String s = String.valueOf(v).trim();
        if ("1".equals(s) || "true".equalsIgnoreCase(s) || "TRUE".equals(s)) return true;
        if ("0".equals(s) || "false".equalsIgnoreCase(s) || "FALSE".equals(s)) return false;
        return Boolean.parseBoolean(s);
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
}
