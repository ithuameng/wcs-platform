package com.warehouse.wcs.plc.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * PLC 设备配置实体 — 映射 t_plc_device 表
 *
 * 一个设备对应一台物理 PLC（S7-1200/1500/300/400/200 等）。
 * 业务侧通过 deviceCode 引用设备，无需关心 IP/机架/槽号等连接细节。
 */
@Data
@TableName("t_plc_device")
public class PlcDeviceEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 设备编码（唯一，业务侧引用） */
    private String deviceCode;

    /** 设备名称 */
    private String deviceName;

    /** PLC IP 地址 */
    private String ip;

    /** 端口，默认 102 */
    private Integer port;

    /** 机架号 rack */
    private Integer rack;

    /** 槽号 slot */
    private Integer slot;

    /** PLC 型号：S7-1200 / S7-1500 / S7-300 / S7-400 / S7-200 / S7-200_SMART（仅 S7 协议有效） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String plcType;

    /** 通信协议：S7（默认）/ MODBUS_TCP */
    private String protocol;

    /** Modbus 从站地址(unitId)，仅 protocol=MODBUS_TCP 时生效 */
    private Integer modbusUnitId;

    /** 连接超时(ms) */
    private Integer connectTimeout;

    /** 接收超时(ms) */
    private Integer receiveTimeout;

    /** 关联产品编码（t_plc_product.product_code），产品化模式下优先从产品继承配置 */
    private String productCode;

    /** 设备分组（如 入库区/出库区/输送线A段），用于批量管理和分组展示 */
    private String groupName;

    /** IO 模块工位映射（MODBUS_IO 专用）：8 路工位名，逗号分隔，如 "dock01,dock02,dock03,dock04,CH-05,CH-06,CH-07,CH-08" */
    private String stationMapping;

    /** 是否启用（1启用 0停用） */
    private Boolean enabled;

    /** 备注 */
    private String remark;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;
}
