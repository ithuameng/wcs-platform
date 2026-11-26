package com.warehouse.wcs.agv;

import cn.hutool.core.util.StrUtil;
import com.warehouse.wcs.config.RcsApiConfig;
import com.warehouse.wcs.constant.ApiDescMap;
import com.warehouse.wcs.entity.ApiLogEntity;
import com.warehouse.wcs.service.wms.ApiLogService;
import com.warehouse.wcs.spi.AgvDriver;
import com.warehouse.wcs.spi.RcsInstance;
import com.warehouse.wcs.utils.HttpClientUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 生产环境 RCS 适配器（内置 legacy HTTP 老协议，{@link #adapter()} = {@code legacy}）。
 *
 * <p>由原 {@code HttpAgvDriver} 抽取而来。调用方传入路由出的 {@link RcsInstance}
 * 时，按该实例的地址/接口/超时下发；实例配置来自数据库（{@code t_rcs_instance}），
 * 由「RCS 配置」页维护。</p>
 *
 * <p>全局总闸 {@code rcs.enabled=false} 时跳过所有实例的真实 HTTP 下发；
 * 实例自身 {@code enabled=false} 时只跳过该实例。</p>
 *
 * <p>simulation 模式未启用时激活；simulation 启用时由 {@code VirtualAgvDriver} 接管。
 * 本类不再标 {@code @Primary}——由 {@code RcsDriverDispatcher} 按实例 adapter 分发。</p>
 */
@Component
@ConditionalOnProperty(prefix = "wcs.simulation", name = "enabled", havingValue = "false", matchIfMissing = true)
public class LegacyRcsAdapter implements AgvDriver {

    /** 本适配器的协议标识 */
    public static final String ADAPTER = "legacy";

    private static final Logger log = LoggerFactory.getLogger(LegacyRcsAdapter.class);
    private static final String TAG = "[LegacyRcsAdapter]";
    private static final int DEFAULT_TIMEOUT_MS = 3000;

    private final RcsApiConfig rcsApiConfig;
    private final ApiLogService apiLogService;

    public LegacyRcsAdapter(RcsApiConfig rcsApiConfig, ApiLogService apiLogService) {
        this.rcsApiConfig = rcsApiConfig;
        this.apiLogService = apiLogService;
    }

    @Override
    public String adapter() {
        return ADAPTER;
    }

    @Override
    public String dispatchTask(String requestData) {
        return dispatchTask(null, requestData);
    }

    @Override
    public String dispatchTask(RcsInstance target, String requestData) {
        if (target == null) {
            log.warn("{} 未提供 RCS 实例，跳过任务下发（请检查「RCS 配置」页的实例与品类映射）", TAG);
            return null;
        }
        if (!isEnabled(target)) {
            log.info("{} RCS 未启用，跳过任务下发: instance={}, globalEnabled={}", TAG, instanceLabel(target),
                    globalEnabled());
            return null;
        }
        long start = System.currentTimeMillis();
        String apiPath = endpoint(target, target.getAddOrderUrl());
        String apiDesc = ApiDescMap.getDesc("rcsDispatchTask");
        log.info("{} 下发AGV任务: instance={}, request={}", TAG, instanceLabel(target), requestData);
        try {
            String rspBody = HttpClientUtils.sendPost(
                    target.getIp(), target.getPort(),
                    target.getAddOrderUrl(), requestData, timeout(target));
            log.info("{} RCS响应: {}", TAG, rspBody);
            saveApiLog(apiPath, apiDesc, requestData, rspBody, 1, null, start);
            return rspBody;
        } catch (Exception e) {
            saveApiLog(apiPath, apiDesc, requestData, null, 0, e.getMessage(), start);
            log.error("{} RCS下发失败: {}", TAG, e.getMessage(), e);
            throw new RuntimeException("RCS任务下发失败: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean cancelTask(String batchNumber) {
        return cancelTask(null, batchNumber);
    }

    @Override
    public boolean cancelTask(RcsInstance target, String batchNumber) {
        if (target == null || !isEnabled(target)) {
            return false;
        }
        long start = System.currentTimeMillis();
        String apiPath = endpoint(target, target.getCancelOrderUrl());
        String apiDesc = ApiDescMap.getDesc("rcsCancelTask");
        log.info("{} 取消AGV任务: instance={}, batchNumber={}", TAG, instanceLabel(target), batchNumber);
        try {
            String cancelBody = String.format("{\"batchNumber\":\"%s\"}", batchNumber);
            String rspBody = HttpClientUtils.sendPost(
                    target.getIp(), target.getPort(),
                    target.getCancelOrderUrl(), cancelBody, timeout(target));
            log.info("{} 取消响应: {}", TAG, rspBody);
            saveApiLog(apiPath, apiDesc, String.format("{\"batchNumber\":\"%s\"}", batchNumber),
                    rspBody, 1, null, start);
            return true;
        } catch (Exception e) {
            saveApiLog(apiPath, apiDesc, String.format("{\"batchNumber\":\"%s\"}", batchNumber),
                    null, 0, e.getMessage(), start);
            log.error("{} 取消任务失败: {}", TAG, e.getMessage(), e);
            return false;
        }
    }

    @Override
    public boolean resumeReceiveTask(RcsInstance target, String robotId) {
        return callReceiveAction(target, robotId, true);
    }

    @Override
    public boolean pauseReceiveTask(RcsInstance target, String robotId) {
        return callReceiveAction(target, robotId, false);
    }

    /**
     * 出站「恢复/暂停接收任务」。
     *
     * <p>目标实例未配置对应接口路径、未启用或无实例时视为无需控制，返回 true 不阻断编排；
     * HTTP 失败仅告警并返回 false（调用方按 best-effort 处理，不抛出）。</p>
     */
    private boolean callReceiveAction(RcsInstance target, String robotId, boolean resume) {
        String action = resume ? "恢复接收任务" : "暂停接收任务";
        if (target == null) {
            log.debug("{} {}跳过：无 RCS 实例", TAG, action);
            return true;
        }
        String url = resume ? target.getResumeUrl() : target.getPauseUrl();
        if (StrUtil.isBlank(url)) {
            log.debug("{} {}未配置接口路径，跳过: instance={}", TAG, action, instanceLabel(target));
            return true;
        }
        if (!isEnabled(target)) {
            log.info("{} RCS 未启用，跳过{}: instance={}", TAG, action, instanceLabel(target));
            return true;
        }
        long start = System.currentTimeMillis();
        String apiPath = endpoint(target, url);
        String apiDesc = ApiDescMap.getDesc(resume ? "rcsResumeReceive" : "rcsPauseReceive");
        String body = String.format("{\"robotId\":\"%s\"}", robotId);
        log.info("{} {}: instance={}, robotId={}", TAG, action, instanceLabel(target), robotId);
        try {
            String rspBody = HttpClientUtils.sendPost(
                    target.getIp(), target.getPort(), url, body, timeout(target));
            log.info("{} {}响应: {}", TAG, action, rspBody);
            saveApiLog(apiPath, apiDesc, body, rspBody, 1, null, start);
            return true;
        } catch (Exception e) {
            saveApiLog(apiPath, apiDesc, body, null, 0, e.getMessage(), start);
            log.warn("{} {}失败（忽略）: instance={}, robotId={}, {}", TAG, action,
                    instanceLabel(target), robotId, e.getMessage());
            return false;
        }
    }

    @Override
    public boolean isEnabled() {
        return globalEnabled();
    }

    @Override
    public boolean isEnabled(RcsInstance target) {
        if (target == null) {
            return globalEnabled();
        }
        return globalEnabled() && target.isEnabled() && StrUtil.isNotBlank(target.getIp());
    }

    /** 全局总闸：{@code rcs.enabled} */
    private boolean globalEnabled() {
        return rcsApiConfig != null && Boolean.TRUE.equals(rcsApiConfig.getEnabled());
    }

    private Integer timeout(RcsInstance target) {
        return target.getTimeOutMs() != null ? target.getTimeOutMs() : DEFAULT_TIMEOUT_MS;
    }

    /** 记录 RCS 出站调用到 t_api_log；日志写入失败不影响业务下发 */
    private void saveApiLog(String apiPath, String apiDesc, String requestBody, String responseBody,
                            Integer success, String errorMessage, long start) {
        try {
            ApiLogEntity entity = new ApiLogEntity();
            entity.setApiPath(truncate(apiPath, 200));
            entity.setApiDesc(apiDesc);
            entity.setRequestBody(truncate(requestBody, 4000));
            entity.setResponseBody(truncate(responseBody, 4000));
            entity.setSuccess(success);
            entity.setErrorMessage(truncate(errorMessage, 500));
            entity.setDurationMs((int) (System.currentTimeMillis() - start));
            apiLogService.save(entity);
        } catch (Exception e) {
            log.warn("{} RCS 出站接口日志保存失败: {}", TAG, e.getMessage());
        }
    }

    private static String endpoint(RcsInstance target, String url) {
        return target.getIp() + ":" + target.getPort() + (url == null ? "" : url);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String instanceLabel(RcsInstance target) {
        return target != null ? target.getKey() : RcsInstanceRegistry.DEFAULT_KEY;
    }
}
