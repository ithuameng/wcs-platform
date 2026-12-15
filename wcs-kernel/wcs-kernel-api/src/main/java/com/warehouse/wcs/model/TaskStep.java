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
 *
 * S0 字段正交化：kind（做什么）与 vehicleClass（谁来做）解耦。
 * 存量路径 vehicleClass = 原 stepType.name()、kind = VEHICLE_MOVE，行为逐字段一致。
 */
public class TaskStep {
    private String stepId;          // 步骤唯一ID
    private final String taskNo;          // 任务单号
    private final int stepNo;             // 步骤序号，从1开始
    /** 步骤种类（执行语义）：与车辆品类正交，S0 恒为 VEHICLE_MOVE */
    private final StepKind kind;
    /** 车辆品类：LATENT / CARRY / ...；null 表示该步骤不占用车辆资源（S0 存量路径恒非 null） */
    private final String vehicleClass;
    /** 步骤专属参数（JSON，按 kind 解释；S0 恒为 null，持久化列已就位） */
    private volatile String stepConfig;
    /**
     * 兼容视图：vehicleClass 可解析为 StepType 时的强类型快照。
     * 新代码请使用 {@link #getVehicleClass()}；动态新品类（无法映射存量枚举）时为 null。
     */
    private final StepType stepType;      // 派生自 vehicleClass
    private final String fromPosition;    // 源位置编码
    private final String toPosition;      // 目标位置编码
    private final PositionState expectFromState;  // 前置条件：源位期望状态
    private final PositionState expectToState;    // 前置条件：目标位期望状态
    private final PositionState afterFromState;   // 完成后源位应变为
    private final PositionState afterToState;     // 完成后目标位应变为
    private volatile String agvCommandId;          // 下发AGV后的命令ID（volatile 保证跨线程可见）
    private volatile StepStatus status;            // PENDING / EXECUTING / DONE / FAILED（volatile 保证跨线程可见）
    private volatile String failReason;            // 失败原因（volatile 保证跨线程可见）
    private volatile DispatchBlock.Observation dispatchBlock;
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
    private volatile int retryCount;               // 自动重试已执行次数（P1-3，内存态：重启后任务已 FAILED，由人工接管）
    /**
     * 并行组ID（并行汇聚算子）：同一 fork/join 内的步骤共享同一组ID，null 表示串行步骤。
     * 组内成员在编译期被安排为连续步骤号，且按 branchNo 划分分支，分支内步骤仍严格串行。
     */
    private volatile String parallelGroup;
    /** 分支序号（0 起）；仅并行组内有效，串行步骤恒为 0 */
    private volatile int branchNo;
    /** 任务链编号；LIFO 倒库链使用 */
    private volatile String chainNo;
    /** 链内步骤序号；LIFO 倒库链使用 */
    private volatile Integer seqNo;
    /** 步骤业务角色：REHANDLE_OUT / TARGET_MOVE / REHANDLE_BACK / INBOUND / MOVE */
    private volatile String stepRole;

    /** 存量兼容构造器：vehicleClass = stepType.name()，kind = VEHICLE_MOVE */
    public TaskStep(String taskNo, int stepNo, StepType stepType,
                    String fromPosition, String toPosition,
                    PositionState expectFromState, PositionState expectToState,
                    PositionState afterFromState, PositionState afterToState,
                    String requestData, String storageAisleCode) {
        this(null, taskNo, stepNo, StepKind.VEHICLE_MOVE,
                stepType != null ? stepType.name() : null, null,
                fromPosition, toPosition,
                expectFromState, expectToState, afterFromState, afterToState,
                requestData, null, null, storageAisleCode);
    }

    /**
     * 存量兼容构造器（从数据库恢复用，指定 stepId，非随机生成）
     */
    public TaskStep(String stepId, String taskNo, int stepNo, StepType stepType,
                    String fromPosition, String toPosition,
                    PositionState expectFromState, PositionState expectToState,
                    PositionState afterFromState, PositionState afterToState,
                    String requestData, String responseData, Integer agvStatus,
                    String storageAisleCode) {
        this(stepId, taskNo, stepNo, StepKind.VEHICLE_MOVE,
                stepType != null ? stepType.name() : null, null,
                fromPosition, toPosition,
                expectFromState, expectToState, afterFromState, afterToState,
                requestData, responseData, agvStatus, storageAisleCode);
    }

