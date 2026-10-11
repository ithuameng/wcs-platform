package com.warehouse.wcs.callback;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.warehouse.wcs.entity.WmsCallbackRetryEntity;
import com.warehouse.wcs.mapper.WmsCallbackRetryMapper;
import com.warehouse.wcs.utils.HttpClientUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 可靠回调失败重试定时任务（通用，不绑定 WMS）
 *
 * 每 30 秒扫描 PENDING 且到达重试时间的记录，重新发送 HTTP POST。
 * 重试策略：成功 → SUCCESS；失败 + 未超次数 → 递增计数并按退避计算下次时间；
 * 失败 + 超次数 → ABANDONED 并告警。
 */
@Component
public class ReliableCallbackRetryScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReliableCallbackRetryScheduler.class);

    /** 扫描间隔：30 秒 */
    private static final long SCAN_INTERVAL_MS = 30_000;

    /** 每次扫描最多处理条数，防止积压过多 */
    private static final int BATCH_SIZE = 100;

    private final WmsCallbackRetryMapper retryMapper;
    private final ReliableCallbackService callbackService;
    private final ReliableCallbackConfig config;

    public ReliableCallbackRetryScheduler(WmsCallbackRetryMapper retryMapper,
                                          ReliableCallbackService callbackService,
                                          ReliableCallbackConfig config) {
        this.retryMapper = retryMapper;
        this.callbackService = callbackService;
        this.config = config;
    }

    @Scheduled(fixedDelay = SCAN_INTERVAL_MS)
    public void retryFailedCallbacks() {
        if (!Boolean.TRUE.equals(config.getEnabled())) {
            return;
        }
        if (!Boolean.TRUE.equals(config.getRetryEnabled())) {
            return;
        }

        try {
            List<WmsCallbackRetryEntity> records = retryMapper.selectList(
                    new LambdaQueryWrapper<WmsCallbackRetryEntity>()
                            .eq(WmsCallbackRetryEntity::getRetryStatus,
                                    WmsCallbackRetryEntity.STATUS_PENDING)
                            .le(WmsCallbackRetryEntity::getNextRetryTime,
                                    LocalDateTime.now())
                            .last("LIMIT " + BATCH_SIZE));

            if (records.isEmpty()) {
                return;
            }

            log.info("[可靠回调重试] 扫描到 {} 条待重试记录", records.size());
            int successCount = 0;
            int abandonCount = 0;

            for (WmsCallbackRetryEntity record : records) {
                boolean ok = retrySingle(record);
                if (ok) {
                    successCount++;
                } else if (WmsCallbackRetryEntity.STATUS_ABANDONED
                        .equals(record.getRetryStatus())) {
                    abandonCount++;
                }
            }

            if (successCount > 0 || abandonCount > 0) {
                log.info("[可靠回调重试] 本轮结果: 成功={}, 放弃={}, 继续等待={}",
                        successCount, abandonCount,
                        records.size() - successCount - abandonCount);
            }
        } catch (Exception e) {
            log.error("[可靠回调重试] 定时扫描异常", e);
        }
    }

    private boolean retrySingle(WmsCallbackRetryEntity record) {
        try {
            // 目标地址：优先记录自身 URL（多端点回调），缺省回落全局配置
            String targetUrl = (record.getUrl() != null && !record.getUrl().isEmpty())
                    ? record.getUrl() : config.getUrl();
            if (targetUrl == null || targetUrl.isEmpty()) {
                throw new IllegalStateException("回调URL未配置，无法重试");
            }
            log.info("[可靠回调重试] 第{}/{}次: taskNo={}, status={}, url={}",
                    record.getRetryCount() + 1, record.getMaxRetries(),
                    record.getTaskNo(), record.getTaskStatus(), targetUrl);

            HttpClientUtils.sendPost(targetUrl,
                    record.getPayloadJson(), config.getTimeOut());

            updateStatus(record.getId(), WmsCallbackRetryEntity.STATUS_SUCCESS, null);
            log.info("[可靠回调重试] 成功: taskNo={}, status={}",
                    record.getTaskNo(), record.getTaskStatus());
            return true;

        } catch (Exception e) {
            int newCount = record.getRetryCount() + 1;
            String error = e.getMessage() != null
                    && e.getMessage().length() > 500
                    ? e.getMessage().substring(0, 500) : e.getMessage();

            if (newCount >= record.getMaxRetries()) {
                updateStatusAndCount(record.getId(), WmsCallbackRetryEntity.STATUS_ABANDONED,
                        newCount, error);
                log.error("[可靠回调重试] 已达最大重试次数({})，放弃: taskNo={}, status={}, lastError={}",
                        record.getMaxRetries(), record.getTaskNo(),
                        record.getTaskStatus(), error);
            } else {
                int backoffSec = callbackService.getBackoffSec(newCount);
                LocalDateTime nextRetry = LocalDateTime.now().plusSeconds(backoffSec);
                updateStatusCountTime(record.getId(), newCount, error, nextRetry);
                log.warn("[可靠回调重试] 第{}次失败，下次重试: {}: taskNo={}, status={}, error={}",
                        newCount, nextRetry, record.getTaskNo(),
                        record.getTaskStatus(), error);
            }
            return false;
        }
    }

    private void updateStatus(Long id, String status, String error) {
        LambdaUpdateWrapper<WmsCallbackRetryEntity> wrapper =
                new LambdaUpdateWrapper<WmsCallbackRetryEntity>()
                        .eq(WmsCallbackRetryEntity::getId, id)
                        .set(WmsCallbackRetryEntity::getRetryStatus, status);
        if (error != null) {
            wrapper.set(WmsCallbackRetryEntity::getLastError, error);
        }
        retryMapper.update(null, wrapper);
    }

    private void updateStatusAndCount(Long id, String status, int count, String error) {
        retryMapper.update(null,
                new LambdaUpdateWrapper<WmsCallbackRetryEntity>()
                        .eq(WmsCallbackRetryEntity::getId, id)
                        .set(WmsCallbackRetryEntity::getRetryStatus, status)
                        .set(WmsCallbackRetryEntity::getRetryCount, count)
                        .set(WmsCallbackRetryEntity::getLastError, error));
    }

    private void updateStatusCountTime(Long id, int count, String error,
                                        LocalDateTime nextRetry) {
        retryMapper.update(null,
                new LambdaUpdateWrapper<WmsCallbackRetryEntity>()
                        .eq(WmsCallbackRetryEntity::getId, id)
                        .set(WmsCallbackRetryEntity::getRetryCount, count)
                        .set(WmsCallbackRetryEntity::getLastError, error)
                        .set(WmsCallbackRetryEntity::getNextRetryTime, nextRetry));
    }
}
