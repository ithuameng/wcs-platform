package com.warehouse.wcs.plc.demo;

import com.warehouse.wcs.plc.core.PlcDataEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * PLC 数据订阅【示例】（订阅方式一：Spring @EventListener）
 *
 * 这是演示用的监听器，证明"值变化 → 发布事件 → 上层业务收到"链路是通的。
 * 它会在每次变量值变化时打印一条日志。
 *
 * 通过 wcs.plc.demo.enabled=true 显式开启（默认关闭，生产环境不加载），
 * 业务监听器请自行新建类并加 @Component + @EventListener，写法与本类一致。
 *
 * 写法要点：方法参数类型写 PlcDataEvent，加 @EventListener 即可，无需手动注册。
 * 若只想收特定变量，可加条件：@EventListener(condition = "#e.varName=='arrived'")
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "wcs.plc.demo", name = "enabled", havingValue = "true")
public class DemoPlcDataListener {

    @EventListener
    public void onPlcData(PlcDataEvent e) {
        log.info("[PLC订阅示例] device={}, var={}, type={}, value={}, prev={}",
                e.getDeviceCode(), e.getVarName(), e.getDataType(), e.getValue(), e.getPreviousValue());
    }
}
