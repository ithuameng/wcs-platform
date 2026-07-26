package com.warehouse.wcs.plc.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * PLC 产品模板实体 — 映射 t_plc_product 表
 *
 * <p>对应 NexIoT 的「产品 Product」概念：
 * 一个 Product 定义了一类设备的协议、默认连接参数、默认轮询策略。
 * 设备（t_plc_device）通过 product_code 关联产品，继承默认配置。
 * 从而：新增同类设备时无需重复填协议/参数，选产品即可。
 */
@Data
@TableName("t_plc_product")
public class PlcProductEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 产品编码（唯一） */
    private String productCode;

    /** 产品名称 */
    private String productName;

    /**
     * 通信协议：S7 / MODBUS_TCP / MODBUS_IO
     * MODBUS_IO 为专门处理离散输入/线圈的 IO 模块产品类型
     */
    private String protocol;

    /** PLC 型号（仅 S7 有效）：S7-1200/S7-1500/S7-300/S7-400/S7-200 */
    private String plcType;

    /** 默认设备 IP */
    private String defaultIp;

    /** 默认端口 */
    private Integer defaultPort;

    /** 默认机架号 */
    private Integer defaultRack;

    /** 默认槽号 */
    private Integer defaultSlot;

    /** 默认 Modbus 从站地址 (unitId) */
    private Integer defaultUnitId;

    /** 默认轮询间隔(ms) */
    private Integer defaultPollInterval;

    /** 物模型版本号，点表每次变更后自增，用于差量同步追溯 */
    private Integer version;

    /** 是否启用 */
    private Boolean enabled;

    /** 备注 */
    private String remark;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
