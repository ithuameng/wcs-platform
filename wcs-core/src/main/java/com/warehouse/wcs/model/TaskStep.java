package com.warehouse.wcs.model;

import com.warehouse.wcs.utils.SnowflakeIdGenerator;

/**
 * 任务步骤定义
 *
 * 每个 TaskPlan 由多个 TaskStep 按序号串行执行。
 * 入库示例（正常路径）：
 *   stepNo=1, LATENT, CACHE-01 → DOCK-01
 *     expectFrom=HAS_RACK_GOODS, expectTo=FREE
 *     afterFrom=FREE,            afterTo=HAS_RACK_GOODS
 *   stepNo=2, CARRY,  DOCK-01 → STORE-03
 *     expectFrom=HAS_RACK_GOODS, expectTo=null（存储区不校验）
 *     afterFrom=HAS_RACK,        afterTo=null
 */
public class TaskStep {
    private String stepId;          // 步骤唯一ID
    private final String taskNo;          // 任务单号
    private final int stepNo;             // 步骤序号，从1开始
    private final StepType stepType;      // LATENT_AGV / CARRY_AGV
    private final String fromPosition;    // 源位置编码
    private final String toPosition;      // 目标位置编码
    private final PositionState expectFromState;  // 前置条件：源位期望状态
    private final PositionState expectToState;    // 前置条件：目标位期望状态
    private final PositionState afterFromState;   // 完成后源位应变为
    private final PositionState afterToState;     // 完成后目标位应变为
    private volatile String agvCommandId;          // 下发AGV后的命令ID（volatile 保证跨线程可见）
    private volatile StepStatus status;            // PENDING / EXECUTING / DONE / FAILED（volatile 保证跨线程可见）
    private volatile String failReason;            // 失败原因（volatile 保证跨线程可见）
    private volatile String requestData;           // 请求参数（JSON，编排阶段填写）
    private volatile String palletCode;            // 搬运的托盘码（取货完成时从 FROM 位暂存，最终完成时转移到 TO 位）
    private volatile String responseData;          // 返回参数（JSON，AGV 回调时填写）
    private volatile Integer agvStatus;            // 当前 AGV 状态: 0=init 1=已分解 2=已派发 3=任务中 4=已完成 5=已取消 6=异常
    private volatile boolean pickupCompleted;      // 取货是否已完成（持久化标记，重启后恢复）
    private final String storageAisleCode;         // 仓储位所在巷道（入库=目标存储位，出库=源存储位，补空架=null）
    private volatile long enqueuedAt;              // 入队时间戳（ms），供巷道优先调度防饥饿使用
    private volatile String assignedAgvId;         // 执行此步骤的 AGV 实例 ID（多AGV模式）
    private volatile Integer maxHeight;             // 入库任务的最大堆高（仅最后一步写入，单位按 WMS 约定）
    private volatile boolean agvReleased;          // AGV 槽位/并发许可是否已释放（防止重复释放，重试时重置）

    public TaskStep(String taskNo, int stepNo, StepType stepType,
                    String fromPosition, String toPosition,
                    PositionState expectFromState, PositionState expectToState,
                    PositionState afterFromState, PositionState afterToState,
                    String requestData, String storageAisleCode) {
        this.stepId = SnowflakeIdGenerator.nextStepId();
        this.taskNo = taskNo;
        this.stepNo = stepNo;
        this.stepType = stepType;
        this.fromPosition = fromPosition;
        this.toPosition = toPosition;
        this.expectFromState = expectFromState;
        this.expectToState = expectToState;
        this.afterFromState = afterFromState;
        this.afterToState = afterToState;
        this.status = StepStatus.PENDING;
        this.requestData = requestData;
        this.storageAisleCode = storageAisleCode;
    }

    /**
     * 从数据库恢复用的构造器（指定 stepId，非随机生成）
     */
    public TaskStep(String stepId, String taskNo, int stepNo, StepType stepType,
                    String fromPosition, String toPosition,
                    PositionState expectFromState, PositionState expectToState,
                    PositionState afterFromState, PositionState afterToState,
                    String requestData, String responseData, Integer agvStatus,
                    String storageAisleCode) {
        this.stepId = stepId;
        this.taskNo = taskNo;
        this.stepNo = stepNo;
        this.stepType = stepType;
        this.fromPosition = fromPosition;
        this.toPosition = toPosition;
        this.expectFromState = expectFromState;
        this.expectToState = expectToState;
        this.afterFromState = afterFromState;
        this.afterToState = afterToState;
        this.status = StepStatus.PENDING;
        this.requestData = requestData;
        this.responseData = responseData;
        this.agvStatus = agvStatus;
        this.storageAisleCode = storageAisleCode;
    }

    /** 生成 CAS 锁令牌（任务级别，与编排阶段预锁 token 一致） */
    public String lockToken(String positionCode) {
        return taskNo;
    }

    // ---------- Getter / Setter ----------

    public String getStepId() { return stepId; }
    public void setStepId(String stepId) { this.stepId = stepId; }
    public String getTaskNo() { return taskNo; }
    public int getStepNo() { return stepNo; }
    public StepType getStepType() { return stepType; }
    public String getFromPosition() { return fromPosition; }
    public String getToPosition() { return toPosition; }
    public PositionState getExpectFromState() { return expectFromState; }
    public PositionState getExpectToState() { return expectToState; }
    public PositionState getAfterFromState() { return afterFromState; }
    public PositionState getAfterToState() { return afterToState; }
    public String getAgvCommandId() { return agvCommandId; }
    public void setAgvCommandId(String agvCommandId) { this.agvCommandId = agvCommandId; }
    public StepStatus getStatus() { return status; }
    public void setStatus(StepStatus status) { this.status = status; }
    public String getFailReason() { return failReason; }
    public void setFailReason(String failReason) { this.failReason = failReason; }
    public String getRequestData() { return requestData; }
    public void setRequestData(String requestData) { this.requestData = requestData; }
    public String getResponseData() { return responseData; }
    public void setResponseData(String responseData) { this.responseData = responseData; }
    public Integer getAgvStatus() { return agvStatus; }
    public void setAgvStatus(Integer agvStatus) { this.agvStatus = agvStatus; }
    public boolean isPickupCompleted() { return pickupCompleted; }
    public void setPickupCompleted(boolean pickupCompleted) { this.pickupCompleted = pickupCompleted; }
    public String getPalletCode() { return palletCode; }
    public void setPalletCode(String palletCode) { this.palletCode = palletCode; }
    public String getStorageAisleCode() { return storageAisleCode; }
    public long getEnqueuedAt() { return enqueuedAt; }
    public void setEnqueuedAt(long enqueuedAt) { this.enqueuedAt = enqueuedAt; }
    public String getAssignedAgvId() { return assignedAgvId; }
    public void setAssignedAgvId(String assignedAgvId) { this.assignedAgvId = assignedAgvId; }
    public Integer getMaxHeight() { return maxHeight; }
    public void setMaxHeight(Integer maxHeight) { this.maxHeight = maxHeight; }
    public boolean isAgvReleased() { return agvReleased; }
    public void setAgvReleased(boolean agvReleased) { this.agvReleased = agvReleased; }

    @Override
    public String toString() {
        return String.format("Step{id=%s, task=%s, #%d, type=%s, %s → %s, expect=%s→%s, after=%s→%s, status=%s, agvStatus=%s}",
                stepId, taskNo, stepNo, stepType.name(),
                fromPosition, toPosition,
                expectFromState, expectToState,
                afterFromState, afterToState,
                status.getDesc(), agvStatus);
    }
}
