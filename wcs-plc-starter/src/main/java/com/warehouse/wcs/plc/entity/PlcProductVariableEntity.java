package com.warehouse.wcs.plc.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * PLC 产品物模型点表实体 — 映射 t_plc_product_variable 表
 *
 * <p>对应 NexIoT「产品物模型」概念：点表定义在某类产品上，设备从产品继承，
 * 避免同型号 N 台设备逐台重复录入相同的 DB 块点表（方式 A：克隆快照）。
 * 设备创建时由 PlcDeviceService 将本表的点克隆到 t_plc_variable（deviceCode 维度）。
 */
@Data
@TableName("t_plc_product_variable")
public class PlcProductVariableEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 关联产品编码 */
    private String productCode;

    /** 变量名（业务侧引用，如 agvArrived） */
    private String varName;

    /** PLC 地址，如 DB1.DBX0.0 / DB1.DBD4 / M0.0 / I0.0 / Q0.0 */
    private String varAddress;

    /** 数据类型：BOOL/INT/UINT/DINT/UDINT/REAL/LREAL/BYTE/STRING */
    private String dataType;

    /** 读写方向：READ/WRITE/READ_WRITE */
    @TableField("rw_direction")
    private String readWrite;

    /** 写后回读校验：true=写入后读回比对，不一致则视为写入失败(抛异常) */
    @TableField("write_verify")
    private Boolean writeVerify;

    /** 是否轮询（1轮询 0不轮询） */
    private Boolean pollEnable;

    /** 轮询间隔(ms)，仅 pollEnable=1 时生效 */
    private Integer pollInterval;

    /** STRING 类型读取长度（0=按 S7 字符串协议自动解析） */
    private Integer strLength;

    /** 备注 */
    private String remark;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
