package com.warehouse.wcs.plc.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.wcs.plc.entity.PlcRuleConditionEntity;
import com.warehouse.wcs.plc.entity.PlcRuleEntity;
import com.warehouse.wcs.plc.service.DingTalkNotifier;
import com.warehouse.wcs.plc.service.PlcRuleService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 钉钉机器人告警执行器（实现 PlcRuleActionExecutor）
 *
 * 当规则引擎触发规则且 actionType 含 "DINGTALK" 时，向钉钉群机器人推送文本消息。
 * 通过 wcs.plc.dingtalk.enabled=true 开启（默认关闭）。
 *
 * actionConfig JSON 示例：
 * {
 *   "accessToken": "钉钉机器人的 access_token（必填）",
 *   "secret": "加签密钥（机器人安全设置选"加签"时必填，选关键词/IP白名单时可省略）",
 *   "message": "【WCS告警】设备 {deviceCode} 温度过高: ${temp_avg}",
 *   "atMobiles": ["13800138000"],
 *   "isAtAll": false
 * }
 *
 * 占位符 {deviceCode} 自动替换为当前设备编码，${别名} 替换为条件的当前捕获值。
 * 钉钉"自定义关键词"安全模式下，message 需包含机器人配置的关键词（如"WCS告警"）。
 *
 * 实际发送（加签/超时/errcode 校验）由 {@link DingTalkNotifier} 统一实现，
 * 与设备离线通知共用同一链路。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc.dingtalk", name = "enabled", havingValue = "true")
public class DingTalkActionExecutor implements PlcRuleActionExecutor {

    private static final Logger log = LoggerFactory.getLogger(DingTalkActionExecutor.class);

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final PlcRuleService ruleService;
    private final DingTalkNotifier dingTalkNotifier;

    public DingTalkActionExecutor(PlcRuleService ruleService, DingTalkNotifier dingTalkNotifier) {
        this.ruleService = ruleService;
        this.dingTalkNotifier = dingTalkNotifier;
    }

    @Override
    public String getActionType() {
        return "DINGTALK";
    }

    /** 便于前端展示的动作名称 */
    public String getActionName() {
        return "钉钉通知";
    }

    @Override
    @SuppressWarnings("unchecked")
    public void execute(PlcRuleEntity rule, String payload, Map<String, Object> captured) {
        if (rule.getActionConfig() == null || rule.getActionConfig().trim().isEmpty()) {
            throw new IllegalArgumentException("规则 " + rule.getRuleCode() + " 缺少 actionConfig（需包含 accessToken）");
        }
        Map<String, Object> config;
        try {
            config = OBJECT_MAPPER.readValue(rule.getActionConfig(), Map.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("规则 " + rule.getRuleCode() + " actionConfig 不是合法 JSON", e);
        }
        String accessToken = (String) config.get("accessToken");
        if (accessToken == null || accessToken.trim().isEmpty()) {
            throw new IllegalArgumentException("规则 " + rule.getRuleCode() + " actionConfig 缺少 accessToken");
        }
        String secret = config.get("secret") != null ? String.valueOf(config.get("secret")) : null;

        String deviceCode = resolveDeviceCode(rule);
        String messageTemplate = config.get("message") != null ? String.valueOf(config.get("message"))
                : "【WCS告警】规则 " + rule.getRuleCode() + " 触发";
        String message = buildMessage(messageTemplate, deviceCode, rule, captured);

        List<String> atMobiles = new ArrayList<>();
        Object atMobilesCfg = config.get("atMobiles");
        if (atMobilesCfg instanceof List) {
            for (Object m : (List<?>) atMobilesCfg) {
                if (m != null) atMobiles.add(String.valueOf(m));
            }
        }

        // 失败抛出由规则引擎记录动作日志（PlcRuleEngine.fire 已有 try-catch + 日志落库）
        dingTalkNotifier.sendText(accessToken, secret, message, atMobiles);
        log.info("钉钉推送成功 rule={}, message={}", rule.getRuleCode(), message);
    }

    /** 规则头无 deviceCode 字段，从条件列表中取首个设备的编码作为告警归属设备 */
    private String resolveDeviceCode(PlcRuleEntity rule) {
        if (rule.getId() == null) {
            return "UNKNOWN";
        }
        List<PlcRuleConditionEntity> conditions = ruleService.listConditions(rule.getId());
        if (conditions != null) {
            for (PlcRuleConditionEntity c : conditions) {
                if (c.getDeviceCode() != null && !c.getDeviceCode().isEmpty()) {
                    return c.getDeviceCode();
                }
            }
        }
        return "UNKNOWN";
    }

    private String buildMessage(String template, String deviceCode, PlcRuleEntity rule, Map<String, Object> captured) {
        String message = template.replace("{deviceCode}", deviceCode == null ? "" : deviceCode)
                .replace("{ruleCode}", rule.getRuleCode() == null ? "" : rule.getRuleCode());
        if (captured != null) {
            for (Map.Entry<String, Object> entry : captured.entrySet()) {
                String placeholder = "${" + entry.getKey() + "}";
                if (message.contains(placeholder)) {
                    String valueStr = entry.getValue() != null ? String.valueOf(entry.getValue()) : "null";
                    message = message.replace(placeholder, valueStr);
                }
            }
        }
        return message;
    }
}
