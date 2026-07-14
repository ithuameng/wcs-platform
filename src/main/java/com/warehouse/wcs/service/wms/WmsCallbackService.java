package com.warehouse.wcs.service.wms;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.wcs.config.WmsCallbackConfig;
import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.entity.WmsCallbackRetryEntity;
import com.warehouse.wcs.mapper.WmsCallbackRetryMapper;
import com.warehouse.wcs.model.TaskPlan;
import com.warehouse.wcs.utils.HttpClientUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * WMS 回调通知服务
 *
 * 当 TaskPlan 创建或状态变更时，异步向 WMS 回调接口发送任务状态通知。
 * 回调采用异步模式，不阻塞主业务流程。
 *
 * 失败重试机制：
 *   首次发送失败 → 写入 t_wms_callback_retry 表（PENDING 状态）
 *   WmsCallbackRetryScheduler 定时扫描 → 按退避策略重发
 *   超过 maxRetries 次仍失败 → 标记 ABANDONED，打印 ERROR 告警
 *
 * 回调时机：
 *   CREATED    — savePlan() 成功后
 *   EXECUTING  — onStepExecuting() 时（首步开始执行）
 *   DONE       — onStepDone() 最后一步完成
 *   FAILED     — onStepFailed() 步骤失败
 *   CANCELLED  — cancelPlan() 任务取消
 */
@Service
public class WmsCallbackService {

    private static final Logger log = LoggerFactory.getLogger(WmsCallbackService.class);

    private final WmsCallbackConfig config;
    private final ObjectMapper objectMapper;
    private final WmsCallbackRetryMapper retryMapper;

    /** 重试退避间隔数组（秒），由配置解析 */
    private volatile int[] retryBackoffSecs;

