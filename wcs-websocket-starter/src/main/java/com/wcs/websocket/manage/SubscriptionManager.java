package com.wcs.websocket.manage;

import com.wcs.websocket.core.WebSocketSession;
import com.wcs.websocket.dispatch.Message;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * 主题订阅管理器，维护 topic → 会话 的订阅关系。
 * 支持按主题推送、断连自动清理。
 */
public class SubscriptionManager {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionManager.class);

    /** topic -> 订阅该 topic 的 sessionId 集合 */
    private final ConcurrentHashMap<String, Set<String>> topicSubscribers = new ConcurrentHashMap<>();

    /** sessionId -> 该 session 订阅的 topic 集合（用于断连清理） */
    private final ConcurrentHashMap<String, Set<String>> sessionTopics = new ConcurrentHashMap<>();

    /** sessionId -> WebSocketSession 引用 */
    private final WebSocketSessionManager sessionManager;

    public SubscriptionManager(WebSocketSessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    /** 订阅主题 */
    public void subscribe(String sessionId, String topic) {
        if (topic == null || topic.isEmpty()) return;

        topicSubscribers.computeIfAbsent(topic, k -> new CopyOnWriteArraySet<>()).add(sessionId);
        sessionTopics.computeIfAbsent(sessionId, k -> new CopyOnWriteArraySet<>()).add(topic);

        log.debug("会话 {} 订阅主题: {}", sessionId, topic);
    }

    /** 取消订阅 */
    public void unsubscribe(String sessionId, String topic) {
        if (topic == null || topic.isEmpty()) return;

        Set<String> subscribers = topicSubscribers.get(topic);
        if (subscribers != null) {
            subscribers.remove(sessionId);
            if (subscribers.isEmpty()) {
                topicSubscribers.remove(topic);
            }
        }

        Set<String> topics = sessionTopics.get(sessionId);
        if (topics != null) {
            topics.remove(topic);
            if (topics.isEmpty()) {
                sessionTopics.remove(sessionId);
            }
        }
    }

    /** 取消所有订阅（断连时调用） */
    public void unsubscribeAll(String sessionId) {
        Set<String> topics = sessionTopics.remove(sessionId);
        if (topics != null) {
            for (String topic : topics) {
                Set<String> subscribers = topicSubscribers.get(topic);
                if (subscribers != null) {
                    subscribers.remove(sessionId);
                    if (subscribers.isEmpty()) {
                        topicSubscribers.remove(topic);
                    }
                }
            }
            log.debug("会话 {} 的所有订阅已清理", sessionId);
        }
    }

    /** 向指定主题的所有订阅者推送数据 */
    public void publish(String topic, String type, Object data) {
        Set<String> subscribers = topicSubscribers.get(topic);
        if (subscribers == null || subscribers.isEmpty()) return;

        Message pushMsg = Message.push(topic, type, data);
        for (String sessionId : subscribers) {
            WebSocketSession session = sessionManager.getById(sessionId);
            if (session != null && session.isActive()) {
                session.send(pushMsg);
            } else {
                // 会话已失效，清理该订阅
                unsubscribe(sessionId, topic);
            }
        }
    }

    /** 向指定主题的所有订阅者推送 UPDATE 类型数据 */
    public void publish(String topic, Object data) {
        publish(topic, "UPDATE", data);
    }

    /** 获取指定主题的订阅者数量 */
    public int subscriberCount(String topic) {
        Set<String> subscribers = topicSubscribers.get(topic);
        return subscribers != null ? subscribers.size() : 0;
    }

    /** 获取某会话订阅的主题数 */
    public int topicCount(String sessionId) {
        Set<String> topics = sessionTopics.get(sessionId);
        return topics != null ? topics.size() : 0;
    }
}