package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;

/**
 * PLC 变量值变换器 —— 字节序重排 + 工程量换算（读写双向）
 *
 * <p>解决两类现场常见问题（点表级配置，零代码）：
 * <ol>
 *   <li><b>字节序</b>：Modbus 跨寄存器数值（DINT/UDINT/REAL/LREAL）不同厂家寄存器
 *       排列不同。当前驱动按标准 ABCD（大端）解析，若设备实际是 CDAB/BADC/DCBA，
 *       读出的位模式就是错的——表现为温度显示成荒谬大数。本类在读出后按位模式重排。</li>
 *   <li><b>工程量换算</b>：设备读 3850 实际是 38.50℃（scale=0.01），或量程起点偏移
 *       （offset）。换算后的值即"工程值"，事件/历史/规则阈值均使用工程值。</li>
 * </ol>
 *
 * <p>写入方向自动逆向：字序变换均为<b>自逆</b>（同一变换做两次还原），
 * scale/offset 逆为 {@code (x - offset) / scale}——因此业务侧读写都用工程值，天然对称。
 *
 * <p>所有配置项为 null 时完全不干预（行为与旧版一致）。
 */
public final class PlcValueTransformer {

    private PlcValueTransformer() {
    }

    /**
     * 读方向：原始值 → 工程值。
     * 先重排字节序（位模式级），再做线性换算。
     */
    public static Object transform(Object raw, PlcVariableEntity v, PlcDataType type) {
        if (raw == null || v == null) {
            return raw;
        }
        Object value = applyByteOrder(raw, v, type);
        return applyScaleOffset(value, v);
    }

    /**
     * 写方向：工程值 → 原始值。
     * 字节序变换自逆可直接复用；线性换算取逆。
     */
    public static Object reverse(Object engineering, PlcVariableEntity v, PlcDataType type) {
        if (engineering == null || v == null) {
            return engineering;
        }
        Object value = reverseScaleOffset(engineering, v);
        return applyByteOrder(value, v, type);
    }

    // ==================== 字节序 ====================

    /**
     * 按配置的 byteOrder 重排位模式。仅对跨寄存器数值类型生效；
     * BOOL/BYTE/INT/UINT（单寄存器）与 STRING 不涉及字序，直接返回。
     */
    private static Object applyByteOrder(Object value, PlcVariableEntity v, PlcDataType type) {
        String order = v.getByteOrder();
        if (order == null || order.trim().isEmpty() || "ABCD".equalsIgnoreCase(order.trim())) {
            return value;
        }
        String o = order.trim().toUpperCase();
        try {
            switch (type) {
                case DINT:
                case UDINT:
                case REAL: {
                    // 统一取 int32 位模式（Long/Integer/Float 都可能进来）
                    int bits = toIntBits(value);
                    bits = swap32(bits, o);
                    return type == PlcDataType.REAL
                            ? (Object) Float.intBitsToFloat(bits)
                            : (Object) (type == PlcDataType.DINT ? (int) bits : (long) bits & 0xFFFFFFFFL);
                }
                case LREAL: {
                    long bits = toLongBits(value);
                    bits = swap64(bits, o);
                    return Double.longBitsToDouble(bits);
                }
                default:
                    return value;
            }
        } catch (Exception e) {
            // 换算失败不阻断读取，返回原值并让上层日志可见
            return value;
        }
    }

    /** int32 位模式重排：CDAB=字交换，BADC=字内字节交换，DCBA=完全反转 */
    private static int swap32(int x, String order) {
        switch (order) {
            case "CDAB":
                return Integer.rotateLeft(x, 16);
            case "BADC":
                return ((x & 0x00FF00FF) << 8) | ((x & 0xFF00FF00) >>> 8);
            case "DCBA":
                return Integer.reverseBytes(x);
            default:
                return x;
        }
    }

    /** long64 位模式重排：CDAB=按 16 位字反转，BADC=字内字节交换，DCBA=完全反转 */
    private static long swap64(long x, String order) {
        switch (order) {
            case "CDAB": {
                // 4 个 16 位字顺序颠倒
                long r = 0;
                for (int i = 0; i < 4; i++) {
                    r |= (x >>> (16 * i)) & 0xFFFFL;
                    if (i < 3) r <<= 16;
                }
                return r;
            }
            case "BADC": {
                long r = 0;
                for (int i = 0; i < 4; i++) {
                    int word = (int) ((x >>> (16 * i)) & 0xFFFF);
                    int swapped = ((word & 0x00FF) << 8) | ((word & 0xFF00) >>> 8);
                    r |= ((long) swapped) << (16 * i);
                }
                return r;
            }
            case "DCBA":
                return Long.reverseBytes(x);
            default:
                return x;
        }
    }

    private static int toIntBits(Object value) {
        if (value instanceof Float) {
            return Float.floatToIntBits((Float) value);
        }
        if (value instanceof Long) {
            return (int) ((Long) value & 0xFFFFFFFFL);
        }
        if (value instanceof Integer) {
            return (Integer) value;
        }
        if (value instanceof Number) {
            // Double 等不精确类型：先转 long 再取低 32 位（极少见路径）
            long l = ((Number) value).longValue();
            return (int) (l & 0xFFFFFFFFL);
        }
        throw new IllegalArgumentException("非数值类型无法做字序重排: " + value.getClass());
    }

    private static long toLongBits(Object value) {
        if (value instanceof Double) {
            return Double.doubleToLongBits((Double) value);
        }
        if (value instanceof Long) {
            return (Long) value;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        throw new IllegalArgumentException("非数值类型无法做字序重排: " + value.getClass());
    }

    // ==================== 工程量换算 ====================

    /** 读方向：value * scale + offset（scale 为 null/0、offset 为 null 时跳过） */
    private static Object applyScaleOffset(Object value, PlcVariableEntity v) {
        Double scale = v.getScale();
        Double offset = v.getOffset();
        if ((scale == null || scale == 0) && offset == null) {
            return value;
        }
        if (!(value instanceof Number)) {
            return value;
        }
        double x = ((Number) value).doubleValue();
        double s = scale != null ? scale : 1;
        double off = offset != null ? offset : 0;
        return x * s + off;
    }

    /** 写方向：(value - offset) / scale */
    private static Object reverseScaleOffset(Object value, PlcVariableEntity v) {
        Double scale = v.getScale();
        Double offset = v.getOffset();
        if ((scale == null || scale == 0) && offset == null) {
            return value;
        }
        if (!(value instanceof Number)) {
            return value;
        }
        double x = ((Number) value).doubleValue();
        double s = scale != null ? scale : 1;
        double off = offset != null ? offset : 0;
        return (x - off) / s;
    }
}
