package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDateTime;

/**
 * 任务计划实体 — 映射 t_task_plan 表
 */
@TableName("t_task_plan")
public class TaskPlanEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 任务单号，唯一 */
    private String taskNo;

    /** 任务类型：INBOUND / OUTBOUND / CROSS_AREA_REPLENISH */
    private String taskType;

    /** 任务来源：WMS / SYSTEM / MANUAL */
    private String source;

    /** 当前步骤指针（0-based，-1=未开始） */
    private Integer currentStepIndex;

    /** 总步骤数 */
    private Integer totalSteps;

    /** 整体状态：CREATED / EXECUTING / DONE / FAILED */
    private String status;

    /** WMS下发的源位置 */
    private String fromCode;

    /** WMS下发的目标位置 */
    private String toCode;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    // ========== Getter / Setter ==========

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTaskNo() { return taskNo; }
    public void setTaskNo(String taskNo) { this.taskNo = taskNo; }

    public String getTaskType() { return taskType; }
    public void setTaskType(String taskType) { this.taskType = taskType; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }

    public Integer getCurrentStepIndex() { return currentStepIndex; }
    public void setCurrentStepIndex(Integer currentStepIndex) { this.currentStepIndex = currentStepIndex; }

    public Integer getTotalSteps() { return totalSteps; }
    public void setTotalSteps(Integer totalSteps) { this.totalSteps = totalSteps; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }

    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }

    public String getFromCode() { return fromCode; }
    public void setFromCode(String fromCode) { this.fromCode = fromCode; }

    public String getToCode() { return toCode; }
    public void setToCode(String toCode) { this.toCode = toCode; }
}
