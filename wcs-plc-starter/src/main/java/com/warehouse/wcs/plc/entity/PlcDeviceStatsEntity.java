package com.warehouse.wcs.plc.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * PLC 设备运行统计实体 — 映射 t_plc_device_stats 表
 *
 * 每日统计：连接次数、通信成功率、最后在线/离线时间等。
 * 轮询引擎每次成功/失败读写时异步更新，避免阻塞轮询线程。
 *
 * 统计键：deviceCode + statDate（一天一条）
 */
@Data
@TableName("t_plc_device_stats")
public class PlcDeviceStatsEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 设备编码 */
    private String deviceCode;

    /** 统计日期 */
    private LocalDate statDate;

    /** 今日连接次数 */
    private Integer connectCount;

    /** 今日断开次数 */
    private Integer disconnectCount;

    /** 今日读取次数 */
    private Integer readCount;

    /** 今日读取成功次数 */
    private Integer readSuccess;

    /** 今日写入次数 */
    private Integer writeCount;

    /** 今日写入成功次数 */
    private Integer writeSuccess;

    /** 最后一次在线时间 */
    private LocalDateTime lastOnlineTime;

    /** 最后一次离线时间 */
    private LocalDateTime lastOfflineTime;

    /** 当前状态：ONLINE / OFFLINE / ERROR */
    private String currentStatus;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
