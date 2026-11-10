package com.warehouse.wcs.auth;

import com.warehouse.wcs.context.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * JWT 登录拦截器
 *
 * - 拦截 /api/**，放行 /api/auth/login（WebMvcConfig 注册时排除）；
 * - token 来源：请求头 Authorization: Bearer xxx；SSE（EventSource 无法带请求头）
 *   允许从 query 参数 ?token=xxx 获取；
 * - 校验通过后写入 UserContext 供审计字段填充与审计切面使用，
 *   afterCompletion 必须清理，防止 Tomcat 线程池复用导致串号。
 */
public class JwtInterceptor implements HandlerInterceptor {

    private final JwtUtils jwtUtils;

    public JwtInterceptor(JwtUtils jwtUtils) {
        this.jwtUtils = jwtUtils;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        // 预检请求直接放行
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }

        String token = extractToken(request);
        String username = token != null ? jwtUtils.validate(token) : null;
        if (username == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"success\":false,\"code\":401,\"message\":\"未登录或登录已过期\"}");
            return false;
        }

        UserContext.set(username);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception ex) {
        UserContext.clear();
    }

    /** token：优先 Authorization: Bearer，其次 query 参数 token（SSE 场景） */
    private String extractToken(HttpServletRequest request) {
        String auth = request.getHeader("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7).trim();
        }
        String query = request.getParameter("token");
        return (query != null && !query.isBlank()) ? query.trim() : null;
    }
}
