package com.warehouse.wcs.sse;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * SSE 框架自动装配 —— 引入 wcs-sse 依赖即自动注册以下能力：
 * <ul>
 *   <li>{@link SseHub}：连接管理 / 心跳 / 广播核心；</li>
 *   <li>{@link SsePushService}：业务发布门面；</li>
 *   <li>{@link SseController}：{@code GET /sse/stream} 连接端点。</li>
 * </ul>
 *
 * <p>可通过 {@code wcs.sse.*} 配置（见 {@link SseProperties}）。
 * 宿主项目无需任何额外配置或包扫描（本模块全部通过本配置类注册）。
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "wcs.sse", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(SseProperties.class)
public class SseAutoConfiguration {

    @Bean
    public SseHub sseHub(ObjectMapper objectMapper, SseProperties properties) {
        return new SseHub(objectMapper, properties);
    }

    @Bean
    public SsePushService ssePushService(SseHub sseHub) {
        return new SsePushService(sseHub);
    }

    @Bean
    public SseController sseController(SseHub sseHub) {
        return new SseController(sseHub);
    }
}
