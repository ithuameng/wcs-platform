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

    /**
     * 工程量换算斜率：读出值 = 原始值 * scale + offset（null/0 视为不换算）。
     * 例：设备读 3850 表示 38.5℃，配 scale=0.01。
     */
    private Double scale;

    /** 工程量换算偏移：读出值 = 原始值 * scale + offset（null 视为 0） */
    private Double offset;

    /**
     * 32/64 位数值的字节序（仅 Modbus 跨寄存器类型生效：DINT/UDINT/REAL/LREAL）。
     * ABCD=默认大端不换；CDAB=字交换(寄存器顺序颠倒)；BADC=字内字节交换；DCBA=完全反转。
     * 写入时自动做同样的逆变换（这几种变换均为自逆）。
     */
    private String byteOrder;

    /**
     * 模拟量死区：数值型变量 |当前值 - 上次上报值| < deadband 时不发布事件、不落历史，
     * 用于过滤末位抖动噪声（null/0 视为不死区）。BOOL/STRING 等离散类型不适用。
     */
    private Double deadband;

    /** 备注 */
    private String remark;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;
}
