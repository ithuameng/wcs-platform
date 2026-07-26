package com.warehouse.wcs.plc.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * PLC 变量点表实体 — 映射 t_plc_variable 表
 *
 * 把"业务变量名"与"PLC 物理地址"解耦：业务侧只按 varName 读写，
 * 地址/类型/轮询策略全部配置化，从而一套代码适配任意 PLC 点位布局。
 */
@Data
@TableName("t_plc_variable")
public class PlcVariableEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 关联设备编码 */
    private String deviceCode;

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

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;
}
