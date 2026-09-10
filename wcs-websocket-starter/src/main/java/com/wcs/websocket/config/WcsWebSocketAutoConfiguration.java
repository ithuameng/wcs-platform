package com.wcs.websocket.config;

import com.wcs.websocket.core.WebSocketServer;
import com.wcs.websocket.dispatch.MessageDispatcher;
import com.wcs.websocket.manage.SubscriptionManager;
import com.wcs.websocket.manage.WebSocketSessionManager;
import com.wcs.websocket.properties.WebSocketProperties;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

/**
 * WebSocket Starter 自动配置。
 *
 * <p>在 application.yml 中通过 {@code wcs.websocket.enabled=false} 可关闭。</p>
 *
 * <pre>{@code
 * wcs:
 *   websocket:
 *     enabled: true
 *     port: 9090
 *     path: /ws
 *     reader-idle-time: 60
 * }</pre>
 */
@AutoConfiguration
@ConditionalOnClass(io.netty.channel.Channel.class)
@ConditionalOnProperty(prefix = "wcs.websocket", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(WebSocketProperties.class)
public class WcsWebSocketAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(WcsWebSocketAutoConfiguration.class);

    @PostConstruct
    public void init() {
        log.info("WCS WebSocket Starter 自动配置已加载");
    }

    @Bean
    public WebSocketSessionManager webSocketSessionManager() {
        return new WebSocketSessionManager();
    }

    @Bean
    public SubscriptionManager subscriptionManager(WebSocketSessionManager sessionManager) {
        return new SubscriptionManager(sessionManager);
    }

    @Bean
    public MessageDispatcher messageDispatcher(WebSocketSessionManager sessionManager,
                                                SubscriptionManager subscriptionManager,
                                                ApplicationContext applicationContext) {
        return new MessageDispatcher(sessionManager, subscriptionManager, applicationContext);
    }

    @Bean(initMethod = "start", destroyMethod = "stop")
    public WebSocketServer webSocketServer(WebSocketProperties properties,
                                           WebSocketSessionManager sessionManager,
                                           SubscriptionManager subscriptionManager,
                                           MessageDispatcher dispatcher) {
        return new WebSocketServer(properties, sessionManager, subscriptionManager, dispatcher);
    }
}