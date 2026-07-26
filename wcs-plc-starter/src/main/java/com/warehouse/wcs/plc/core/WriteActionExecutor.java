package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcRuleEntity;
import com.warehouse.wcs.plc.entity.PlcRuleWriteEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcRuleWriteService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 写回动作执行器（action_type=WRITE）
 *
 * 规则条件满足并触发时，按 seq 顺序将该规则的写回动作（t_plc_rule_write）逐条执行：
 * 支持 ${别名} 模板（引用本次捕获的 PLC 值），写入目标设备（点表 var_name 或裸地址）。
 * 通过 PlcIoRouter 写入，因此 S7 与 Modbus 设备均可闭环控制。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class WriteActionExecutor implements PlcRuleActionExecutor {

    private static final Logger log = LoggerFactory.getLogger(WriteActionExecutor.class);

    private final PlcIoRouter ioRouter;
    private final PlcRuleWriteService writeService;
    private final PlcVariableService variableService;

    public WriteActionExecutor(PlcIoRouter ioRouter,
                               PlcRuleWriteService writeService,
                               PlcVariableService variableService) {
        this.ioRouter = ioRouter;
        this.writeService = writeService;
        this.variableService = variableService;
    }

    @Override
    public String getActionType() {
        return "WRITE";
    }

    @Override
    public void execute(PlcRuleEntity rule, String payload, Map<String, Object> captured) {
        List<PlcRuleWriteEntity> writes = writeService.listByRuleId(rule.getId());
        if (writes.isEmpty()) {
            log.warn("WRITE 动作未配置写回动作(需在规则下新增写回动作), rule={}", rule.getRuleCode());
            return;
        }
        for (PlcRuleWriteEntity w : writes) {
            try {
                String address;
                String type = w.getDataType();
                if (StringUtils.isNotBlank(w.getVarName())) {
                    PlcVariableEntity v = variableService.getByVarName(w.getDeviceCode(), w.getVarName());
                    if (v == null) {
                        log.warn("WRITE 动作点表变量不存在 device={} var={}, rule={}",
                                w.getDeviceCode(), w.getVarName(), rule.getRuleCode());
                        continue;
                    }
                    address = v.getVarAddress();
                } else if (StringUtils.isNotBlank(w.getVarAddress())) {
                    address = w.getVarAddress();
                } else {
                    log.warn("WRITE 动作缺少 var_name/var_address, rule={}", rule.getRuleCode());
                    continue;
                }
                // 值模板：${别名} 引用捕获值
                String raw = w.getWriteValue();
                if (raw != null && raw.contains("${")) {
                    raw = resolveTemplate(raw, captured);
                }
                if (StringUtils.isBlank(raw)) {
                    log.warn("WRITE 动作写入值为空, rule={} var={}", rule.getRuleCode(), w.getVarName());
                    continue;
                }
                Object value = convertValue(raw, PlcDataType.of(type));
                ioRouter.write(w.getDeviceCode(), address, PlcDataType.of(type), value);
                log.info("PLC WRITE 动作执行成功 rule={} -> device={} addr={} type={} value={}",
                        rule.getRuleCode(), w.getDeviceCode(), address, type, value);
            } catch (Exception e) {
                log.error("PLC WRITE 动作执行失败 rule={} var={} : {}",
                        rule.getRuleCode(), w.getVarName(), e.getMessage());
            }
        }
    }

    // ==================== 模板与类型转换 ====================

    private String resolveTemplate(String template, Map<String, Object> captured) {
        String result = template;
        for (Map.Entry<String, Object> e : captured.entrySet()) {
            String placeholder = "${" + e.getKey() + "}";
            if (result.contains(placeholder)) {
                result = result.replace(placeholder, e.getValue() == null ? "" : String.valueOf(e.getValue()));
            }
        }
        return result;
    }

    private Object convertValue(String raw, PlcDataType type) {
        if (raw == null) return null;
        switch (type) {
            case BOOL:   return toBool(raw);
            case INT:    return (short) toInt(raw);
            case UINT:   return toInt(raw);
            case DINT:   return toInt(raw);
            case UDINT:  return toLong(raw);
            case REAL:   return toFloat(raw);
            case LREAL:  return toDouble(raw);
            case BYTE:   return (byte) (toInt(raw) & 0xFF);
            case STRING: return raw;
            default:     return raw;
        }
    }

    private boolean toBool(String s) {
        String t = s.trim();
        if ("1".equals(t) || "true".equalsIgnoreCase(t) || "TRUE".equals(t)) return true;
        if ("0".equals(t) || "false".equalsIgnoreCase(t) || "FALSE".equals(t)) return false;
        try {
            return Double.parseDouble(t) != 0;
        } catch (NumberFormatException ignored) {
            return Boolean.parseBoolean(t);
        }
    }

    private int toInt(String s) {
        try {
            return (int) Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("无法解析为整数: " + s);
        }
    }

    private long toLong(String s) {
        return (long) Double.parseDouble(s.trim());
    }

    private float toFloat(String s) {
        return Float.parseFloat(s.trim());
    }

    private double toDouble(String s) {
        return Double.parseDouble(s.trim());
    }
}
