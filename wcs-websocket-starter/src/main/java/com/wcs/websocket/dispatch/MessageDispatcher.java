package com.wcs.websocket.dispatch;

import com.wcs.websocket.core.WebSocketSession;
import com.wcs.websocket.dispatch.annotation.WsAction;
import com.wcs.websocket.dispatch.annotation.WsModule;
import com.wcs.websocket.manage.SubscriptionManager;
import com.wcs.websocket.manage.WebSocketSessionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 消息分发器。职责：
 * <ul>
 *   <li>内置处理 <b>ping</b> / <b>sub</b> / <b>unsub</b> 基础动作</li>
 *   <li>扫描所有带 {@code @WsModule + @WsAction} 的 Bean，将自定义 action 路由到对应方法</li>
 *   <li>会话断开时清理该会话的所有订阅</li>
 * </ul>
 */
public class MessageDispatcher implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(MessageDispatcher.class);

    /** action → { bean, method } 映射 */
    private final Map<String, MethodInvoker> actionHandlers = new ConcurrentHashMap<>();

    private final WebSocketSessionManager sessionManager;
    private final SubscriptionManager subscriptionManager;
    private final ApplicationContext applicationContext;

    public MessageDispatcher(WebSocketSessionManager sessionManager,
                             SubscriptionManager subscriptionManager,
                             ApplicationContext applicationContext) {
        this.sessionManager = sessionManager;
        this.subscriptionManager = subscriptionManager;
        this.applicationContext = applicationContext;
    }

    /** 在所有单例 Bean 初始化完成后扫描并注册 @WsAction 方法 */
    @Override
    public void afterSingletonsInstantiated() {
        Map<String, Object> beans = applicationContext.getBeansWithAnnotation(WsModule.class);
        for (Object bean : beans.values()) {
            Class<?> clazz = bean.getClass();
            WsModule module = clazz.getAnnotation(WsModule.class);
            String moduleName = module.value();

            for (Method method : clazz.getDeclaredMethods()) {
                WsAction action = method.getAnnotation(WsAction.class);
                if (action == null) continue;

                String fullAction = moduleName + ":" + action.value();
                MethodInvoker invoker = new MethodInvoker(bean, method);

                if (actionHandlers.putIfAbsent(fullAction, invoker) != null) {
                    log.warn("重复的 action 注册: {} (类: {})", fullAction, clazz.getName());
                } else {
                    log.debug("注册 action: {} → {}", fullAction, clazz.getSimpleName() + "." + method.getName());
                }
            }
        }
        log.info("WebSocket 消息分发器初始化完成，共 {} 个 action", actionHandlers.size());
    }

    /** 分发消息 */
    public void dispatch(WebSocketSession session, Message message) {
        String action = message.getAction();
        if (action == null || action.isEmpty()) {
            sendError(session, message, 400, "action is required");
            return;
        }

        switch (action) {
            case "ping":
                handlePing(session, message);
                break;
            case "pong":
                // 客户端 pong，服务端无需处理
                break;
            case "sub":
                handleSubscribe(session, message);
                break;
            case "unsub":
                handleUnsubscribe(session, message);
                break;
            default:
                handleCustomAction(session, message, action);
        }
    }

    /** 会话断开时清理 */
    public void onSessionClosed(WebSocketSession session) {
        subscriptionManager.unsubscribeAll(session.getId());
    }

    // ==================== 内置处理器 ====================

    private void handlePing(WebSocketSession session, Message message) {
        session.send(new Message("pong", message.getSeq(), 0, null));
    }

    private void handleSubscribe(WebSocketSession session, Message message) {
        String topic = extractTopic(message);
        if (topic == null) {
            sendError(session, message, 400, "topic is required");
            return;
        }
        subscriptionManager.subscribe(session.getId(), topic);
        session.send(new Message("res", message.getSeq(), 0,
                "subscribed to " + topic + " (total: " + subscriptionManager.subscriberCount(topic) + ")"));
        log.info("会话 {} 订阅主题: {}", session.getId(), topic);
    }

    private void handleUnsubscribe(WebSocketSession session, Message message) {
        String topic = extractTopic(message);
        if (topic == null) {
            sendError(session, message, 400, "topic is required");
            return;
        }
        subscriptionManager.unsubscribe(session.getId(), topic);
        session.send(new Message("res", message.getSeq(), 0, "unsubscribed from " + topic));
        log.info("会话 {} 取消订阅: {}", session.getId(), topic);
    }

    private void handleCustomAction(WebSocketSession session, Message message, String action) {
        MethodInvoker invoker = actionHandlers.get(action);
        if (invoker != null) {
            try {
                invoker.invoke(session, message);
            } catch (Exception e) {
                log.error("处理 action [{}] 异常", action, e);
                sendError(session, message, 500, "internal error: " + e.getMessage());
            }
        } else {
            sendError(session, message, 404, "unknown action: " + action);
        }
    }

    // ==================== 工具方法 ====================

    private String extractTopic(Message message) {
        if (message.getData() instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> data = (Map<String, Object>) message.getData();
            Object topic = data.get("topic");
            return topic instanceof String ? (String) topic : null;
        }
        return null;
    }

    private void sendError(WebSocketSession session, Message request, int code, String msg) {
        session.send(new Message("res", request != null ? request.getSeq() : null, code, msg));
    }

    /** 反射调用封装 */
    static class MethodInvoker {
        private final Object bean;
        private final Method method;

        MethodInvoker(Object bean, Method method) {
            this.bean = bean;
            this.method = method;
            this.method.setAccessible(true);
        }

        void invoke(WebSocketSession session, Message message) throws Exception {
            Class<?>[] paramTypes = method.getParameterTypes();
            if (paramTypes.length == 0) {
                method.invoke(bean);
            } else if (paramTypes.length == 1) {
                if (paramTypes[0] == WebSocketSession.class) {
                    method.invoke(bean, session);
                } else {
                    method.invoke(bean, message);
                }
            } else {
                method.invoke(bean, session, message);
            }
        }
    }
}