package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 蓄单池订单实体 — 映射 t_pooled_order 表
 *
 * 程序重启后从该表恢复蓄单池中尚未编排的订单。
 */
@TableName("t_pooled_order")
public class PooledOrderEntity {

    /** 任务单号，主键 */
    @TableId(type = IdType.INPUT)
    private String taskNo;

    /** 任务类型：INBOUND / OUTBOUND */
    private String taskType;

    /** 源位置编码 */
    private String fromCode;

    /** 目标位置编码 */
    private String toCode;

    /** 所属通道（巷道） */
    private String storageAisleCode;

    /** 优先级 */
    private Integer priority;

    /** 状态：POOLING / ORCHESTRATING / ORCHESTRATED / FAILED / CANCELLED */
    private String status;

    /** 入池时间 */
    private LocalDateTime createTime;

    /** 入库最大堆高（仅入库单有值，单位按 WMS 约定） */
    private Integer maxHeight;

    // ========== Getter / Setter ==========

    public String getTaskNo() { return taskNo; }
    public void setTaskNo(String taskNo) { this.taskNo = taskNo; }

    public String getTaskType() { return taskType; }
    public void setTaskType(String taskType) { this.taskType = taskType; }

    public String getFromCode() { return fromCode; }
    public void setFromCode(String fromCode) { this.fromCode = fromCode; }

    public String getToCode() { return toCode; }
    public void setToCode(String toCode) { this.toCode = toCode; }

    public String getStorageAisleCode() { return storageAisleCode; }
    public void setStorageAisleCode(String storageAisleCode) { this.storageAisleCode = storageAisleCode; }

    public Integer getPriority() { return priority; }
    public void setPriority(Integer priority) { this.priority = priority; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }

    public Integer getMaxHeight() { return maxHeight; }
    public void setMaxHeight(Integer maxHeight) { this.maxHeight = maxHeight; }
}
