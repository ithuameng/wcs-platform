package com.wcs.websocket.core;

import com.wcs.websocket.dispatch.Message;
import com.wcs.websocket.dispatch.MessageDispatcher;
import com.wcs.websocket.manage.WebSocketSessionManager;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import io.netty.handler.codec.http.websocketx.PingWebSocketFrame;
import io.netty.handler.codec.http.websocketx.PongWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * WebSocket 业务处理器。负责：
 * 1. 连接建立时注册会话
 * 2. 收到文本帧时解析 JSON → 分发到 MessageDispatcher
 * 3. 连接关闭时清理会话和订阅
 */
@ChannelHandler.Sharable
public class WebSocketServerHandler extends SimpleChannelInboundHandler<Object> {

    private static final Logger log = LoggerFactory.getLogger(WebSocketServerHandler.class);

    private final WebSocketSessionManager sessionManager;
    private final MessageDispatcher dispatcher;

    public WebSocketServerHandler(WebSocketSessionManager sessionManager, MessageDispatcher dispatcher) {
        this.sessionManager = sessionManager;
        this.dispatcher = dispatcher;
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        sessionManager.register(ctx.channel());
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Object msg) {
        if (msg instanceof TextWebSocketFrame) {
            handleTextFrame(ctx, (TextWebSocketFrame) msg);
        } else if (msg instanceof PingWebSocketFrame) {
            ctx.writeAndFlush(new PongWebSocketFrame());
        } else if (msg instanceof CloseWebSocketFrame) {
            ctx.close();
        }
    }

    private void handleTextFrame(ChannelHandlerContext ctx, TextWebSocketFrame frame) {
        String text = frame.text();
        if (text == null || text.isEmpty()) return;

        Message message = Message.fromJson(text);
        if (message == null) {
            log.warn("收到非法消息: {}", text);
            return;
        }

        WebSocketSession session = sessionManager.getByChannel(ctx.channel());
        if (session == null) return;

        dispatcher.dispatch(session, message);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        WebSocketSession session = sessionManager.unregister(ctx.channel());
        if (session != null) {
            dispatcher.onSessionClosed(session);
        }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("连接异常: {}", ctx.channel().remoteAddress(), cause);
        ctx.close();
    }
}