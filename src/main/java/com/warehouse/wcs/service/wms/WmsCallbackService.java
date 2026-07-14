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
     * 通知 WMS 任务状态变更（异步）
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

        String taskNo = plan.getTaskNo();
        String fromCode = plan.getFromCode();
        String toCode = plan.getToCode();
        boolean retryEnabled = Boolean.TRUE.equals(config.getRetryEnabled());

        executor.submit(() -> {
            try {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("taskNo", taskNo);
                payload.put("status", status);
                payload.put("taskType", plan.getTaskType());
                if (fromCode != null) payload.put("fromCode", fromCode);
                if (toCode != null) payload.put("toCode", toCode);

                String json = objectMapper.writeValueAsString(payload);
                log.info("[WMS回调] 发送 {} -> {}, payload={}", taskNo, status, json);

                String response = HttpClientUtils.sendPost(
                        config.getUrl(), json, config.getTimeOut());

                log.info("[WMS回调] {} -> {} 响应: {}", taskNo, status, response);

                // 成功回调也落库，供全生命周期追踪查询
                saveSuccessRecord(taskNo, status, json);
            } catch (Exception e) {
                log.error("[WMS回调] 发送失败: taskNo={}, status={}, retryEnabled={}, error={}",
                        taskNo, status, retryEnabled, e.getMessage());

                if (retryEnabled) {
                    saveRetryRecord(taskNo, status, e);
                }
            }
        });
    }

    /**
     * 保存成功回调记录到数据库
     */
    private void saveSuccessRecord(String taskNo, String status, String payloadJson) {
        try {
            WmsCallbackRetryEntity entity = new WmsCallbackRetryEntity();
            entity.setTaskNo(taskNo);
            entity.setTaskStatus(status);
            entity.setPayloadJson(payloadJson);
            entity.setRetryCount(0);
            entity.setMaxRetries(0);
            entity.setRetryStatus(WmsCallbackRetryEntity.STATUS_SUCCESS);
            retryMapper.insert(entity);
        } catch (Exception ex) {
            log.error("[WMS回调] 写入成功记录失败: taskNo={}, status={}, error={}",
                    taskNo, status, ex.getMessage());
        }
    }

    /**
     * 保存失败重试记录到数据库
     */
    private void saveRetryRecord(String taskNo, String status, Exception error) {
        try {
            // 构造 payload JSON（仅保留任务号和状态）
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("taskNo", taskNo);
            payload.put("status", status);
            String json = objectMapper.writeValueAsString(payload);

            // 计算首次重试时间
            int backoffSec = retryBackoffSecs.length > 0 ? retryBackoffSecs[0] : 30;
            LocalDateTime nextRetry = LocalDateTime.now().plusSeconds(backoffSec);

            WmsCallbackRetryEntity entity = new WmsCallbackRetryEntity();
            entity.setTaskNo(taskNo);
            entity.setTaskStatus(status);
            entity.setPayloadJson(json);
            entity.setRetryCount(0);
            entity.setMaxRetries(config.getMaxRetries());
            entity.setLastError(truncate(error.getMessage(), 500));
            entity.setRetryStatus(WmsCallbackRetryEntity.STATUS_PENDING);
            entity.setNextRetryTime(nextRetry);

            retryMapper.insert(entity);
            log.info("[WMS回调] 已记录重试: taskNo={}, status={}, nextRetry={}",
                    taskNo, status, nextRetry);
        } catch (Exception ex) {
            log.error("[WMS回调] 写入重试记录失败: taskNo={}, error={}", taskNo, ex.getMessage());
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
