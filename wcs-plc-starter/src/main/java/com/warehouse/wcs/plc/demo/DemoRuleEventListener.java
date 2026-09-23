package com.warehouse.wcs.plc.demo;

import com.warehouse.wcs.plc.core.PlcRuleFiredEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * PLC 规则触发事件订阅【示例】（订阅规则引擎的复合条件触发）
 *
 * 与 DemoPlcDataListener 的区别：
 *   - DemoPlcDataListener 监听 PlcDataEvent：单个变量值变化时即触发（轻量、无复合条件）。
 *   - 本类监听 PlcRuleFiredEvent：规则的多个条件全部满足、且通过 EDGE/LEVEL/hold/cooldown
 *     判定需要发动作时才触发（复合条件场景）。
 *
 * 这是演示用的监听器，证明"规则满足 → 发布事件 → 上层业务收到"链路是通的。
 * 通过 wcs.plc.demo.enabled=true 显式开启（默认关闭，生产环境不加载），
 * 业务监听器请自行新建类，写法与本类一致。
 *
 * 写法要点：方法参数类型写 PlcRuleFiredEvent，加 @EventListener 即可，无需手动注册。
 *   - e.getRule()：触发规则实体（含 ruleCode / actionConfig 等）。
 *   - e.getPayload()：已解析好的 JSON 字符串（${别名} 已替换）。
 *   - e.getCaptured()：本次捕获到的 PLC 值（alias → 值），便于直接使用。
 *   - e.getTimestamp()：触发时间戳(ms)。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "wcs.plc.demo", name = "enabled", havingValue = "true")
public class DemoRuleEventListener {

    @EventListener
    public void onRuleFired(PlcRuleFiredEvent e) {
        log.info("[PLC规则事件示例] rule={}, payload={}, captured={}",
                e.getRule() != null ? e.getRule().getRuleCode() : null,
                e.getPayload(), e.getCaptured());
        // 你的业务示例：
        //   rabbitTemplate.convertAndSend("plc.exchange", "plc.rule." + e.getRule().getRuleCode(), e.getPayload());
        //   orderService.handleArrived(e.getCaptured());
    }
}
