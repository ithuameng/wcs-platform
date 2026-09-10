package com.wcs.websocket.dispatch.annotation;

import java.lang.annotation.*;

/**
 * 标注处理方法，与 @WsModule 配合使用。
 * 完整 action 为 "module:action"。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface WsAction {
    /** 动作名 */
    String value();
}