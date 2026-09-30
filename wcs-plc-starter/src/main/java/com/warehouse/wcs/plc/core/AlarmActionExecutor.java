package com.warehouse.wcs.plc.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.wcs.plc.entity.PlcAlarmRecordEntity;
import com.warehouse.wcs.plc.entity.PlcRuleConditionEntity;
import com.warehouse.wcs.plc.entity.PlcRuleEntity;
import com.warehouse.wcs.plc.service.PlcAlarmRecordService;
import com.warehouse.wcs.plc.service.PlcRuleService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 告警动作执行器（实现 PlcRuleActionExecutor）
 *
 * 当规则引擎触发规则时，如果 actionType = "ALARM_NATIVE"，
 * 则由本执行器创建告警记录并写入数据库。
 *
 * actionConfig JSON 示例：
 * {
 *   "alarmLevel": "MAJOR",
 *   "alarmType": "OVER_LIMIT",
 *   "message": "设备 {deviceCode} 温度过高，当前值: ${temp_avg}"
 * }
 *
 * 占位符 {deviceCode} 自动替换为当前设备编码，
 * ${别名} 自动替换为对应条件的当前捕获值（captured）。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AlarmActionExecutor implements PlcRuleActionExecutor {

    private final PlcAlarmRecordService alarmService;
    private final PlcRuleService ruleService;
    private static final Logger log = LoggerFactory.getLogger(AlarmActionExecutor.class);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    public AlarmActionExecutor(PlcAlarmRecordService alarmService, PlcRuleService ruleService) {
        this.alarmService = alarmService;
        this.ruleService = ruleService;
    }

    @Override
    public String getActionType() {
        return "ALARM_NATIVE";
    }

    /** 便于前端展示的动作名称（接口未要求，作为扩展元信息） */
    public String getActionName() {
        return "原生告警";
    }

    @Override
    public void execute(PlcRuleEntity rule, String payload, Map<String, Object> captured) {
        try {
            // 规则头无 deviceCode 字段，从条件列表中取首个设备的编码作为告警归属设备
            String deviceCode = resolveDeviceCode(rule);
            String varName = resolveVarName(rule);

            // LEVEL 模式会按间隔重发，同一规则+设备已有活动告警则去重，避免刷屏
            if (alarmService.existsActive(rule.getRuleCode(), deviceCode)) {
                return;
            }

            Map<String, String> config = parseActionConfig(rule.getActionConfig());

            PlcAlarmRecordEntity record = new PlcAlarmRecordEntity();
            record.setRuleCode(rule.getRuleCode());
            record.setDeviceCode(deviceCode);
            record.setVarName(varName);
            record.setAlarmLevel(getConfigValue(config, "alarmLevel", "INFO"));
            record.setAlarmType(getConfigValue(config, "alarmType", "CUSTOM"));

            // 构建告警消息，替换占位符
            String messageTemplate = getConfigValue(config, "message",
                    "设备 " + deviceCode + " 规则 " + rule.getRuleCode() + " 触发告警");
            String message = buildMessage(messageTemplate, deviceCode, captured);
            record.setAlarmMessage(message);

            // 保存当前变量值快照 + 引擎已解析好的载荷
            record.setSnapshotValue(serializeValueSnapshot(captured));
            record.setPayload(payload);

            alarmService.createAlarm(record);
        } catch (Exception e) {
            // 告警记录失败不应影响规则引擎主流程
            e.printStackTrace();
        }
    }

    /**
     * 规则条件从「成立」变为「不成立」时，自动关闭该规则+设备的全部活动告警（ACTIVE/ACK）。
     *
     * 触发与恢复按同一归属规则解析：告警归属首个带设备编码的条件，恢复也关闭同一设备，
     * 保证「触发-恢复」对称，不会误关其它设备的告警。
     */
    @Override
    public void onRuleRecovered(PlcRuleEntity rule) {
        try {
            String ruleCode = rule.getRuleCode();
            if (ruleCode == null || ruleCode.isEmpty()) {
                return;
            }
            String deviceCode = resolveDeviceCode(rule);
            int closed = alarmService.closeByRuleAndDevice(ruleCode, deviceCode);
            if (closed > 0) {
                log.info("规则恢复，自动关闭告警 rule={} device={} 共{}条", ruleCode, deviceCode, closed);
            }
        } catch (Exception e) {
            // 恢复关闭失败不应影响规则引擎主流程
            log.warn("规则恢复关闭告警失败 rule={}: {}", rule.getRuleCode(), e.getMessage());
        }
    }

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

    private String resolveVarName(PlcRuleEntity rule) {
        if (rule.getId() == null) {
            return null;
        }
        List<PlcRuleConditionEntity> conditions = ruleService.listConditions(rule.getId());
        if (conditions != null && !conditions.isEmpty()) {
            PlcRuleConditionEntity first = conditions.get(0);
            return first.getVarName() != null ? first.getVarName() : first.getAlias();
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> parseActionConfig(String actionConfig) {
        if (actionConfig == null || actionConfig.trim().isEmpty()) {
            return new java.util.HashMap<>();
        }
        try {
            return OBJECT_MAPPER.readValue(actionConfig, Map.class);
        } catch (Exception e) {
            return new java.util.HashMap<>();
        }
    }

    private String getConfigValue(Map<String, String> config, String key, String defaultValue) {
        String value = config.get(key);
        return (value != null && !value.isEmpty()) ? value : defaultValue;
    }

    private String buildMessage(String template, String deviceCode, Map<String, Object> captured) {
        String message = template.replace("{deviceCode}", deviceCode == null ? "" : deviceCode);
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

    private String serializeValueSnapshot(Map<String, Object> captured) {
        try {
            return OBJECT_MAPPER.writeValueAsString(captured);
        } catch (Exception e) {
            return "{}";
        }
    }
}
