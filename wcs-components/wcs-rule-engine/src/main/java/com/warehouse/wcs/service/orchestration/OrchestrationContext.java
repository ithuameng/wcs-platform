package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StrategyDecisionTrace;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.position.PositionService;

import java.util.ArrayList;
import java.util.List;

/**
 * 编排上下文
 *
 * 封装策略执行所需的所有信息，由编排器在完成前置校验和预锁后传入。
 * 策略通过此上下文访问 PositionService 和已锁定的源/目标位编码。
 *
 * v3.3 新增 failureReasons：策略返回 null 前写入失败原因，供编排器汇总日志。
 */
public class OrchestrationContext {

    private final PositionService positionService;
    private final String taskNo;

    /** WMS 下发的源位编码（已预锁），入库时为 INBOUND_BUFFER/OUTBOUND_BUFFER，出库时为 STORAGE，补空架时为 DOCK */
    private final String sourceCode;
    /** 源位预锁期望状态 */
    private final PositionState sourceExpectState;
    /** 源位所属区域类型（入库可为 INBOUND_BUFFER 或 OUTBOUND_BUFFER，供策略选择 FREE 接收位时使用） */
    private final ZoneType sourceZoneType;

    /** 源位区域编码字符串（配置驱动版本，兼容硬编码枚举） */
    private final String sourceZoneCode;

    /** 任务方向：INBOUND / OUTBOUND / REPLENISH / MOVE */
    private final String taskDirection;

    /** 任务类型标签（如 "入库" / "余料回库" / "出库"），由 TaskOrchestrator 根据配置决定 */
    private final String taskTypeLabel;

    /** WMS 下发的目标位编码（已预锁），入库时为 STORAGE，出库时为 OUTBOUND_BUFFER，补空架时为 INBOUND_BUFFER */
    private final String targetCode;
    /** 目标位预锁期望状态 */
    private final PositionState targetExpectState;

    /**
     * 仓储位（STORAGE）所在的巷道编号。
     * 入库时为 targetCode（目标存储位）的巷道，出库时为 sourceCode（源存储位）的巷道。
     * DOCK 查找必须与该巷道一致。
     */
    private final String storageAisleCode;

    /**
     * 仓储位（STORAGE）所在的排号（沿巷道纵深序号，1-based）。
     * 入库时为 targetCode 的排号，出库时为 sourceCode 的排号。
     * DOCK 查找优先使用同排接驳位，减少搬运AGV横向移动距离。
     */
    private final Integer storageRowNo;

    /** 策略失败原因列表（各策略返回 null 前写入），供编排器汇总日志 */
    private final List<String> failureReasons = new ArrayList<>();

    /**
     * 当前策略的决策追踪记录。
     * 由 TaskOrchestrator 在每次策略尝试前设置，策略在 build() 期间写入候选位和决策依据。
     */
    private StrategyDecisionTrace currentStrategyTrace;

    public OrchestrationContext(PositionService positionService,
                                String taskNo,
                                String sourceCode, PositionState sourceExpectState,
                                String targetCode, PositionState targetExpectState,
                                ZoneType sourceZoneType,
                                String storageAisleCode,
                                Integer storageRowNo) {
        this(positionService, taskNo, sourceCode, sourceExpectState, targetCode, targetExpectState,
                sourceZoneType, sourceZoneType != null ? sourceZoneType.getCode() : null,
                null, null, storageAisleCode, storageRowNo);
    }

    public OrchestrationContext(PositionService positionService,
                                String taskNo,
                                String sourceCode, PositionState sourceExpectState,
                                String targetCode, PositionState targetExpectState,
                                ZoneType sourceZoneType,
                                String sourceZoneCode,
                                String taskDirection,
                                String taskTypeLabel,
                                String storageAisleCode,
                                Integer storageRowNo) {
        this.positionService = positionService;
        this.taskNo = taskNo;
        this.sourceCode = sourceCode;
        this.sourceExpectState = sourceExpectState;
        this.targetCode = targetCode;
        this.targetExpectState = targetExpectState;
        this.sourceZoneType = sourceZoneType;
        this.sourceZoneCode = sourceZoneCode;
        this.taskDirection = taskDirection;
        this.taskTypeLabel = taskTypeLabel;
        this.storageAisleCode = storageAisleCode;
        this.storageRowNo = storageRowNo;
    }

    // ---------- Getter ----------

    public PositionService getPositionService() { return positionService; }
    public String getTaskNo() { return taskNo; }
    public String getSourceCode() { return sourceCode; }
    public PositionState getSourceExpectState() { return sourceExpectState; }
    public ZoneType getSourceZoneType() { return sourceZoneType; }
    public String getSourceZoneCode() { return sourceZoneCode; }
    public String getTaskDirection() { return taskDirection; }
    public String getTaskTypeLabel() { return taskTypeLabel; }
    public String getTargetCode() { return targetCode; }
    public PositionState getTargetExpectState() { return targetExpectState; }
    public String getStorageAisleCode() { return storageAisleCode; }
    public Integer getStorageRowNo() { return storageRowNo; }

    /**
     * 判断是否为入库方向（包含余料回库等所有缓存区→存储区的流向）
     */
    public boolean isInboundDirection() {
        return "INBOUND".equals(taskDirection);
    }

    /**
     * 判断是否为出库方向
     */
    public boolean isOutboundDirection() {
        return "OUTBOUND".equals(taskDirection);
    }

    // ==================== 失败原因收集 ====================

    /**
     * 记录策略失败原因。策略返回 null 前应调用此方法，便于编排器汇总排查。
     */
    public void addFailureReason(String strategyName, String reason) {
        failureReasons.add("[" + strategyName + "] " + reason);
    }

    /**
     * 获取所有策略失败原因（按调用顺序排列）
     */
    public List<String> getFailureReasons() {
        return failureReasons;
    }

    /**
     * 是否已有失败原因记录
     */
    public boolean hasFailureReasons() {
        return !failureReasons.isEmpty();
    }

    // ==================== 策略决策追踪 ====================

    /**
     * 初始化当前策略的追踪记录（由 TaskOrchestrator 在策略尝试前调用）
     */
    public void initStrategyTrace(int index, String strategyName) {
        this.currentStrategyTrace = new StrategyDecisionTrace(index, strategyName);
    }

    /**
     * 获取当前策略的追踪记录（策略 build() 期间读写）
     */
    public StrategyDecisionTrace getCurrentStrategyTrace() {
        return currentStrategyTrace;
    }

    /**
     * 添加候选位置到当前策略追踪
     */
    public void traceCandidate(StrategyDecisionTrace.CandidatePosition candidate) {
        if (currentStrategyTrace != null) {
            currentStrategyTrace.addCandidate(candidate);
        }
    }

    /**
     * 标记策略成功并记录步骤摘要
     */
    public void traceSuccess(List<StrategyDecisionTrace.StepSummary> steps) {
        if (currentStrategyTrace != null) {
            currentStrategyTrace.setSuccess(true);
            if (steps != null) {
                currentStrategyTrace.setSteps(steps);
            }
        }
    }

    /**
     * 标记策略失败并记录原因
     */
    public void traceFailure(String reason, String detail) {
        if (currentStrategyTrace != null) {
            currentStrategyTrace.setSuccess(false);
            currentStrategyTrace.setFailureReason(reason);
            currentStrategyTrace.setFailureDetail(detail);
        }
    }
}
