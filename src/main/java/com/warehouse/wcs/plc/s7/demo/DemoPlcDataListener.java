package com.warehouse.wcs.plc.s7.demo;

import com.warehouse.wcs.plc.s7.core.PlcDataEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * PLC 数据订阅【示例】（订阅方式一：Spring @EventListener）
 *
 * 这是演示用的监听器，证明"值变化 → 发布事件 → 上层业务收到"链路是通的。
 * 它会在每次变量值变化时打印一条日志。生产环境可删除本类，换成你自己的业务监听器。
 *
 * 写法要点：方法参数类型写 PlcDataEvent，加 @EventListener 即可，无需手动注册。
 * 若只想收特定变量，可加条件：@EventListener(condition = "#e.varName=='arrived'")
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DemoPlcDataListener {

    @EventListener
    public void onPlcData(PlcDataEvent e) {
        log.info("[PLC订阅示例] device={}, var={}, type={}, value={}, prev={}",
                e.getDeviceCode(), e.getVarName(), e.getDataType(), e.getValue(), e.getPreviousValue());
    }
}
