package com.warehouse.simulator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 活跃通道持久化实体
 *
 * 存储当前蓄单周期内锁定的活跃通道列表，重启后恢复
 */
@TableName("t_active_channel")
public class ActiveChannelEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 通道编码，如 A01 */
    private String aisleCode;

    /** 排序号（越小越靠前） */
    private Integer sortOrder;

    /** 创建时间 */
    private LocalDateTime createTime;

    // ==================== getter/setter ====================

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getAisleCode() { return aisleCode; }
    public void setAisleCode(String aisleCode) { this.aisleCode = aisleCode; }

    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }

    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }
}
