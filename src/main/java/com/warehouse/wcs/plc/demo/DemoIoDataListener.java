package com.warehouse.wcs.plc.demo;

import com.warehouse.wcs.plc.engine.IoPollEngine;
import com.warehouse.wcs.plc.core.PlcDataEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * IO 模块数据订阅【示例】（订阅 IO 轮询引擎发布的事件）
 *
 * <p>当 wcs.io-module.enabled=true 时生效。IoPollEngine 后台轮询 IO 模块的 8 路通道，
 * 每路通道值变化时通过 Spring {@code ApplicationEventPublisher} 发布 {@link PlcDataEvent}，
 * 本监听器用 {@code @EventListener} 统一接收。
 *
 * <p>生产环境可删除本类，换成你自己的业务监听器，写法完全一致：
 * <pre>{@code
 *   @EventListener
 *   public void onIoChanged(PlcDataEvent e) {
 *       if (!IoPollEngine.DEVICE_CODE.equals(e.getDeviceCode())) return;
 *       if ("CH-01".equals(e.getVarName()) && Boolean.FALSE.equals(e.getValue())) {
 *           // CH-01 遮挡（有货），触发 AGV 取货...
 *       }
 *   }
 * }</pre>
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "wcs.io-module", name = "enabled", havingValue = "true")
public class DemoIoDataListener {

    @EventListener
    public void onIoData(PlcDataEvent e) {
        // 只处理 IO 模块事件（deviceCode = "IO-MODULE"）
        if (!IoPollEngine.DEVICE_CODE.equals(e.getDeviceCode())) {
            return;
        }
        log.info("[IO订阅示例] channel={}, 通光(空闲)={}, 上次={}",
                e.getVarName(), e.getValue(), e.getPreviousValue());
    }
}
