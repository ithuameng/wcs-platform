package com.warehouse.wcs.plc.s7.core;

import com.warehouse.wcs.plc.s7.enums.PlcDataType;
import lombok.Getter;

/**
 * PLC 数据事件
 *
 * 当轮询引擎读到一个变量、且该变量的值发生变化（或首次读到）时，
 * 由 {@link S7DataPublisher} 发布此事件。上层业务通过监听此事件实现自定义逻辑，
 * 无需关心 S7 协议与连接细节。
 *
 * 订阅方式有两种（任选）：
 *   1. Spring 原生：在任意 Bean 的方法上加 @EventListener(PlcDataEvent.class)
 *   2. 接口式：实现 PlcDataListener 并通过 S7DataPublisher.register(...) 注册
 */
@Getter
public class PlcDataEvent {

    /** 设备编码 */
    private final String deviceCode;

    /** 变量名 */
    private final String varName;

    /** PLC 地址 */
    private final String address;

    /** 数据类型 */
    private final PlcDataType dataType;

    /** 当前读到的原始值 */
    private final Object value;

    /** 上一次的值（首次读取为 null） */
    private final Object previousValue;

    /** 读取时间戳(ms) */
    private final long timestamp;

    public PlcDataEvent(String deviceCode, String varName, String address,
                        PlcDataType dataType, Object value, Object previousValue, long timestamp) {
        this.deviceCode = deviceCode;
        this.varName = varName;
        this.address = address;
        this.dataType = dataType;
        this.value = value;
        this.previousValue = previousValue;
        this.timestamp = timestamp;
    }

    @Override
    public String toString() {
        return "PlcDataEvent{device=" + deviceCode + ", var=" + varName
                + ", addr=" + address + ", type=" + dataType
                + ", value=" + value + ", prev=" + previousValue + "}";
    }
}
