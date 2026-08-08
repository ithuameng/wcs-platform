package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 巷道指定接驳位配置实体 — 映射 t_aisle_dock_config 表
 *
 * 每个巷道可分别配置入库和出库的指定接驳位列表。
 * 启用后入库/出库编排时只从指定接驳位中查找，否则沿用现有按巷道+排优先级查找逻辑。
 */
@TableName("t_aisle_dock_config")
public class AisleDockConfigEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 巷道编码，如 A01 */
    private String aisleCode;

    /** 是否启用入库指定接驳位 */
    private Boolean inboundEnabled;

    /** 入库指定接驳位编码列表，逗号分隔 */
    private String inboundDockCodes;

    /** 是否启用出库指定接驳位 */
    private Boolean outboundEnabled;

    /** 出库指定接驳位编码列表（巷道级，逗号分隔） */
    private String outboundDockCodes;

    /**
     * 入库指定接驳位 — 排级配置，JSON 格式。
     * 例：{"1":["DOCK_A01_1","DOCK_A01_2"],"2":["DOCK_A01_3"]}
     * 不为空时表示启用排级模式，此时 inboundEnabled/inboundDockCodes 被忽略。
     */
    private String inboundDockCodesByRow;

    /**
     * 出库指定接驳位 — 排级配置，JSON 格式。
     * 不为空时表示启用排级模式，此时 outboundEnabled/outboundDockCodes 被忽略。
     */
    private String outboundDockCodesByRow;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;

    // ==================== getter/setter ====================

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getAisleCode() { return aisleCode; }
    public void setAisleCode(String aisleCode) { this.aisleCode = aisleCode; }

    public Boolean getInboundEnabled() { return inboundEnabled; }
    public void setInboundEnabled(Boolean inboundEnabled) { this.inboundEnabled = inboundEnabled; }

    public String getInboundDockCodes() { return inboundDockCodes; }
    public void setInboundDockCodes(String inboundDockCodes) { this.inboundDockCodes = inboundDockCodes; }

    public Boolean getOutboundEnabled() { return outboundEnabled; }
    public void setOutboundEnabled(Boolean outboundEnabled) { this.outboundEnabled = outboundEnabled; }

    public String getOutboundDockCodes() { return outboundDockCodes; }
    public void setOutboundDockCodes(String outboundDockCodes) { this.outboundDockCodes = outboundDockCodes; }

    public String getInboundDockCodesByRow() { return inboundDockCodesByRow; }
    public void setInboundDockCodesByRow(String inboundDockCodesByRow) { this.inboundDockCodesByRow = inboundDockCodesByRow; }

    public String getOutboundDockCodesByRow() { return outboundDockCodesByRow; }
    public void setOutboundDockCodesByRow(String outboundDockCodesByRow) { this.outboundDockCodesByRow = outboundDockCodesByRow; }

    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }

    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
}
