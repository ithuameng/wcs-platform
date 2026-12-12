package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.*;

/**
 * 任务步骤实体 — 映射 t_task_step 表
 */
@TableName("t_task_step")
public class TaskStepEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 步骤唯一ID，如 STEP_xxx */
    private String stepId;

    /** 所属任务单号 */
    private String taskNo;

    /** 步骤序号，从1开始 */
    private Integer stepNo;

    /** AGV类型：LATENT / CARRY */
    private String stepType;

    /** 步骤种类：VEHICLE_MOVE（S0 恒为该默认值，后续阶段扩展非车辆种类） */
    private String stepKind;

    /** 步骤专属参数(JSON，按步骤种类解释；S0 恒为 null) */
    private String stepConfig;

    /** 源位置编码 */
    private String fromPosition;

    /** 目标位置编码 */
    private String toPosition;

    /** 期望源位状态（null=不校验/存储区） */
    private String expectFromState;

    /** 期望目标位状态（null=不校验/存储区） */
    private String expectToState;

    /** 完成后源位状态 */
    private String afterFromState;

    /** 完成后目标位状态 */
    private String afterToState;

    /** 下发的AGV命令ID */
    private String agvCommandId;

    /** 步骤状态：PENDING / EXECUTING / DONE / FAILED */
    private String status;

    /** 失败原因 */
    private String failReason;

    /** 请求参数（JSON，编排阶段填写） */
    private String requestData;

    /** 返回参数（JSON，AGV 回调时填写） */
    private String responseData;

    /** 搬运的托盘码（取货完成时从 FROM 位提取暂存，最终完成时转移到 TO 位） */
    private String palletCode;

    /** 仓储位所在巷道（入库=目标存储位，出库=源存储位，补空架=null） */
    private String storageAisleCode;

    /** 指派 AGV 编号，如 LATENT-01 */
    private String assignedAgvId;

    /** 入库任务最大堆高（仅最后一步保存，单位按 WMS 约定） */
    private Integer maxHeight;

    /** 当前 AGV 状态：0=init 1=已分解 2=已派发 3=任务中 4=已完成 5=已取消 6=异常 */
    private Integer agvStatus;

    /** 取货是否已完成：0=未完成 1=已完成 */
    private Integer pickupCompleted;

    /** 并行组ID（并行汇聚算子）；null 表示串行步骤 */
    private String parallelGroup;

    /** 分支序号（0 起）；仅并行组内有效 */
    private Integer branchNo;

    /** 任务链编号；LIFO 倒库链使用 */
    private String chainNo;

    /** 链内步骤序号；LIFO 倒库链使用 */
    private Integer seqNo;

    /** 步骤业务角色：REHANDLE_OUT / TARGET_MOVE / REHANDLE_BACK / INBOUND / MOVE */
    private String stepRole;

    // ========== Getter / Setter ==========

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getStepId() { return stepId; }
    public void setStepId(String stepId) { this.stepId = stepId; }

    public String getTaskNo() { return taskNo; }
    public void setTaskNo(String taskNo) { this.taskNo = taskNo; }

    public Integer getStepNo() { return stepNo; }
    public void setStepNo(Integer stepNo) { this.stepNo = stepNo; }

    public String getStepType() { return stepType; }
    public void setStepType(String stepType) { this.stepType = stepType; }

    public String getStepKind() { return stepKind; }
    public void setStepKind(String stepKind) { this.stepKind = stepKind; }

    public String getStepConfig() { return stepConfig; }
    public void setStepConfig(String stepConfig) { this.stepConfig = stepConfig; }

    public String getFromPosition() { return fromPosition; }
    public void setFromPosition(String fromPosition) { this.fromPosition = fromPosition; }

    public String getToPosition() { return toPosition; }
    public void setToPosition(String toPosition) { this.toPosition = toPosition; }

    public String getExpectFromState() { return expectFromState; }
    public void setExpectFromState(String expectFromState) { this.expectFromState = expectFromState; }

    public String getExpectToState() { return expectToState; }
    public void setExpectToState(String expectToState) { this.expectToState = expectToState; }

    public String getAfterFromState() { return afterFromState; }
    public void setAfterFromState(String afterFromState) { this.afterFromState = afterFromState; }

    public String getAfterToState() { return afterToState; }
    public void setAfterToState(String afterToState) { this.afterToState = afterToState; }

    public String getAgvCommandId() { return agvCommandId; }
    public void setAgvCommandId(String agvCommandId) { this.agvCommandId = agvCommandId; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getFailReason() { return failReason; }
    public void setFailReason(String failReason) { this.failReason = failReason; }

    public String getRequestData() { return requestData; }
    public void setRequestData(String requestData) { this.requestData = requestData; }

    public String getResponseData() { return responseData; }
    public void setResponseData(String responseData) { this.responseData = responseData; }

    public String getAssignedAgvId() { return assignedAgvId; }
    public void setAssignedAgvId(String assignedAgvId) { this.assignedAgvId = assignedAgvId; }

    public Integer getMaxHeight() { return maxHeight; }
    public void setMaxHeight(Integer maxHeight) { this.maxHeight = maxHeight; }

    public Integer getAgvStatus() { return agvStatus; }
    public void setAgvStatus(Integer agvStatus) { this.agvStatus = agvStatus; }

    public String getPalletCode() { return palletCode; }
    public void setPalletCode(String palletCode) { this.palletCode = palletCode; }

    public Integer getPickupCompleted() { return pickupCompleted; }
    public void setPickupCompleted(Integer pickupCompleted) { this.pickupCompleted = pickupCompleted; }

    public String getStorageAisleCode() { return storageAisleCode; }
    public void setStorageAisleCode(String storageAisleCode) { this.storageAisleCode = storageAisleCode; }

    public String getParallelGroup() { return parallelGroup; }
    public void setParallelGroup(String parallelGroup) { this.parallelGroup = parallelGroup; }

    public Integer getBranchNo() { return branchNo; }
    public void setBranchNo(Integer branchNo) { this.branchNo = branchNo; }

    public String getChainNo() { return chainNo; }
    public void setChainNo(String chainNo) { this.chainNo = chainNo; }

    public Integer getSeqNo() { return seqNo; }
    public void setSeqNo(Integer seqNo) { this.seqNo = seqNo; }

    public String getStepRole() { return stepRole; }
    public void setStepRole(String stepRole) { this.stepRole = stepRole; }
}
