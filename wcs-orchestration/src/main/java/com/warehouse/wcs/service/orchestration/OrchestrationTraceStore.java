package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.event.TraceChangedEvent;
import com.warehouse.wcs.model.OrchestrationTraceRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * 编排追踪记录存储（内存环形缓冲）
 *
 * 存储最近 N 条编排追踪记录，前端轮询查询。
 * 线程安全：ConcurrentLinkedDeque + AtomicInteger。
 * 每存入一条记录，推送 TraceChangedEvent → WebSocket 通知前端刷新。
 */
@Component
public class OrchestrationTraceStore {

    private static final Logger log = LoggerFactory.getLogger(OrchestrationTraceStore.class);

    /** 最大存储条数 */
    private static final int MAX_RECORDS = 500;

    /** 环形缓冲 */
    private final ConcurrentLinkedDeque<OrchestrationTraceRecord> records;

    /** 总记录数计数器 */
    private final AtomicInteger totalCount;

    /** 初始化时间 */
    private final long initTime;

    @Autowired(required = false)
    private ApplicationEventPublisher eventPublisher;

    public OrchestrationTraceStore() {
        this.records = new ConcurrentLinkedDeque<>();
        this.totalCount = new AtomicInteger(0);
        this.initTime = System.currentTimeMillis();
        log.info("[OrchestrationTraceStore] 追踪存储初始化完成, maxSize={}", MAX_RECORDS);
    }

    /**
     * 存储一条追踪记录。
     * 失败记录按 taskNo 去重：同一任务只保留一条失败记录，
     * 重试时更新最后尝试时间、重试次数和最新决策信息，
     * 避免蓄单池重试循环产生大量重复数据。
     * 成功记录始终追加，保留完整历史。
     */
    public void store(OrchestrationTraceRecord record) {
        if (record == null) return;

        if (record.isSuccess()) {
            // 成功后移除同一 taskNo 的旧失败记录（蓄单池重试已成功）
            records.removeIf(r -> !r.isSuccess() && record.getTaskNo().equals(r.getTaskNo()));
        } else {
            // 失败记录去重：查找同一 taskNo 的已有失败记录
            OrchestrationTraceRecord existing = records.stream()
                    .filter(r -> !r.isSuccess() && record.getTaskNo().equals(r.getTaskNo()))
                    .findFirst()
                    .orElse(null);
            if (existing != null) {
                // 复用原 traceId，累加重试次数，更新时间轴与决策信息
                existing.setRetryCount(existing.getRetryCount() + 1);
                existing.setLastAttemptAt(LocalDateTime.now());
                existing.setFailureReasons(record.getFailureReasons());
                existing.setFinalStrategy(record.getFinalStrategy());
                existing.setStrategyTraces(record.getStrategyTraces());
                existing.setPhaseTiming(record.getPhaseTiming());
                existing.convertTimingToMs();
                return;
            }
        }

        records.addFirst(record);
        while (records.size() > MAX_RECORDS) {
            records.pollLast();
        }
        totalCount.incrementAndGet();

        // 推送 WS 事件，通知前端刷新追踪列表
        if (eventPublisher != null) {
            try {
                eventPublisher.publishEvent(new TraceChangedEvent(
                        record.getTraceId(), record.getTaskNo(), record.isSuccess()));
            } catch (Exception e) {
                log.warn("[OrchestrationTraceStore] 追踪事件发布失败: traceId={}", record.getTraceId(), e.getMessage());
            }
        }
    }

    /**
     * 获取最近 N 条记录（摘要级别，不含完整候选列表）
     */
    public List<OrchestrationTraceRecord> getRecent(int limit) {
        return records.stream()
                .limit(limit)
                .collect(Collectors.toList());
    }

    /**
     * 获取最近 N 条记录（全量数据）
     */
    public List<OrchestrationTraceRecord> getRecentFull(int limit) {
        return records.stream()
                .limit(limit)
                .collect(Collectors.toList());
    }

    /**
     * 根据 traceId 获取单条记录
     */
    public OrchestrationTraceRecord getByTraceId(String traceId) {
        return records.stream()
                .filter(r -> r.getTraceId().equals(traceId))
                .findFirst()
                .orElse(null);
    }

    /**
     * 根据 taskNo 获取相关记录
     */
    public List<OrchestrationTraceRecord> getByTaskNo(String taskNo) {
        return records.stream()
                .filter(r -> taskNo.equals(r.getTaskNo()))
                .collect(Collectors.toList());
    }

    /**
     * 清空所有记录
     */
    public void clear() {
        records.clear();
        totalCount.set(0);
    }

    /**
     * 获取统计信息
     */
    public Map<String, Object> getStats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalCount", totalCount.get());
        stats.put("currentSize", records.size());
        stats.put("maxSize", MAX_RECORDS);
        stats.put("initTime", new Date(initTime).toString());

        // 成功/失败计数
        long successCount = records.stream().filter(OrchestrationTraceRecord::isSuccess).count();
        long failureCount = records.size() - successCount;
        stats.put("successCount", successCount);
        stats.put("failureCount", failureCount);

        // 各任务方向计数
        Map<String, Long> directionCounts = records.stream()
                .collect(Collectors.groupingBy(
                        r -> r.getTaskDirection() != null ? r.getTaskDirection() : "UNKNOWN",
                        Collectors.counting()));
        stats.put("directionCounts", directionCounts);

        // 最近100条的平均耗时
        if (!records.isEmpty()) {
            double avgUs = records.stream()
                    .limit(100)
                    .filter(r -> r.getPhaseTiming() != null)
                    .mapToLong(r -> r.getPhaseTiming().getTotalNanos() / 1000)
                    .average()
                    .orElse(0);
            stats.put("avgTotalUs", Math.round(avgUs));
        }

        return stats;
    }

    /**
     * 按任务方向过滤
     */
    public List<OrchestrationTraceRecord> getByDirection(String direction, int limit) {
        return records.stream()
                .filter(r -> direction.equals(r.getTaskDirection()))
                .limit(limit)
                .collect(Collectors.toList());
    }
}