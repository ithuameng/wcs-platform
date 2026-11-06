package com.warehouse.wcs.service.task.step.signal;

/**
 * PLC 信号桥接 SPI——wcs-orchestration 与 wcs-plc-starter 之间的解耦层。
 *
 * <p>orchestration 模块不依赖 plc-starter；由组合根 wcs-app 提供
 * {@code PlcSignalBridgeAdapter} 实现（订阅 PlcDataPublisher 事件 + 按设备协议路由
 * S7/Modbus 读写）。wsc.plc.enabled=false 时适配器 Bean 不存在，
 * 上层经 {@code ObjectProvider} 判空降级。</p>
 */
public interface PlcSignalBridge {

    /** 桥接是否可用（PLC 功能是否启用） */
    boolean isAvailable();

    /** 注册信号变更监听器（接收全部设备/变量的变更事件） */
    void registerListener(SignalListener listener);

    /**
     * 同步读取信号当前值（轮询对账 / LEVEL 立即判定用）。
     *
     * @return 值的字符串形式；设备/变量不存在或读取异常返回 null（由上层决定失败策略）
     */
    String readSignal(String device, String tag);

    /**
     * 回写信号位（ACK 确认等）。
     *
     * @param pulseMs &gt;0 时写入 value 后延迟 pulseMs 自动回写 "0"（脉冲语义）；0/null 为保持写入
     */
    void writeSignal(String device, String tag, String value, Long pulseMs);

    /** 信号变更监听器 */
    interface SignalListener {
        /**
         * @param previousValue 上一次的值；首次读取为 null
         */
        void onSignal(String device, String tag, String value, String previousValue);
    }
}
