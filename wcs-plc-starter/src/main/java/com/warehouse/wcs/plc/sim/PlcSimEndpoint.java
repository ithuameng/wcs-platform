package com.warehouse.wcs.plc.sim;

import com.warehouse.wcs.plc.enums.PlcDataType;

/**
 * 虚拟 PLC 协议端点抽象——一个端点对应一台被仿真的 PLC 设备。
 *
 * <p>实现者负责在进程内维护 PLC 内存并按协议响应客户端请求：
 * <ul>
 *   <li>{@link S7PlcSimEndpoint}：内嵌 S7 协议服务器（继承 iot-communication 的 S7PLCServer），
 *       驱动栈的 S7Driver 经 127.0.0.1:102 等端口直连。</li>
 *   <li>{@link ModbusPlcSimEndpoint}：内嵌 Modbus-TCP 协议服务器（包装 ModbusTcpServer），
 *       供 MODBUS_TCP / MODBUS_IO（8 路光电离散输入）设备使用。</li>
 * </ul>
 *
 * <p>业务链路零改动：DriverRegistry → PlcIoRouter → PlcPollEngine 等照常走真实驱动，
 * 只是底层 TCP 对端从物理 PLC 换成了本进程内的协议服务器。
 */
public interface PlcSimEndpoint {

    /** 被仿真设备的编码（t_plc_device.device_code） */
    String getDeviceCode();

    /** 协议标识：S7 / MODBUS_TCP / MODBUS_IO */
    String getProtocol();

    /** 监听端口 */
    int getPort();

    /** 服务器是否在运行 */
    boolean isAlive();

    /** 启动协议服务器（幂等：已运行则忽略） */
    void start();

    /** 停止协议服务器（模拟断连） */
    void stop();

    /** 重启协议服务器 */
    void restart();

    /** 按地址 + 类型读取内存值 */
    Object read(String address, PlcDataType type, Integer strLength);

    /** 按地址 + 类型写入内存值 */
    void write(String address, PlcDataType type, Object value);
}
