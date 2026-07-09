package com.warehouse.wcs.plc.s7.core;

/**
 * PLC 数据监听器接口（订阅方式二）
 *
 * 实现本接口并通过 {@link S7DataPublisher#register(PlcDataListener)} 注册后即可接收事件。
 * 适合需要按 deviceCode / varName 精确订阅、或希望与 Spring 事件机制解耦的场景。
 *
 * 示例：
 * <pre>
 *   public class MyListener implements PlcDataListener {
 *       public void onPlcData(PlcDataEvent e) {
 *           if ("arrived".equals(e.getVarName()) && Boolean.TRUE.equals(e.getValue())) {
 *               // 自定义业务
 *           }
 *       }
 *   }
 *   // 注册：publisher.register(new MyListener(), "PLC-DEMO", "arrived");  // 只收该设备该变量
 *   // 或： publisher.register(new MyListener());  // 收全部
 * </pre>
 */
public interface PlcDataListener {
    void onPlcData(PlcDataEvent event);
}
