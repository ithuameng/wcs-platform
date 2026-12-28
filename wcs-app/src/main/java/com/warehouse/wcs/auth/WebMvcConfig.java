package com.warehouse.wcs.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC 配置：注册 JWT 登录拦截器与桌面端更新包静态目录。
 *
 * - 拦截所有 /api/**（前端经 vite/nginx 代理同源访问）；
 * - 放行登录接口与 /api/wms/**（WMS 下发/查询接口由外部系统调用，走 ApiLogAspect 留痕，不要求 token）；
 *   /api 前缀外的 /rcsTaskResultBack、/rcsLoadUnLoadPermission 等 RCS 回调天然不拦截；
 * - /actuator 健康检查不在 /api 前缀下，天然不拦截；
 * - /api/sse/stream 会被拦截，前端 EventSource 通过 ?token= 传 token（见 JwtInterceptor）；
 * - /desktop-updates/** 为 electron-updater generic 更新源（latest.yml / Setup.exe / blockmap），
 *   不在 /api 前缀下，无需登录即可下载。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtUtils jwtUtils;

    /** 桌面端更新包目录（相对后端运行目录或绝对路径） */
    @Value("${app.desktop-update.dir:./desktop-updates}")
    private String desktopUpdateDir;

    public WebMvcConfig(JwtUtils jwtUtils) {
        this.jwtUtils = jwtUtils;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new JwtInterceptor(jwtUtils))
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/login", "/api/wms/**");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String dir = desktopUpdateDir == null ? "./desktop-updates" : desktopUpdateDir.trim().replace("\\", "/");
        if (!dir.startsWith("file:")) {
            dir = "file:" + dir;
        }
        if (!dir.endsWith("/")) {
            dir += "/";
        }
        registry.addResourceHandler("/desktop-updates/**")
                .addResourceLocations(dir)
                .setCachePeriod(0);
    }
}
