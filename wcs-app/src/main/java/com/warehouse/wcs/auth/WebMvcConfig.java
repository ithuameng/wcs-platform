package com.warehouse.wcs.auth;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC 配置：注册 JWT 登录拦截器
 *
 * - 拦截所有 /api/**（前端经 vite/nginx 代理同源访问）；
 * - 放行登录/注册接口与 /api/wms/**（WMS 下发/查询接口由外部系统调用，走 ApiLogAspect 留痕，不要求 token）；
 *   /api 前缀外的 /rcsTaskResultBack、/rcsLoadUnLoadPermission 等 RCS 回调天然不拦截；
 * - /actuator 健康检查不在 /api 前缀下，天然不拦截；
 * - /api/sse/stream 会被拦截，前端 EventSource 通过 ?token= 传 token（见 JwtInterceptor）。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtUtils jwtUtils;

    public WebMvcConfig(JwtUtils jwtUtils) {
        this.jwtUtils = jwtUtils;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new JwtInterceptor(jwtUtils))
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/login", "/api/auth/register", "/api/wms/**");
    }
}