    /** 单线程异步执行器，保证回调顺序且不阻塞主流程 */
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "wms-callback");
        t.setDaemon(true);
        return t;
    });

    public WmsCallbackService(WmsCallbackConfig config,
                              WmsCallbackRetryMapper retryMapper) {
        this.config = config;
        this.retryMapper = retryMapper;
        this.objectMapper = new ObjectMapper();
        this.retryBackoffSecs = parseBackoffSec(config.getRetryBackoffSec());
    }

    /**
     * 通知 WMS 任务状态变更（异步 + 幂等）
     *
     * 幂等保证：每个 (taskNo, status) 只会真正回调 WMS 一次。
     * 依赖 t_wms_callback_retry 表唯一索引 uk_taskno_status(task_no, task_status)：
     *   1. 发送前先「占位插入」一条 SENDING 记录，若唯一键冲突（DuplicateKeyException）
     *      说明该状态已回调过，直接跳过；
     *   2. 随后异步发送：成功 → SUCCESS；失败 → PENDING（交定时任务重试）
     *      或 ABANDONED（未启用重试）。
     * 全生命周期一个 (taskNo, status) 始终只有一行记录。
     *
     * @param plan   任务计划
     * @param status 任务状态：CREATED / EXECUTING / DONE / FAILED / CANCELLED
     */
    public void notifyStatus(TaskPlan plan, String status) {
        if (!Boolean.TRUE.equals(config.getEnabled())) {
            return;
        }
        if (config.getUrl() == null || config.getUrl().isEmpty()) {
            log.warn("WMS回调URL未配置，跳过通知: taskNo={}, status={}", plan.getTaskNo(), status);
            return;
        }

        // 仅回调「WMS 下发」的任务；系统内部（自动补货/腾位）与人工手动任务不回调 WMS
        if (plan.getSource() != TaskSource.WMS) {
            log.debug("跳过非WMS下发任务的回调: taskNo={}, status={}, source={}",
                    plan.getTaskNo(), status, plan.getSource());
            return;
        }

        final String taskNo = plan.getTaskNo();
        final boolean retryEnabled = Boolean.TRUE.equals(config.getRetryEnabled());

        // 构造回调 payload（同步）
        final String payloadJson;
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("taskNo", taskNo);
            payload.put("status", status);
            payload.put("taskType", plan.getTaskType());
            if (plan.getFromCode() != null) payload.put("fromCode", plan.getFromCode());
            if (plan.getToCode() != null) payload.put("toCode", plan.getToCode());
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            log.error("[WMS回调] payload序列化失败，跳过: taskNo={}, status={}, error={}",
                    taskNo, status, e.getMessage());
            return;
        }

        // 幂等占位：(taskNo, status) 已存在则跳过，保证只回调一次
        final Long recordId;
        try {
            recordId = reserveRecord(taskNo, status, payloadJson);
        } catch (DuplicateKeyException dup) {
            log.info("[WMS回调] 幂等跳过（(taskNo,status)已回调过）: taskNo={}, status={}", taskNo, status);
            return;
        } catch (Exception e) {
            // DB 异常保守跳过，绝不外抛以免影响主业务流程
            log.error("[WMS回调] 占位写入失败，跳过本次回调: taskNo={}, status={}, error={}",
                    taskNo, status, e.getMessage());
            return;
        }

        executor.submit(() -> {
            try {
                log.info("[WMS回调] 发送 {} -> {}, payload={}", taskNo, status, payloadJson);
                String response = HttpClientUtils.sendPost(
                        config.getUrl(), payloadJson, config.getTimeOut());
                log.info("[WMS回调] {} -> {} 响应: {}", taskNo, status, response);
                markSuccess(recordId);
            } catch (Exception e) {
                log.error("[WMS回调] 发送失败: taskNo={}, status={}, retryEnabled={}, error={}",
                        taskNo, status, retryEnabled, e.getMessage());
                if (retryEnabled) {
                    markPendingForRetry(recordId, e);
                } else {
                    markAbandoned(recordId, e);
                }
            }
        });
    }

    /**
     * 幂等占位：插入一条 SENDING 状态记录。
     * 依赖唯一索引 uk_taskno_status，若 (taskNo, status) 已存在会抛 DuplicateKeyException。
     *
     * @return 新插入记录的主键 id
     * @throws DuplicateKeyException 该 (taskNo, status) 已回调过
     */
    private Long reserveRecord(String taskNo, String status, String payloadJson) {
        WmsCallbackRetryEntity entity = new WmsCallbackRetryEntity();
        entity.setTaskNo(taskNo);
        entity.setTaskStatus(status);
        entity.setPayloadJson(payloadJson);
        entity.setRetryCount(0);
        entity.setMaxRetries(config.getMaxRetries());
        entity.setRetryStatus(WmsCallbackRetryEntity.STATUS_SENDING);
        entity.setNextRetryTime(LocalDateTime.now());
        retryMapper.insert(entity);
        return entity.getId();
    }

    /** 回调成功 → 标记 SUCCESS */
    private void markSuccess(Long id) {
        try {
            retryMapper.update(null,
                    new LambdaUpdateWrapper<WmsCallbackRetryEntity>()
                            .eq(WmsCallbackRetryEntity::getId, id)
                            .set(WmsCallbackRetryEntity::getRetryStatus,
                                    WmsCallbackRetryEntity.STATUS_SUCCESS)
                            .set(WmsCallbackRetryEntity::getLastError, null));
        } catch (Exception ex) {
            log.error("[WMS回调] 更新成功状态失败: id={}, error={}", id, ex.getMessage());
        }
    }

    /** 回调失败且启用重试 → 标记 PENDING，交由定时任务重发 */
    private void markPendingForRetry(Long id, Exception error) {
        try {
            int backoffSec = retryBackoffSecs.length > 0 ? retryBackoffSecs[0] : 30;
            LocalDateTime nextRetry = LocalDateTime.now().plusSeconds(backoffSec);
            retryMapper.update(null,
                    new LambdaUpdateWrapper<WmsCallbackRetryEntity>()
                            .eq(WmsCallbackRetryEntity::getId, id)
                            .set(WmsCallbackRetryEntity::getRetryStatus,
                                    WmsCallbackRetryEntity.STATUS_PENDING)
                            .set(WmsCallbackRetryEntity::getRetryCount, 0)
                            .set(WmsCallbackRetryEntity::getLastError, truncate(error.getMessage(), 500))
                            .set(WmsCallbackRetryEntity::getNextRetryTime, nextRetry));
            log.info("[WMS回调] 已记录重试: id={}, nextRetry={}", id, nextRetry);
        } catch (Exception ex) {
            log.error("[WMS回调] 更新重试状态失败: id={}, error={}", id, ex.getMessage());
        }
    }

    /** 回调失败且未启用重试 → 标记 ABANDONED */
    private void markAbandoned(Long id, Exception error) {
        try {
            retryMapper.update(null,
                    new LambdaUpdateWrapper<WmsCallbackRetryEntity>()
                            .eq(WmsCallbackRetryEntity::getId, id)
                            .set(WmsCallbackRetryEntity::getRetryStatus,
                                    WmsCallbackRetryEntity.STATUS_ABANDONED)
                            .set(WmsCallbackRetryEntity::getLastError, truncate(error.getMessage(), 500)));
        } catch (Exception ex) {
            log.error("[WMS回调] 更新放弃状态失败: id={}, error={}", id, ex.getMessage());
        }
    }

    /**
     * 解析退避间隔配置字符串为 int 数组
     */
    static int[] parseBackoffSec(String config) {
        if (config == null || config.trim().isEmpty()) {
            return new int[]{30, 60, 120, 300, 600};
        }
        try {
            String[] parts = config.split(",");
            int[] arr = new int[parts.length];
            for (int i = 0; i < parts.length; i++) {
                arr[i] = Integer.parseInt(parts[i].trim());
            }
            return arr;
        } catch (NumberFormatException e) {
            return new int[]{30, 60, 120, 300, 600};
        }
    }

    /**
     * 获取退避间隔（秒），超出数组长度使用最后一个值
     */
    public int getBackoffSec(int retryCount) {
        int idx = Math.min(retryCount, retryBackoffSecs.length - 1);
        return retryBackoffSecs[idx];
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) return null;
        return s.length() <= maxLen ? s : s.substring(0, maxLen);
    }

    // ==================== 查询 & 重试管理 ====================

    /**
     * 查询回调记录（支持按任务号、重试状态、时间范围筛选）
     *
     * @param taskNo      任务号关键字（模糊匹配），null 表示不筛选
     * @param retryStatus 重试状态：PENDING / SUCCESS / ABANDONED，null 表示全部
     * @param startTime   创建时间起始（含），null 表示不限
     * @param endTime     创建时间截止（含），null 表示不限
     * @param limit       最大返回条数
     */
    public List<WmsCallbackRetryEntity> queryCallbacks(String taskNo, String retryStatus,
                                                        LocalDateTime startTime, LocalDateTime endTime, int limit) {
        LambdaQueryWrapper<WmsCallbackRetryEntity> wrapper =
                new LambdaQueryWrapper<WmsCallbackRetryEntity>()
                        .orderByDesc(WmsCallbackRetryEntity::getCreateTime);
        if (taskNo != null && !taskNo.trim().isEmpty()) {
            wrapper.like(WmsCallbackRetryEntity::getTaskNo, taskNo.trim());
        }
        if (retryStatus != null && !retryStatus.trim().isEmpty()) {
            wrapper.eq(WmsCallbackRetryEntity::getRetryStatus, retryStatus.trim());
        }
        if (startTime != null) {
            wrapper.ge(WmsCallbackRetryEntity::getCreateTime, startTime);
        }
        if (endTime != null) {
            wrapper.le(WmsCallbackRetryEntity::getCreateTime, endTime);
        }
        wrapper.last("LIMIT " + Math.min(limit, 1000));
        return retryMapper.selectList(wrapper);
    }

    /**
     * 重置重试计数，将 ABANDONED/PENDING 记录重置为 PENDING 状态（retryCount=0，立即等待重试）。
     * 适用于管理员手动触发已放弃的回调重新开始。
     *
     * @param id 回调记录 ID
     */
    public void resetRetry(Long id) {
        retryMapper.update(null,
                new LambdaUpdateWrapper<WmsCallbackRetryEntity>()
                        .eq(WmsCallbackRetryEntity::getId, id)
                        .set(WmsCallbackRetryEntity::getRetryCount, 0)
                        .set(WmsCallbackRetryEntity::getRetryStatus,
                                WmsCallbackRetryEntity.STATUS_PENDING)
                        .set(WmsCallbackRetryEntity::getNextRetryTime, LocalDateTime.now())
                        .set(WmsCallbackRetryEntity::getLastError, null));
        log.info("[WMS回调] 手动重置重试: id={}", id);
    }

    /**
     * 统计各状态回调记录数
     *
     * @param taskNo    任务号关键字（模糊匹配），null 表示全部
     * @param startTime 创建时间起始（含），null 表示不限
     * @param endTime   创建时间截止（含），null 表示不限
     */
    public Map<String, Long> countByStatus(String taskNo, LocalDateTime startTime, LocalDateTime endTime) {
        LambdaQueryWrapper<WmsCallbackRetryEntity> wrapper =
                new LambdaQueryWrapper<WmsCallbackRetryEntity>();
        if (taskNo != null && !taskNo.trim().isEmpty()) {
            wrapper.like(WmsCallbackRetryEntity::getTaskNo, taskNo.trim());
        }
        if (startTime != null) {
            wrapper.ge(WmsCallbackRetryEntity::getCreateTime, startTime);
        }
        if (endTime != null) {
            wrapper.le(WmsCallbackRetryEntity::getCreateTime, endTime);
        }
        List<WmsCallbackRetryEntity> all = retryMapper.selectList(wrapper);
        long pending = all.stream()
                .filter(e -> WmsCallbackRetryEntity.STATUS_PENDING.equals(e.getRetryStatus()))
                .count();
        long success = all.stream()
                .filter(e -> WmsCallbackRetryEntity.STATUS_SUCCESS.equals(e.getRetryStatus()))
                .count();
        long abandoned = all.stream()
                .filter(e -> WmsCallbackRetryEntity.STATUS_ABANDONED.equals(e.getRetryStatus()))
                .count();
        Map<String, Long> map = new LinkedHashMap<>();
        map.put("total", (long) all.size());
        map.put("pending", pending);
        map.put("success", success);
        map.put("abandoned", abandoned);
        return map;
    }
}
