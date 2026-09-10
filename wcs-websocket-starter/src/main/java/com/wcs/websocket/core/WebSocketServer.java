package com.wcs.websocket.core;

import com.wcs.websocket.dispatch.MessageDispatcher;
import com.wcs.websocket.manage.SubscriptionManager;
import com.wcs.websocket.manage.WebSocketSessionManager;
import com.wcs.websocket.properties.WebSocketProperties;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.extensions.compression.WebSocketServerCompressionHandler;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.logging.LogLevel;
import io.netty.handler.logging.LoggingHandler;
import io.netty.handler.timeout.IdleStateHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;

import java.util.concurrent.TimeUnit;

/**
 * Netty WebSocket 服务器。负责启动/停止，持有所有共享 Handler。
 */
public class WebSocketServer implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(WebSocketServer.class);

    private final WebSocketProperties properties;
    private final WebSocketSessionManager sessionManager;
    private final SubscriptionManager subscriptionManager;
    private final MessageDispatcher dispatcher;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel serverChannel;

    /** 共享 Handler（@Sharable 可复用） */
    private final HeartbeatHandler heartbeatHandler = new HeartbeatHandler();

    public WebSocketServer(WebSocketProperties properties,
                           WebSocketSessionManager sessionManager,
                           SubscriptionManager subscriptionManager,
                           MessageDispatcher dispatcher) {
        this.properties = properties;
        this.sessionManager = sessionManager;
        this.subscriptionManager = subscriptionManager;
        this.dispatcher = dispatcher;
    }

    /** 启动服务器（阻塞直到绑定成功） */
    public void start() throws InterruptedException {
        bossGroup = new NioEventLoopGroup(properties.getBossThreads());
        workerGroup = new NioEventLoopGroup(properties.getWorkerThreads());

        WebSocketServerHandler wsHandler = new WebSocketServerHandler(sessionManager, dispatcher);

        ServerBootstrap bootstrap = new ServerBootstrap();
        bootstrap.group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .option(ChannelOption.SO_BACKLOG, properties.getBacklog())
                .childOption(ChannelOption.SO_KEEPALIVE, properties.isTcpKeepalive())
                .handler(new LoggingHandler(WebSocketServer.class, LogLevel.DEBUG))
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ChannelPipeline p = ch.pipeline();

                        // HTTP 编解码（WebSocket 握手阶段使用）
                        p.addLast(new HttpServerCodec());
                        p.addLast(new HttpObjectAggregator(properties.getMaxFrameSize()));

                        // WebSocket 压缩（可选）
                        if (properties.isCompressionEnabled()) {
                            p.addLast(new WebSocketServerCompressionHandler());
                        }

                        // WebSocket 协议处理器：处理握手、关闭帧、ping/pong
                        p.addLast(new WebSocketServerProtocolHandler(
                                properties.getPath(), null, true, properties.getMaxFrameSize()));

                        // 空闲检测
                        p.addLast(new IdleStateHandler(
                                properties.getReaderIdleTime(),
                                properties.getWriterIdleTime(),
                                properties.getAllIdleTime(),
                                TimeUnit.SECONDS));

                        // 心跳超时处理
                        p.addLast(heartbeatHandler);

                        // 业务处理
                        p.addLast(wsHandler);
                    }
                });

        serverChannel = bootstrap.bind(properties.getPort()).sync().channel();
        log.info("WebSocket 服务启动成功 → ws://0.0.0.0:{}{}", properties.getPort(), properties.getPath());
    }

    /** 停止服务器 */
    public void stop() {
        if (serverChannel != null) {
            serverChannel.close();
        }
        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
        sessionManager.clear();
        log.info("WebSocket 服务已停止");
    }

    @Override
    public void destroy() {
        stop();
    }
}