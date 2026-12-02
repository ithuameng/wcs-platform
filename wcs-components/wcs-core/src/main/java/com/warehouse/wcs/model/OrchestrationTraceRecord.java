package com.warehouse.wcs.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 策略链编排全链路追踪记录
 *
 * 每次 buildWithStrategies() 调用生成一条，包含：
 * - 输入快照（源/目标库位、任务类型、巷道信息）
 * - 逐策略决策过程（候选位列表、排除原因、最终选择）
 * - 各阶段耗时分布
 * - 最终结果（成功/失败、命中策略名）
 */
public class OrchestrationTraceRecord {

    /** 追踪唯一 ID */
    private String traceId;

    /** 关联任务编号 */
    private String taskNo;

    /** 任务类型标签（如"入库(普通)"） */
    private String taskTypeLabel;

    /** 任务方向：INBOUND / OUTBOUND / REPLENISH / MOVE */
    private String taskDirection;

    /** 源库位编码 */
    private String sourceCode;

    /** 源库位期望状态 */
    private PositionState sourceExpect;

    /** 源库位区域 */
    private ZoneType sourceZone;

    /** 目标库位编码 */
    private String targetCode;

    /** 目标库位期望状态 */
    private PositionState targetExpect;

    /** 目标库位区域 */
    private ZoneType targetZone;

    /** 存储位所在巷道编码 */
    private String storageAisleCode;

    /** 存储位排号 */
    private Integer storageRowNo;

    /** 是否成功编排 */
    private boolean success;

    /** 最终命中策略名称（成功时） */
    private String finalStrategy;

    /** 最终命中图策略的图编码（非图策略或未命中时为 null） */
    private String graphCode;

    /** 编排期锁定的策略图版本号（非图策略或未命中时为 null） */
    private Integer graphVersion;

    /** 所有失败原因汇总（失败时） */
    private List<String> failureReasons;

    /** 逐策略决策追踪 */
    private List<StrategyDecisionTrace> strategyTraces;

    /** 阶段耗时（纳秒） */
    private PhaseTiming phaseTiming;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 最后尝试时间（失败记录去重更新时用） */
    private LocalDateTime lastAttemptAt;

    /** 同一失败记录的重试次数 */
    private int retryCount;

    /** 格式化耗时（微秒） */
    private PhaseTimingMs phaseTimingMs;

    public OrchestrationTraceRecord() {
        this.traceId = UUID.randomUUID().toString().substring(0, 8);
        this.strategyTraces = new ArrayList<>();
        this.failureReasons = new ArrayList<>();
        this.createdAt = LocalDateTime.now();
        this.lastAttemptAt = this.createdAt;
        this.retryCount = 0;
    }

    public OrchestrationTraceRecord(String taskNo, String taskTypeLabel, String taskDirection) {
        this();
        this.taskNo = taskNo;
        this.taskTypeLabel = taskTypeLabel;
        this.taskDirection = taskDirection;
    }

    // ==================== Getter / Setter ====================

    public String getTraceId() { return traceId; }
    public void setTraceId(String traceId) { this.traceId = traceId; }

    public String getTaskNo() { return taskNo; }
    public void setTaskNo(String taskNo) { this.taskNo = taskNo; }

    public String getTaskTypeLabel() { return taskTypeLabel; }
    public void setTaskTypeLabel(String taskTypeLabel) { this.taskTypeLabel = taskTypeLabel; }

    public String getTaskDirection() { return taskDirection; }
    public void setTaskDirection(String taskDirection) { this.taskDirection = taskDirection; }

    public String getSourceCode() { return sourceCode; }
    public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }

    public PositionState getSourceExpect() { return sourceExpect; }
    public void setSourceExpect(PositionState sourceExpect) { this.sourceExpect = sourceExpect; }

    public ZoneType getSourceZone() { return sourceZone; }
    public void setSourceZone(ZoneType sourceZone) { this.sourceZone = sourceZone; }

    public String getTargetCode() { return targetCode; }
    public void setTargetCode(String targetCode) { this.targetCode = targetCode; }

    public PositionState getTargetExpect() { return targetExpect; }
    public void setTargetExpect(PositionState targetExpect) { this.targetExpect = targetExpect; }

    public ZoneType getTargetZone() { return targetZone; }
    public void setTargetZone(ZoneType targetZone) { this.targetZone = targetZone; }

    public String getStorageAisleCode() { return storageAisleCode; }
    public void setStorageAisleCode(String storageAisleCode) { this.storageAisleCode = storageAisleCode; }

    public Integer getStorageRowNo() { return storageRowNo; }
    public void setStorageRowNo(Integer storageRowNo) { this.storageRowNo = storageRowNo; }

    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }

    public String getFinalStrategy() { return finalStrategy; }
    public void setFinalStrategy(String finalStrategy) { this.finalStrategy = finalStrategy; }

    public String getGraphCode() { return graphCode; }
    public void setGraphCode(String graphCode) { this.graphCode = graphCode; }

    public Integer getGraphVersion() { return graphVersion; }
    public void setGraphVersion(Integer graphVersion) { this.graphVersion = graphVersion; }

    public List<String> getFailureReasons() { return failureReasons; }
    public void setFailureReasons(List<String> failureReasons) { this.failureReasons = failureReasons; }

    public List<StrategyDecisionTrace> getStrategyTraces() { return strategyTraces; }
    public void setStrategyTraces(List<StrategyDecisionTrace> strategyTraces) { this.strategyTraces = strategyTraces; }

    public PhaseTiming getPhaseTiming() { return phaseTiming; }
    public void setPhaseTiming(PhaseTiming phaseTiming) { this.phaseTiming = phaseTiming; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getLastAttemptAt() { return lastAttemptAt; }
    public void setLastAttemptAt(LocalDateTime lastAttemptAt) { this.lastAttemptAt = lastAttemptAt; }

    public int getRetryCount() { return retryCount; }
    public void setRetryCount(int retryCount) { this.retryCount = retryCount; }

    public PhaseTimingMs getPhaseTimingMs() { return phaseTimingMs; }
    public void setPhaseTimingMs(PhaseTimingMs phaseTimingMs) { this.phaseTimingMs = phaseTimingMs; }

    public void addStrategyTrace(StrategyDecisionTrace trace) {
        this.strategyTraces.add(trace);
    }

    public void addFailureReason(String reason) {
        this.failureReasons.add(reason);
    }

    /**
     * 将纳秒计时转为微秒（更易读）
     */
    public void convertTimingToMs() {
        if (phaseTiming != null) {
            this.phaseTimingMs = phaseTiming.toMilliseconds();
        }
    }

    /**
     * 格式化创建时间
     */
    public String getCreatedAtStr() {
        if (createdAt == null) return "";
        return createdAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
    }

    /**
     * 格式化最后尝试时间
     */
    public String getLastAttemptAtStr() {
        if (lastAttemptAt == null) return "";
        return lastAttemptAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"));
    }

    // ==================== 内嵌类：毫秒计时 ====================

    public static class PhaseTimingMs {
        public long validationUs;
        public long preLockUs;
        public long contextBuildUs;
        public long strategiesTotalUs;
        public long totalUs;

        public long getValidationUs() { return validationUs; }
        public long getPreLockUs() { return preLockUs; }
        public long getContextBuildUs() { return contextBuildUs; }
        public long getStrategiesTotalUs() { return strategiesTotalUs; }
        public long getTotalUs() { return totalUs; }
    }
}
