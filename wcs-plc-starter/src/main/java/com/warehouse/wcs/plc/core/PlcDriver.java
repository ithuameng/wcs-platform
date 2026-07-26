package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;

import java.util.List;
import java.util.Map;

/**
 * PLC 驱动抽象接口。
 *
 * <p>对应 NexIoT 的「驱动 Driver」概念：每种协议实现一个 Driver，
 * 上层 PlcIoRouter 通过 {@link DriverRegistry} 按设备所属产品的 protocol
 * 获取对应 Driver，无需关心底层协议差异。
 *
 * <p>扩展新协议只需：
 *   1. 实现 PlcDriver 接口
 *   2. 在 DriverRegistry 注册
 *   3. 在 t_plc_product 表新增产品记录
 *
 * <p>无需修改 PlcIoRouter 或任何上层代码。
 *
 * @see com.warehouse.wcs.plc.s7.S7Driver
 * @see com.warehouse.wcs.plc.modbus.ModbusDriver
 * @see com.warehouse.wcs.plc.modbus.IoModuleDriver
 */
public interface PlcDriver {

    /** 返回该驱动支持的协议类型（对应 t_plc_product.protocol） */
    String getProtocol();

    /**
     * 单点读取
     *
     * @param deviceCode 设备编码
     * @param address    PLC 地址（S7 格式: DB1.DBD0；Modbus 格式: 3x100 或 0x0）
     * @param type       数据类型
     * @param strLength  STRING 类型长度（非 STRING 传 null/0）
     * @return 读取到的值
     */
    Object read(String deviceCode, String address, PlcDataType type, Integer strLength);

    /**
     * 单点写入
     */
    void write(String deviceCode, String address, PlcDataType type, Object rawValue);

    /**
     * 批量读取（轮询用）——一次性读取该设备所有需轮询的变量。
     *
     * @param deviceCode 设备编码
     * @param vars       需读取的变量列表（已按 deviceCode 过滤）
     * @return 变量名 → 读取值
     */
    Map<String, Object> readVarsBatch(String deviceCode, List<PlcVariableEntity> vars);
}
