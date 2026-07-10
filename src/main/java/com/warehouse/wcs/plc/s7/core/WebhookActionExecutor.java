package com.warehouse.wcs.plc.s7.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.wcs.entity.PlcRuleEntity;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * Webhook 动作执行器（action_type=WEBHOOK）
 *
 * 把解析好的 JSON payload 以 HTTP POST（action_config 可指定 method）发往配置的 url。
 * 无需任何额外中间件，是最通用的动作出口。
 *
 * action_config 示例：{"url":"http://host:port/api/plc-hook","method":"POST"}
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class WebhookActionExecutor implements PlcRuleActionExecutor {

    private static final Logger log = LoggerFactory.getLogger(WebhookActionExecutor.class);
    private static final ObjectMapper OM = new ObjectMapper();
    private static final RestTemplate RT = new RestTemplate();

    @Override
    public String getActionType() {
        return "WEBHOOK";
    }

    @Override
    public void execute(PlcRuleEntity rule, String payload, Map<String, Object> captured) {
        if (rule.getActionConfig() == null || StringUtils.isBlank(rule.getActionConfig())) {
            log.warn("WEBHOOK 动作缺少 action_config(需含 url), rule={}", rule.getRuleCode());
            return;
        }
        try {
            Map<String, Object> cfg = OM.readValue(rule.getActionConfig(), Map.class);
            String url = (String) cfg.get("url");
            if (url == null || StringUtils.isBlank(url)) {
                log.warn("WEBHOOK 动作 action_config 缺少 url, rule={}", rule.getRuleCode());
                return;
            }
            String method = (String) cfg.getOrDefault("method", "POST");
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<String> entity = new HttpEntity<>(payload, headers);
            if ("GET".equalsIgnoreCase(method)) {
                RT.getForEntity(url + (url.contains("?") ? "&" : "?") + "payload=" + payload, String.class);
            } else {
                RT.postForEntity(url, entity, String.class);
            }
            log.info("WEBHOOK 已发送 rule={} -> {}", rule.getRuleCode(), url);
        } catch (Exception e) {
            log.error("WEBHOOK 动作执行失败 rule={} : {}", rule.getRuleCode(), e.getMessage());
        }
    }
}
