package com.warehouse.wcs.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.system.ApplicationHome;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.File;
import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;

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

    private static final Logger log = LoggerFactory.getLogger(WebMvcConfig.class);

    private final JwtUtils jwtUtils;

    /** 桌面端更新包目录（相对路径以 jar 所在目录为基准；绝对路径按原样使用） */
    @Value("${app.desktop-update.dir:desktop-updates}")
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
        String location = resolveDesktopUpdateLocation();
        log.info("桌面端更新包目录: {}", location);
        registry.addResourceHandler("/desktop-updates/**")
                .addResourceLocations(location)
                .setCachePeriod(0);
    }

    /**
     * 解析更新包目录：相对路径基于程序 jar 所在目录（IDE 运行时基于当前工作目录），
     * 绝对路径直接使用，返回 Spring 资源定位器所需的 file:.../ 形式。
     */
    private String resolveDesktopUpdateLocation() {
        String configured = desktopUpdateDir == null ? "" : desktopUpdateDir.trim().replace("\\", "/");
        if (configured.isEmpty()) {
            configured = "desktop-updates";
        }
        Path dir;
        if (configured.startsWith("file:")) {
            try {
                dir = Paths.get(URI.create(configured));
            } catch (Exception e) {
                dir = Paths.get(configured.substring("file:".length()));
            }
        } else {
            Path p = Paths.get(configured);
            if (p.isAbsolute()) {
                dir = p;
            } else {
                dir = resolveAppBaseDir().resolve(p);
            }
        }
        String location = dir.toAbsolutePath().normalize().toUri().toString();
        if (!location.endsWith("/")) {
            location += "/";
        }
        return location;
    }

    /** 程序 jar 所在目录；开发态（classes 目录）回退到当前工作目录 */
    private Path resolveAppBaseDir() {
        try {
            File source = new ApplicationHome(WebMvcConfig.class).getSource();
            if (source != null
                    && source.isFile()
                    && source.getName().toLowerCase().endsWith(".jar")) {
                File parent = source.getParentFile();
                if (parent != null) {
                    return parent.toPath();
                }
            }
        } catch (Exception ignored) {
            // 获取代码位置失败时回退到工作目录
        }
        return Paths.get(System.getProperty("user.dir", "."));
    }
}
