package com.warehouse.wcs.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 服务更新（页面上传 jar 包 → 原子替换 → 自动重启）配置
 *
 * <p>对应 application.yml 中的 upload 段：
 * <pre>
 * upload:
 *   enabled: true
 *   name: wcs-app.jar
 *   jar-dir: /opt/wcs
 *   script-path: /opt/wcs/start.sh
 * </pre>
 */
@Component
@Getter
@Setter
@ConfigurationProperties(prefix = "upload")
public class UpdateJarProperties {

    /** 是否启用服务更新功能，生产环境可置 false 关闭入口 */
    private boolean enabled = true;

    /** 期望上传的 jar 文件名，必须与实际部署的文件名完全一致 */
    private String name = "wcs-app.jar";

    /** jar 包所在目录 */
    private String jarDir = "/opt/wcs";

    /** 启停脚本路径，需支持 start|stop|restart|status */
    private String scriptPath = "/opt/wcs/start.sh";
}
