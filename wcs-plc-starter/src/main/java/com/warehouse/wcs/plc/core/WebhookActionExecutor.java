package com.warehouse.wcs.plc.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.wcs.plc.entity.PlcRuleEntity;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * Webhook 动作执行器（实现 PlcRuleActionExecutor）
 *
 * 当规则引擎触发规则且 actionType 含 "WEBHOOK" 时，向外部系统推送 HTTP 请求。
 *
 * actionConfig JSON 示例：
 * {
 *   "url": "http://wms.example.com/api/alarm",
 *   "method": "POST",
 *   "headers": {"Content-Type":"application/json"},
 *   "body": "{\"device\":\"${deviceCode}\",\"rule\":\"${ruleCode}\",\"temp\":\"${temp}\"}"
 * }
 *
 * 占位符 ${别名} 会自动替换为对应条件的当前捕获值（captured）。
 */
@Component
public class WebhookActionExecutor implements PlcRuleActionExecutor {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private final RestTemplate restTemplate = new RestTemplate();

    @Override
    public String getActionType() {
        return "WEBHOOK";
    }

    @Override
    @SuppressWarnings("unchecked")
    public void execute(PlcRuleEntity rule, String payload, Map<String, Object> captured) {
        if (rule.getActionConfig() == null || rule.getActionConfig().trim().isEmpty()) {
            System.err.println("[WebhookActionExecutor] 规则 " + rule.getRuleCode() + " 缺少 actionConfig");
            return;
        }
        try {
            Map<String, Object> config = OBJECT_MAPPER.readValue(rule.getActionConfig(), Map.class);
            String url = (String) config.get("url");
            String method = (String) config.get("method");
            if (url == null || url.trim().isEmpty()) {
                System.err.println("[WebhookActionExecutor] 规则 " + rule.getRuleCode() + " 缺少 url");
                return;
            }
            Map<String, String> headersMap = (Map<String, String>) config.get("headers");
            String bodyTemplate = (String) config.get("body");

            url = resolvePlaceholders(url, captured);
            String body = bodyTemplate != null ? resolvePlaceholders(bodyTemplate, captured) : payload;

            HttpHeaders headers = new HttpHeaders();
            if (headersMap != null) {
                for (Map.Entry<String, String> h : headersMap.entrySet()) {
                    headers.add(h.getKey(), h.getValue());
                }
            }
            if (!headers.containsKey("Content-Type")) {
                headers.setContentType(MediaType.APPLICATION_JSON);
            }

            HttpMethod httpMethod;
            try {
                httpMethod = HttpMethod.valueOf(method != null ? method.toUpperCase() : "POST");
            } catch (IllegalArgumentException e) {
                httpMethod = HttpMethod.POST;
            }

            HttpEntity<String> entity = new HttpEntity<>(body, headers);
            ResponseEntity<String> response = restTemplate.exchange(url, httpMethod, entity, String.class);
            System.out.println("[WebhookActionExecutor] 规则 " + rule.getRuleCode()
                    + " 推送完成，HTTP " + response.getStatusCodeValue());
        } catch (Exception e) {
            System.err.println("[WebhookActionExecutor] 规则 " + rule.getRuleCode()
                    + " Webhook 推送失败: " + e.getMessage());
            throw new RuntimeException("Webhook 推送失败: " + rule.getRuleCode() + " -> " + e.getMessage(), e);
        }
    }

    private String resolvePlaceholders(String template, Map<String, Object> captured) {
        if (template == null || captured == null) {
            return template;
        }
        String result = template;
        for (Map.Entry<String, Object> entry : captured.entrySet()) {
            String placeholder = "${" + entry.getKey() + "}";
            if (result.contains(placeholder)) {
                String value = entry.getValue() != null ? String.valueOf(entry.getValue()) : "null";
                result = result.replace(placeholder, value);
            }
        }
        return result;
    }

    /** 便于前端展示的动作名称 */
    public String getActionName() {
        return "HTTP 回调";
    }
}
