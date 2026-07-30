package com.warehouse.wcs.agv;

import com.warehouse.wcs.config.RcsApiConfig;
import com.warehouse.wcs.utils.HttpClientUtils;
import com.warehouse.wcs.spi.AgvDriver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 生产环境 AGV 驱动：通过 HTTP 对接真实 RCS 系统。
 * <p>
 * 将 StepExecutor 中原有的 RcsApiConfig + HttpClientUtils 逻辑内聚到此。
 * 当 simulation 模式未启用时自动激活，simulation 模式启用时自动禁用。
 */
@Primary
@Component
@ConditionalOnProperty(prefix = "wcs.simulation", name = "enabled", havingValue = "false", matchIfMissing = true)
public class HttpAgvDriver implements AgvDriver {

    private static final Logger log = LoggerFactory.getLogger(HttpAgvDriver.class);

    private final RcsApiConfig rcsApiConfig;

    public HttpAgvDriver(RcsApiConfig rcsApiConfig) {
        this.rcsApiConfig = rcsApiConfig;
    }

    @Override
    public String dispatchTask(String requestData) {
        if (!isEnabled()) {
            log.info("[HttpAgvDriver] RCS 未启用，跳过任务下发");
            return null;
        }
        log.info("[HttpAgvDriver] 下发AGV任务: {}", requestData);
        try {
            String rspBody = HttpClientUtils.sendPost(
                    rcsApiConfig.getIp(), rcsApiConfig.getPort(),
                    rcsApiConfig.getRcsAddOrderUrl(), requestData, rcsApiConfig.getTimeOut());
            log.info("[HttpAgvDriver] RCS响应: {}", rspBody);
            return rspBody;
        } catch (Exception e) {
            log.error("[HttpAgvDriver] RCS下发失败: {}", e.getMessage(), e);
            throw new RuntimeException("RCS任务下发失败: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean cancelTask(String batchNumber) {
        if (!isEnabled()) {
            return false;
        }
        log.info("[HttpAgvDriver] 取消AGV任务: {}", batchNumber);
        try {
            String cancelBody = String.format("{\"batchNumber\":\"%s\"}", batchNumber);
            String rspBody = HttpClientUtils.sendPost(
                    rcsApiConfig.getIp(), rcsApiConfig.getPort(),
                    rcsApiConfig.getRcsCancelOrderUrl(), cancelBody, rcsApiConfig.getTimeOut());
            log.info("[HttpAgvDriver] 取消响应: {}", rspBody);
            return true;
        } catch (Exception e) {
            log.error("[HttpAgvDriver] 取消任务失败: {}", e.getMessage(), e);
            return false;
        }
    }

    @Override
    public boolean isEnabled() {
        Boolean enabled = rcsApiConfig.getEnabled();
        return enabled != null && enabled && rcsApiConfig.getIp() != null && !rcsApiConfig.getIp().isEmpty();
    }
}
