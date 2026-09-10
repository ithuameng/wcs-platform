package com.wcs.websocket.manage;

import com.wcs.websocket.core.WebSocketSession;
import io.netty.channel.Channel;
import io.netty.channel.ChannelId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebSocket 会话管理器，维护所有活跃连接。
 * 线程安全，支持并发注册/注销/遍历推送。
 */
public class WebSocketSessionManager {

    private static final Logger log = LoggerFactory.getLogger(WebSocketSessionManager.class);

    /** sessionId -> Session */
    private final ConcurrentHashMap<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    /** ChannelId -> sessionId（快速反向查找） */
    private final ConcurrentHashMap<ChannelId, String> channelIndex = new ConcurrentHashMap<>();

    /** 注册新会话 */
    public WebSocketSession register(Channel channel) {
        WebSocketSession session = new WebSocketSession(channel);
        sessions.put(session.getId(), session);
        channelIndex.put(channel.id(), session.getId());
        log.info("会话接入: {} (当前在线: {})", session.getRemoteAddress(), sessions.size());
        return session;
    }

    /** 注销会话 */
    public WebSocketSession unregister(Channel channel) {
        String sessionId = channelIndex.remove(channel.id());
        if (sessionId != null) {
            WebSocketSession session = sessions.remove(sessionId);
            if (session != null) {
                log.info("会话离开: {} (当前在线: {})", session.getRemoteAddress(), sessions.size());
            }
            return session;
        }
        return null;
    }

    /** 根据 Channel 获取会话 */
    public WebSocketSession getByChannel(Channel channel) {
        String sessionId = channelIndex.get(channel.id());
        return sessionId != null ? sessions.get(sessionId) : null;
    }

    /** 根据 sessionId 获取会话 */
    public WebSocketSession getById(String sessionId) {
        return sessions.get(sessionId);
    }

    /** 获取所有活跃会话 */
    public Collection<WebSocketSession> getAll() {
        return sessions.values();
    }

    /** 当前在线数 */
    public int count() {
        return sessions.size();
    }

    /** 向所有会话广播消息 */
    public void broadcast(Object data) {
        sessions.values().forEach(s -> s.sendRaw(data instanceof String ? (String) data : data.toString()));
    }

    /** 清理所有会话 */
    public void clear() {
        sessions.values().forEach(WebSocketSession::close);
        sessions.clear();
        channelIndex.clear();
        log.info("所有会话已清理");
    }
}