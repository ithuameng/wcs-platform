package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcRuleEntity;

import java.util.Map;

/**
 * PLC 规则动作执行器（可插拔）
 *
 * 引擎在规则的所有条件满足、且通过触发方式判定需要发动作时，调用对应 actionType 的执行器。
 * 新增动作出口（如 RabbitMQ）只需实现本接口并注册为 Spring Bean，保持 getActionType() 唯一即可。
 */
public interface PlcRuleActionExecutor {

    /** 支持的动作类型，与 t_plc_rule.action_type 对应 */
    String getActionType();

    /**
     * 执行动作
     *
     * @param rule     触发规则
     * @param payload  已解析好的 JSON 字符串（${别名} 已替换）
     * @param captured 本次捕获到的 PLC 值（alias → 值），便于执行器直接使用
     */
    void execute(PlcRuleEntity rule, String payload, Map<String, Object> captured);
}
