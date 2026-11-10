package com.warehouse.wcs.context;

/**
 * 当前登录用户上下文（ThreadLocal）。
 *
 * - JwtInterceptor 认证成功后写入用户名，请求结束（afterCompletion）清理，防止线程池串号；
 * - MyMetaObjectHandler 填充 create_by/update_by、审计切面记录操作人都从这里取；
 * - 非用户请求（定时任务、WMS/RCS 回调、调度线程）取不到值，统一回退 "system"。
 */
public final class UserContext {

    private static final ThreadLocal<String> CURRENT_USER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(String username) {
        CURRENT_USER.set(username);
    }

    /** 当前登录用户名；未登录（系统内部任务）返回 system */
    public static String get() {
        String u = CURRENT_USER.get();
        return (u == null || u.isBlank()) ? "system" : u;
    }

    public static void clear() {
        CURRENT_USER.remove();
    }
}
