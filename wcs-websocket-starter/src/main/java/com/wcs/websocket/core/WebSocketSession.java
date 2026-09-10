package com.wcs.websocket.core;

import com.wcs.websocket.dispatch.Message;
import io.netty.channel.Channel;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebSocket 会话封装，隐藏 Netty Channel 细节
 */
public class WebSocketSession {

    private final Channel channel;
    private final String id;
    private final Map<String, Object> attributes;
    private final long creationTime;

    public WebSocketSession(Channel channel) {
        this.channel = channel;
        this.id = channel.id().asLongText();
        this.attributes = new ConcurrentHashMap<>();
        this.creationTime = System.currentTimeMillis();
    }

    /** 发送 JSON 消息 */
    public void send(Message message) {
        if (channel.isActive()) {
            channel.writeAndFlush(new TextWebSocketFrame(Message.toJson(message)));
        }
    }

    /** 发送原始文本 */
    public void sendRaw(String text) {
        if (channel.isActive()) {
            channel.writeAndFlush(new TextWebSocketFrame(text));
        }
    }

    /** 关闭连接 */
    public void close() {
        if (channel.isActive()) {
            channel.close();
        }
    }

    /** 判断是否活跃 */
    public boolean isActive() {
        return channel.isActive();
    }

    /** 获取远程地址 */
    public String getRemoteAddress() {
        InetSocketAddress addr = (InetSocketAddress) channel.remoteAddress();
        return addr != null ? addr.getHostString() + ":" + addr.getPort() : "unknown";
    }

    /** 设置附加属性 */
    public void setAttribute(String key, Object value) {
        attributes.put(key, value);
    }

    /** 获取附加属性 */
    @SuppressWarnings("unchecked")
    public <T> T getAttribute(String key) {
        return (T) attributes.get(key);
    }

    /** 移除附加属性 */
    public void removeAttribute(String key) {
        attributes.remove(key);
    }

    // === Getters ===

    public Channel getChannel() { return channel; }
    public String getId() { return id; }
    public long getCreationTime() { return creationTime; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WebSocketSession)) return false;
        return id.equals(((WebSocketSession) o).id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "Session{" + "id='" + id + '\'' + ", addr=" + getRemoteAddress() + '}';
    }
}