package com.warehouse.wcs.plc.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * PLC 变量值历史记录实体 — 映射 t_plc_variable_record 表（按月分表 t_plc_variable_record_YYYYMM）
 *
 * 数据来源：{@code PlcPollEngine} / {@code IoPollEngine} 轮询到变量值发生变化时发布
 * {@link com.warehouse.wcs.plc.core.PlcDataEvent}，由 {@code VariableHistoryListener} 落库。
 *
 * 设计要点：
 *   - 只在值变化时记录（变化落库），避免全量存储造成数据膨胀；
 *   - 按 record_time 月份分表，查询历史按月份范围路由；
 *   - value 统一存文本（布尔 true/false、数字字符串、STRING 原文），前端按变量 dataType 还原。
 */
@Data
@TableName("t_plc_variable_record")
public class PlcVariableRecordEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 设备编码 */
    private String deviceCode;

    /** 变量名 */
    private String varName;

    /** 变量值（文本化：布尔 true/false、数字字符串、STRING 原文） */
    private String value;

    /** 采集时间 */
    private LocalDateTime recordTime;
}
