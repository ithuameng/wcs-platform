package com.wcs.websocket.dispatch.annotation;

import java.lang.annotation.*;

/**
 * 标注 WebSocket 消息处理模块
 *
 * <pre>{@code
 * @Component
 * @WsModule("plc")
 * public class PlcHandler {
 *     @WsAction("subscribe")
 *     public void handle(WebSocketSession session, Message message) { ... }
 * }
 * }</pre>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface WsModule {
    /** 模块名，与 @WsAction 的 value 拼接为完整 action，如 "plc:subscribe" */
    String value();
}