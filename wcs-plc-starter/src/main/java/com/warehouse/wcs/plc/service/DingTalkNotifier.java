package com.warehouse.wcs.plc.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 钉钉机器人推送服务
 *
 * <p>发送逻辑的唯一实现，两个使用方：
 * <ul>
 *   <li>{@code DingTalkActionExecutor}：规则引擎动作（token 配在每条规则的 actionConfig）；</li>
 *   <li>{@code DeviceOfflineAlarmListener}：设备离线/恢复通知（token 配在 yml 全局）。</li>
 * </ul>
 *
 * <p>客户端带 5s 超时：推送若在轮询/规则线程内执行，不能被慢 HTTP 卡死。
 * 钉钉协议 HTTP 200 不代表送达，必须校验 errcode=0。
 */
@Service
@ConditionalOnProperty(prefix = "wcs.plc.dingtalk", name = "enabled", havingValue = "true")
public class DingTalkNotifier {

    private static final Logger log = LoggerFactory.getLogger(DingTalkNotifier.class);

    private static final String OAPI_URL = "https://oapi.dingtalk.com/robot/send?access_token=";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /** 带超时的客户端 */
    private final RestTemplate restTemplate;

    /** 全局机器人凭证（设备离线通知用；规则动作的 token 配在规则 actionConfig 里，不取这里） */
    @Value("${wcs.plc.dingtalk.access-token:}")
    private String globalAccessToken;

    @Value("${wcs.plc.dingtalk.secret:}")
    private String globalSecret;

    public DingTalkNotifier() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(5000);
        this.restTemplate = new RestTemplate(factory);
    }

    /** 全局 token 是否已配置（未配置则设备离线通知跳过钉钉推送，只落告警表） */
    public boolean isGlobalConfigured() {
        return globalAccessToken != null && !globalAccessToken.trim().isEmpty();
    }

    /**
     * 推送文本消息到指定机器人。
     *
     * @param accessToken 机器人 access_token（必填）
     * @param secret      加签密钥（关键词/IP白名单安全模式可传 null）
     * @param message     文本内容（自定义关键词模式下需包含关键词）
     * @param atMobiles   被@手机号列表（可 null）
     * @throws RuntimeException 推送失败或钉钉返回非 0 errcode
     */
    public void sendText(String accessToken, String secret, String message, List<String> atMobiles) {
        if (accessToken == null || accessToken.trim().isEmpty()) {
            throw new IllegalArgumentException("钉钉 accessToken 为空");
        }
        Map<String, Object> body = new HashMap<>();
        Map<String, Object> text = new HashMap<>();
        text.put("content", message);
        body.put("msgtype", "text");
        body.put("text", text);
        if (atMobiles != null && !atMobiles.isEmpty()) {
            Map<String, Object> at = new HashMap<>();
            at.put("atMobiles", new ArrayList<>(atMobiles));
            at.put("isAtAll", false);
            body.put("at", at);
        }
        try {
            String url = OAPI_URL + accessToken.trim();
            if (secret != null && !secret.trim().isEmpty()) {
                url += "&" + sign(secret.trim());
            }
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<String> entity = new HttpEntity<>(OBJECT_MAPPER.writeValueAsString(body), headers);
            ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);

            // 钉钉协议：errcode=0 才算成功，HTTP 200 不代表送达
            Map<String, Object> resp = OBJECT_MAPPER.readValue(response.getBody(), Map.class);
            int errcode = resp.get("errcode") != null ? ((Number) resp.get("errcode")).intValue() : -1;
            if (errcode != 0) {
                throw new RuntimeException("钉钉返回 errcode=" + errcode + ", errmsg=" + resp.get("errmsg"));
            }
            log.info("钉钉推送成功: {}", message);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("钉钉推送失败: " + e.getMessage(), e);
        }
    }

    /** 用全局凭证推送（设备离线通知专用） */
    public void sendTextWithGlobalToken(String message) {
        sendText(globalAccessToken, globalSecret, message, null);
    }

    /**
     * 钉钉加签：timestamp + "\n" + secret 作数据、secret 作 key 做 HmacSHA256，
     * 结果 Base64 后 URL 编码，拼成 &timestamp=xxx&sign=xxx
     */
    private String sign(String secret) throws Exception {
        long timestamp = System.currentTimeMillis();
        String stringToSign = timestamp + "\n" + secret;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] signData = mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8));
        String sign = URLEncoder.encode(Base64.getEncoder().encodeToString(signData), StandardCharsets.UTF_8);
        return "timestamp=" + timestamp + "&sign=" + sign;
    }
}
