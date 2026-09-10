package com.wcs.websocket.core;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 心跳检测处理器。当连接超过 readerIdleTime 未收到任何数据时，主动关闭连接。
 * 客户端需定期发送 ping 消息（应用层心跳）来保活。
 */
@ChannelHandler.Sharable
public class HeartbeatHandler extends ChannelInboundHandlerAdapter {

    private static final Logger log = LoggerFactory.getLogger(HeartbeatHandler.class);

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) {
        if (evt instanceof IdleStateEvent) {
            IdleStateEvent event = (IdleStateEvent) evt;
            if (event.state() == IdleState.READER_IDLE) {
                String addr = ctx.channel().remoteAddress() != null
                        ? ctx.channel().remoteAddress().toString() : "unknown";
                log.warn("心跳超时，关闭连接: {}", addr);
                ctx.close();
                return;
            }
        }
        ctx.fireUserEventTriggered(evt);
    }
}