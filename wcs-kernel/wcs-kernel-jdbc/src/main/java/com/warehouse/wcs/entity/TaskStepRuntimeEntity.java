package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.warehouse.wcs.kernel.model.TaskStepRuntimeView;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 任务步骤运行态扩展 — 映射 t_task_step_runtime 表。
 *
 * <p>独立扩展表（不动 t_task_step 原有列与 INSERT 语句），承载两类持久化运行态：
 * SIGNAL_WAIT 绝对超时 deadline、补偿步骤标记与状态。目的是让编排器进程重启后
 * 能恢复这些状态，而不是丢失在内存里。</p>
 */
@TableName("t_task_step_runtime")
public class TaskStepRuntimeEntity implements TaskStepRuntimeView {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 步骤唯一ID（关联 t_task_step.step_id） */
    private String stepId;

    /** SIGNAL_WAIT 绝对超时时间戳(ms)，0/NULL 表示无超时 */
    private Long waitDeadline;

    /** 补偿步骤ID（标记该步骤已创建补偿，幂等） */
    private String compStepId;

    /** 补偿状态：COMPENSATING / DONE / FAILED / CANCELLED */
    private String compStatus;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getStepId() { return stepId; }
    public void setStepId(String stepId) { this.stepId = stepId; }
    public Long getWaitDeadline() { return waitDeadline; }
    public void setWaitDeadline(Long waitDeadline) { this.waitDeadline = waitDeadline; }
    public String getCompStepId() { return compStepId; }
    public void setCompStepId(String compStepId) { this.compStepId = compStepId; }
    public String getCompStatus() { return compStatus; }
    public void setCompStatus(String compStatus) { this.compStatus = compStatus; }
    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
}