    /**
     * 全量构造器：kind + vehicleClass + stepConfig 正交字段（新代码入口）。
     *
     * @param kind        步骤种类，null 时取默认 VEHICLE_MOVE
     * @param vehicleClass 车辆品类（主存储）；null 表示不占用车辆资源
     * @param stepConfig  kind 专属参数 JSON，可为 null
     */
    public TaskStep(String stepId, String taskNo, int stepNo, StepKind kind, String vehicleClass, String stepConfig,
                    String fromPosition, String toPosition,
                    PositionState expectFromState, PositionState expectToState,
                    PositionState afterFromState, PositionState afterToState,
                    String requestData, String responseData, Integer agvStatus,
                    String storageAisleCode) {
        this.stepId = stepId != null ? stepId : SnowflakeIdGenerator.nextStepId();
        this.taskNo = taskNo;
        this.stepNo = stepNo;
        this.kind = kind != null ? kind : StepKind.VEHICLE_MOVE;
        this.vehicleClass = vehicleClass;
        this.stepType = resolveStepType(vehicleClass);
        this.stepConfig = stepConfig;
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

    /** vehicleClass → 存量 StepType 枚举的容错映射，无法解析时视图置 null（不抛异常，保证重启恢复健壮性） */
    private static StepType resolveStepType(String vehicleClass) {
        if (vehicleClass == null) {
            return null;
        }
        try {
            return StepType.valueOf(vehicleClass);
        } catch (IllegalArgumentException e) {
            return null;
        }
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
    public StepKind getKind() { return kind; }
    public String getVehicleClass() { return vehicleClass; }
    public String getStepConfig() { return stepConfig; }
    public void setStepConfig(String stepConfig) { this.stepConfig = stepConfig; }
    /** @deprecated 语义收窄为 vehicleClass 的强类型视图，动态新品类时为 null；新代码用 {@link #getVehicleClass()} */
    @Deprecated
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
    public void setStatus(StepStatus status) {
        this.status = status;
        if (status == null || !status.isBlocked()) dispatchBlock = null;
    }
    /** 门禁判定先于状态切换。仅在执行器已将步骤置为 BLOCKED 后对外提供观测。 */
    public DispatchBlock.Observation dispatchBlock() {
        return status.isBlocked() ? dispatchBlock : null;
    }
    public void observeBlock(DispatchBlock reason, long now) {
        DispatchBlock.Observation previous = dispatchBlock();
        dispatchBlock = new DispatchBlock.Observation(reason, previous == null ? now : previous.since(), now);
    }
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
    public int getRetryCount() { return retryCount; }
    public void setRetryCount(int retryCount) { this.retryCount = retryCount; }
    public String getParallelGroup() { return parallelGroup; }
    public void setParallelGroup(String parallelGroup) { this.parallelGroup = parallelGroup; }
    public int getBranchNo() { return branchNo; }
    public void setBranchNo(int branchNo) { this.branchNo = branchNo; }
    public String getChainNo() { return chainNo; }
    public void setChainNo(String chainNo) { this.chainNo = chainNo; }
    public Integer getSeqNo() { return seqNo; }
    public void setSeqNo(Integer seqNo) { this.seqNo = seqNo; }
    public String getStepRole() { return stepRole; }
    public void setStepRole(String stepRole) { this.stepRole = stepRole; }
    /** 是否为并行汇聚组内的步骤 */
    public boolean isParallel() { return parallelGroup != null && !parallelGroup.isEmpty(); }

    /** 自动重试计数自增，返回第几次重试（从 1 开始） */
    public int incrementRetry() {
        return ++retryCount;
    }

    @Override
    public String toString() {
        return String.format("Step{id=%s, task=%s, #%d, type=%s, %s → %s, expect=%s→%s, after=%s→%s, status=%s, agvStatus=%s}",
                stepId, taskNo, stepNo,
                vehicleClass != null ? vehicleClass : String.valueOf(stepType),
                fromPosition, toPosition,
                expectFromState, expectToState,
                afterFromState, afterToState,
                status.getDesc(), agvStatus);
    }
}
