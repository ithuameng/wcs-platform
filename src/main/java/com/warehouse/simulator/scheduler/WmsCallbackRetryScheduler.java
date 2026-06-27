package com.warehouse.simulator.scheduler;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.warehouse.simulator.config.WmsCallbackConfig;
import com.warehouse.simulator.entity.WmsCallbackRetryEntity;
import com.warehouse.simulator.mapper.WmsCallbackRetryMapper;
import com.warehouse.simulator.service.wms.WmsCallbackService;
import com.warehouse.simulator.utils.HttpClientUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * WMS 回调失败重试定时任务
 *
 * 每 30 秒扫描 t_wms_callback_retry 表中 PENDING 状态且到达重试时间的记录，
 * 重新向 WMS 发送回调通知。
 *
 * 重试策略：
 *   1. 查询 PENDING 且 next_retry_time <= NOW 的记录
 *   2. 逐条重新发送 HTTP POST
 *   3. 成功 → 标记 SUCCESS
 *   4. 失败 + retry_count < max_retries → 递增计数，计算下次重试时间（退避）
 *   5. 失败 + retry_count >= max_retries → 标记 ABANDONED，打印 ERROR
 */
@Component
public class WmsCallbackRetryScheduler {

    private static final Logger log = LoggerFactory.getLogger(WmsCallbackRetryScheduler.class);

    /** 扫描间隔：30 秒 */
    private static final long SCAN_INTERVAL_MS = 30_000;

    /** 每次扫描最多处理条数，防止积压过多 */
    private static final int BATCH_SIZE = 100;

    private final WmsCallbackRetryMapper retryMapper;
    private final WmsCallbackService callbackService;
    private final WmsCallbackConfig config;

    public WmsCallbackRetryScheduler(WmsCallbackRetryMapper retryMapper,
                                      WmsCallbackService callbackService,
                                      WmsCallbackConfig config) {
        this.retryMapper = retryMapper;
        this.callbackService = callbackService;
        this.config = config;
    }

    /**
     * 定时扫描并重试失败的 WMS 回调
     */
    @Scheduled(fixedDelay = SCAN_INTERVAL_MS)
    public void retryFailedCallbacks() {
        if (!Boolean.TRUE.equals(config.getEnabled())) {
            return;
        }
        if (!Boolean.TRUE.equals(config.getRetryEnabled())) {
            return;
        }

        try {
            // 查询 PENDING 状态且到达重试时间的记录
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

            log.info("[WMS回调重试] 扫描到 {} 条待重试记录", records.size());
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
                log.info("[WMS回调重试] 本轮结果: 成功={}, 放弃={}, 继续等待={}",
                        successCount, abandonCount,
                        records.size() - successCount - abandonCount);
            }
        } catch (Exception e) {
            log.error("[WMS回调重试] 定时扫描异常", e);
        }
    }

    /**
     * 重试单条记录，返回是否成功
     */
    private boolean retrySingle(WmsCallbackRetryEntity record) {
        try {
            log.info("[WMS回调重试] 第{}/{}次: taskNo={}, status={}",
                    record.getRetryCount() + 1, record.getMaxRetries(),
                    record.getTaskNo(), record.getTaskStatus());

            HttpClientUtils.sendPost(config.getUrl(),
                    record.getPayloadJson(), config.getTimeOut());

            // 成功 → 标记 SUCCESS
            updateStatus(record.getId(), WmsCallbackRetryEntity.STATUS_SUCCESS, null);
            log.info("[WMS回调重试] 成功: taskNo={}, status={}",
                    record.getTaskNo(), record.getTaskStatus());
            return true;

        } catch (Exception e) {
            int newCount = record.getRetryCount() + 1;
            String error = e.getMessage() != null
                    && e.getMessage().length() > 500
                    ? e.getMessage().substring(0, 500) : e.getMessage();

            if (newCount >= record.getMaxRetries()) {
                // 超过最大次数 → 放弃
                updateStatusAndCount(record.getId(), WmsCallbackRetryEntity.STATUS_ABANDONED,
                        newCount, error);
                log.error("[WMS回调重试] 已达最大重试次数({})，放弃: taskNo={}, status={}, lastError={}",
                        record.getMaxRetries(), record.getTaskNo(),
                        record.getTaskStatus(), error);
            } else {
                // 计算下次重试时间
                int backoffSec = callbackService.getBackoffSec(newCount);
                LocalDateTime nextRetry = LocalDateTime.now().plusSeconds(backoffSec);
                updateStatusCountTime(record.getId(), newCount, error, nextRetry);
                log.warn("[WMS回调重试] 第{}次失败，下次重试: {}: taskNo={}, status={}, error={}",
                        newCount, nextRetry, record.getTaskNo(),
                        record.getTaskStatus(), error);
            }
            return false;
        }
    }

    // ========== DB 更新辅助方法 ==========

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
