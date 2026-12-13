package com.warehouse.wcs.callback;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.wcs.entity.WmsCallbackRetryEntity;
import com.warehouse.wcs.kernel.concurrent.WcsThreadFactory;
import com.warehouse.wcs.mapper.WmsCallbackRetryMapper;
import com.warehouse.wcs.utils.HttpClientUtils;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 可靠回调（出站通知）服务 —— 通用框架，不绑定 WMS 业务
 *
 * 设计要点（与业务解耦）：
 *   1. 入参为通用的 {@link CallbackRequest}，不依赖任何领域模型（如 TaskPlan）；
 *   2. 报文由请求字段即时序列化，唯一索引 (task_no, task_status) 保证幂等；
 *   3. 发送失败 → 落库 PENDING，由 {@link ReliableCallbackRetryScheduler} 按退避重发；
 *   4. 超过 maxRetries 仍失败 → ABANDONED 并告警。
 *
 * 业务侧（如 WMS 回写）只需构造 CallbackRequest 并调用 {@link #notifyStatus(CallbackRequest)}，
 * 是否「只对某类任务回写」等策略应由调用方决定（见 wcs-app 的 WmsCallbackService 适配器）。
 */
@Service
public class ReliableCallbackService {

    private static final Logger log = LoggerFactory.getLogger(ReliableCallbackService.class);

    private final ReliableCallbackConfig config;
    private final WmsCallbackRetryMapper retryMapper;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 重试退避间隔数组（秒），由配置解析 */
    private volatile int[] retryBackoffSecs;

    /** 单线程异步执行器，保证回调顺序且不阻塞主流程 */
    private final ExecutorService executor;

    @Autowired
    public ReliableCallbackService(ReliableCallbackConfig config,
                                   WmsCallbackRetryMapper retryMapper) {
        this(config, retryMapper, Executors.newSingleThreadExecutor(
                WcsThreadFactory.named("reliable-callback")));
    }

    /** 包可见构造器：供测试注入同步执行器，以便断言异步回调链路 */
    ReliableCallbackService(ReliableCallbackConfig config,
                            WmsCallbackRetryMapper retryMapper,
                            ExecutorService executor) {
        this.config = config;
        this.retryMapper = retryMapper;
        this.retryBackoffSecs = parseBackoffSec(config.getRetryBackoffSec());
        this.executor = executor;
    }

    /** 容器关闭时释放回调线程，避免宿主热重启后残留旧线程继续发送。 */
    @PreDestroy
    void shutdownExecutor() {
        executor.shutdownNow();
    }

    /**
     * 发起一次可靠回调（异步 + 幂等）
     *
     * @param req 通用回调请求
     */
    public void notifyStatus(CallbackRequest req) {
        if (!Boolean.TRUE.equals(config.getEnabled())) {
            return;
        }
        // 目标地址：单次请求可覆盖，缺省回落全局配置
        final String targetUrl = (req.getUrl() != null && !req.getUrl().isEmpty())
                ? req.getUrl() : config.getUrl();
        if (targetUrl == null || targetUrl.isEmpty()) {
            log.warn("[可靠回调] 回调URL未配置，跳过: taskNo={}, status={}", req.getTaskNo(), req.getStatus());
            return;
        }

        final String taskNo = req.getTaskNo();
        final boolean retryEnabled = Boolean.TRUE.equals(config.getRetryEnabled());
        final int maxRetries = req.getMaxRetries() != null ? req.getMaxRetries() : config.getMaxRetries();

        final String payloadJson;
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("taskNo", taskNo);
            payload.put("status", req.getStatus());
            if (req.getTaskType() != null) payload.put("taskType", req.getTaskType());
            if (req.getFromCode() != null) payload.put("fromCode", req.getFromCode());
            if (req.getToCode() != null) payload.put("toCode", req.getToCode());
            // 附加业务字段（RFID 过门等通用场景），键冲突时以附加字段为准
            if (req.getExtraPayload() != null) {
                payload.putAll(req.getExtraPayload());
            }
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            log.error("[可靠回调] payload序列化失败，跳过: taskNo={}, status={}, error={}",
                    taskNo, req.getStatus(), e.getMessage());
            return;
        }

        // 幂等占位：(taskNo, status) 已存在则跳过，保证只回调一次
        final Long recordId;
        try {
            recordId = reserveRecord(taskNo, req.getStatus(), payloadJson, maxRetries, targetUrl);
        } catch (DuplicateKeyException dup) {
            log.info("[可靠回调] 幂等跳过（(taskNo,status)已回调过）: taskNo={}, status={}", taskNo, req.getStatus());
            return;
        } catch (Exception e) {
            log.error("[可靠回调] 占位写入失败，跳过本次回调: taskNo={}, status={}, error={}",
                    taskNo, req.getStatus(), e.getMessage());
            return;
        }

        executor.submit(() -> {
            try {
                log.info("[可靠回调] 发送 {} -> {}, url={}, payload={}", taskNo, req.getStatus(), targetUrl, payloadJson);
                String response = HttpClientUtils.sendPost(
                        targetUrl, payloadJson, config.getTimeOut());
                log.info("[可靠回调] {} -> {} 响应: {}", taskNo, req.getStatus(), response);

                // 解析WMS响应，判断业务是否成功
                String wmsMessage = parseWmsResponse(response);
                if (wmsMessage != null) {
                    // WMS返回success=false，标记为FAILED（可重试）
                    log.warn("[可靠回调] WMS业务失败: taskNo={}, status={}, message={}", taskNo, req.getStatus(), wmsMessage);
                    markFailed(recordId, wmsMessage);
                } else {
                    markSuccess(recordId);
                }
            } catch (Exception e) {
                log.error("[可靠回调] 发送失败: taskNo={}, status={}, retryEnabled={}, error={}",
                        taskNo, req.getStatus(), retryEnabled, e.getMessage());
                if (!retryEnabled) {
                    markAbandoned(recordId, e);
                } else if (maxRetries <= 1) {
                    // 首次失败即达到最大尝试次数上限，直接放弃，不进入 PENDING 再额外尝试一次
                    markAbandoned(recordId, e);
                } else {
                    markPendingForRetry(recordId, e);
                }
            }
        });
    }

    /** 幂等占位：插入一条 SENDING 状态记录 */
    private Long reserveRecord(String taskNo, String status, String payloadJson, int maxRetries, String targetUrl) {
        WmsCallbackRetryEntity entity = new WmsCallbackRetryEntity();
        entity.setTaskNo(taskNo);
        entity.setTaskStatus(status);
        entity.setPayloadJson(payloadJson);
        entity.setUrl(targetUrl);
        entity.setRetryCount(0);
        entity.setMaxRetries(maxRetries);
        entity.setRetryStatus(WmsCallbackRetryEntity.STATUS_SENDING);
        entity.setNextRetryTime(LocalDateTime.now());
        retryMapper.insert(entity);
        return entity.getId();
    }

    private void markSuccess(Long id) {
        try {
            retryMapper.update(null,
                    new LambdaUpdateWrapper<WmsCallbackRetryEntity>()
                            .eq(WmsCallbackRetryEntity::getId, id)
                            .set(WmsCallbackRetryEntity::getRetryStatus,
                                    WmsCallbackRetryEntity.STATUS_SUCCESS)
                            .set(WmsCallbackRetryEntity::getLastError, null));
        } catch (Exception ex) {
            log.error("[可靠回调] 更新成功状态失败: id={}, error={}", id, ex.getMessage());
        }
    }

    /**
     * WMS业务失败：发送成功但WMS返回success=false。
     * 标记为FAILED，记录失败原因，可手动重试。
     */
    private void markFailed(Long id, String wmsMessage) {
        try {
            retryMapper.update(null,
                    new LambdaUpdateWrapper<WmsCallbackRetryEntity>()
                            .eq(WmsCallbackRetryEntity::getId, id)
                            .set(WmsCallbackRetryEntity::getRetryStatus,
                                    WmsCallbackRetryEntity.STATUS_FAILED)
                            .set(WmsCallbackRetryEntity::getLastError, truncate(wmsMessage, 500)));
        } catch (Exception ex) {
            log.error("[可靠回调] 更新失败状态失败: id={}, error={}", id, ex.getMessage());
        }
    }

    /**
     * 解析回调响应，判断业务是否成功。
     *
     * <p>兼容两种通用包装：WCS 风格 {@code {success:false,message}} 与
     * RuoYi 风格 {@code {code:200,msg}}（code != 200 视为业务失败）。
     *
     * @return 返回失败原因，成功返回 null
     */
    private String parseWmsResponse(String response) {
        if (response == null || response.isEmpty()) {
            return null;
        }
        try {
            com.fasterxml.jackson.databind.JsonNode root = objectMapper.readTree(response);
            com.fasterxml.jackson.databind.JsonNode successNode = root.get("success");
            if (successNode != null && !successNode.asBoolean(true)) {
                // success=false，提取message
                com.fasterxml.jackson.databind.JsonNode messageNode = root.get("message");
                return messageNode != null ? messageNode.asText() : "WMS返回success=false";
            }
            // RuoYi 风格：code 非 200/0 视为业务失败（message 字段在 msg/message 中）
            com.fasterxml.jackson.databind.JsonNode codeNode = root.get("code");
            if (codeNode != null && codeNode.isNumber()) {
                int code = codeNode.asInt();
                if (code != 200 && code != 0) {
                    com.fasterxml.jackson.databind.JsonNode msgNode = root.get("msg");
                    if (msgNode == null) {
                        msgNode = root.get("message");
                    }
                    return msgNode != null ? msgNode.asText() : ("回调业务失败 code=" + code);
                }
            }
        } catch (Exception e) {
            log.warn("[可靠回调] 解析回调响应失败: {}, response={}", e.getMessage(), response);
        }
        return null;
    }

    /**
     * 首次发送失败后进入待重试队列（SENDING → PENDING）。
     * <p>注意：首次失败已经消耗 1 次尝试机会，retryCount 必须置 1 而非 0，
     * 否则定时任务会在此基础上再多重试 maxRetries 次，导致实际多容忍 1 次。
     * 调用方保证调用时记录处于首次失败（SENDING 占位，retryCount=0）。
     */
    private void markPendingForRetry(Long id, Exception error) {
        try {
            int backoffSec = retryBackoffSecs.length > 0 ? retryBackoffSecs[0] : 30;
            LocalDateTime nextRetry = LocalDateTime.now().plusSeconds(backoffSec);
            retryMapper.update(null,
                    new LambdaUpdateWrapper<WmsCallbackRetryEntity>()
                            .eq(WmsCallbackRetryEntity::getId, id)
                            .set(WmsCallbackRetryEntity::getRetryStatus,
                                    WmsCallbackRetryEntity.STATUS_PENDING)
                            .set(WmsCallbackRetryEntity::getRetryCount, 1)
                            .set(WmsCallbackRetryEntity::getLastError, truncate(error.getMessage(), 500))
                            .set(WmsCallbackRetryEntity::getNextRetryTime, nextRetry));
            log.info("[可靠回调] 已记录重试: id={}, nextRetry={}", id, nextRetry);
        } catch (Exception ex) {
            log.error("[可靠回调] 更新重试状态失败: id={}, error={}", id, ex.getMessage());
        }
    }

    private void markAbandoned(Long id, Exception error) {
        try {
            retryMapper.update(null,
                    new LambdaUpdateWrapper<WmsCallbackRetryEntity>()
                            .eq(WmsCallbackRetryEntity::getId, id)
                            .set(WmsCallbackRetryEntity::getRetryStatus,
                                    WmsCallbackRetryEntity.STATUS_ABANDONED)
                            .set(WmsCallbackRetryEntity::getLastError, truncate(error.getMessage(), 500)));
        } catch (Exception ex) {
            log.error("[可靠回调] 更新放弃状态失败: id={}, error={}", id, ex.getMessage());
        }
    }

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

    /** 获取退避间隔（秒），超出数组长度使用最后一个值 */
    public int getBackoffSec(int retryCount) {
        int idx = Math.min(retryCount, retryBackoffSecs.length - 1);
        return retryBackoffSecs[idx];
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) return null;
        return s.length() <= maxLen ? s : s.substring(0, maxLen);
    }

    // ==================== 查询 & 重试管理 ====================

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

    public void resetRetry(Long id) {
        retryMapper.update(null,
                new LambdaUpdateWrapper<WmsCallbackRetryEntity>()
                        .eq(WmsCallbackRetryEntity::getId, id)
                        .set(WmsCallbackRetryEntity::getRetryCount, 0)
                        .set(WmsCallbackRetryEntity::getRetryStatus,
                                WmsCallbackRetryEntity.STATUS_PENDING)
                        .set(WmsCallbackRetryEntity::getNextRetryTime, LocalDateTime.now())
                        .set(WmsCallbackRetryEntity::getLastError, null));
        log.info("[可靠回调] 手动重置重试: id={}", id);
    }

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
        long failed = all.stream()
                .filter(e -> WmsCallbackRetryEntity.STATUS_FAILED.equals(e.getRetryStatus()))
                .count();
        long abandoned = all.stream()
                .filter(e -> WmsCallbackRetryEntity.STATUS_ABANDONED.equals(e.getRetryStatus()))
                .count();
        Map<String, Long> map = new LinkedHashMap<>();
        map.put("total", (long) all.size());
        map.put("pending", pending);
        map.put("success", success);
        map.put("failed", failed);
        map.put("abandoned", abandoned);
        return map;
    }
}
