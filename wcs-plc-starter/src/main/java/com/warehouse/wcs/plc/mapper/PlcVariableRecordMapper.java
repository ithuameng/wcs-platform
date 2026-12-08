package com.warehouse.wcs.plc.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * PLC 变量值历史记录 Mapper
 *
 * 按月分表：实际数据落在 t_plc_variable_record_YYYYMM，表名由
 * {@code PlcVariableHistoryService} 内部计算后作为参数传入（${tableName}）。
 * 表名来自内部年月计算，非外部输入，拼接安全。
 */
@Mapper
public interface PlcVariableRecordMapper {

    /** 建基础模板表（带索引，月度表通过 LIKE 克隆它） */
    @Update("CREATE TABLE IF NOT EXISTS `t_plc_variable_record` (\n" +
            "  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',\n" +
            "  `device_code` varchar(64) NOT NULL COMMENT '设备编码',\n" +
            "  `var_name` varchar(128) NOT NULL COMMENT '变量名',\n" +
            "  `value` TEXT DEFAULT NULL COMMENT '变量值(文本化)',\n" +
            "  `record_time` datetime NOT NULL COMMENT '采集时间',\n" +
            "  PRIMARY KEY (`id`),\n" +
            "  KEY `idx_dev_var_time` (`device_code`, `var_name`, `record_time`)\n" +
            ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='PLC变量值历史记录(按月分表 t_plc_variable_record_YYYYMM)'")
    void createBaseTableIfNotExists();

    /** 创建指定月度表（克隆基础模板表结构） */
    @Update("CREATE TABLE IF NOT EXISTS `${tableName}` LIKE `t_plc_variable_record`")
    void createMonthlyTableIfNotExists(@Param("tableName") String tableName);

    /** 检查表是否存在 */
    @Select("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = #{tableName}")
    int tableExists(@Param("tableName") String tableName);

    /** 列出所有月度历史表（LIKE 模糊匹配） */
    @Select("SELECT table_name FROM information_schema.tables " +
            "WHERE table_schema = DATABASE() AND table_name LIKE #{pattern} ORDER BY table_name")
    List<String> listTables(@Param("pattern") String pattern);

    /** 插入一条历史记录 */
    @Insert("INSERT INTO `${tableName}` (device_code, var_name, value, record_time) " +
            "VALUES (#{deviceCode}, #{varName}, #{value}, #{recordTime})")
    int insertRecord(@Param("tableName") String tableName,
                     @Param("deviceCode") String deviceCode,
                     @Param("varName") String varName,
                     @Param("value") String value,
                     @Param("recordTime") LocalDateTime recordTime);

    /** 查询某月度表内的时间段历史（升序，限量） */
    @Select("SELECT value AS `value`, record_time AS `time` FROM `${tableName}` " +
            "WHERE device_code = #{deviceCode} AND var_name = #{varName} " +
            "AND record_time >= #{start} AND record_time <= #{end} " +
            "ORDER BY record_time ASC LIMIT #{limit}")
    List<Map<String, Object>> selectHistory(@Param("tableName") String tableName,
                                            @Param("deviceCode") String deviceCode,
                                            @Param("varName") String varName,
                                            @Param("start") LocalDateTime start,
                                            @Param("end") LocalDateTime end,
                                            @Param("limit") int limit);

    /**
     * 查询某月度表内时间段的最新 N 条（降序，限量）。
     * 与 {@link #selectHistory} 配合：跨月查询时从最新月份倒序取点，避免大跨度只取到最早的 N 点而丢失最新数据。
     */
    @Select("SELECT value AS `value`, record_time AS `time` FROM `${tableName}` " +
            "WHERE device_code = #{deviceCode} AND var_name = #{varName} " +
            "AND record_time >= #{start} AND record_time <= #{end} " +
            "ORDER BY record_time DESC LIMIT #{limit}")
    List<Map<String, Object>> selectLatestHistory(@Param("tableName") String tableName,
                                                  @Param("deviceCode") String deviceCode,
                                                  @Param("varName") String varName,
                                                  @Param("start") LocalDateTime start,
                                                  @Param("end") LocalDateTime end,
                                                  @Param("limit") int limit);

    /**
     * 按固定时间桶聚合某月度表内的历史值（MIN/MAX/AVG + 计数），用于大跨度趋势曲线降采样。
     * 桶边界以 Unix 时间戳对齐（全局一致，跨月表可对齐合并）。value 按 DECIMAL 数值化，
     * 仅对数值型变量有意义（BOOL/STRING 请走原始曲线接口）。
     */
    @Select("SELECT FROM_UNIXTIME(FLOOR(UNIX_TIMESTAMP(record_time) / #{bucketSeconds}) * #{bucketSeconds}) AS `time`, " +
            "MIN(CAST(`value` AS DECIMAL(24,6))) AS `minValue`, " +
            "MAX(CAST(`value` AS DECIMAL(24,6))) AS `maxValue`, " +
            "AVG(CAST(`value` AS DECIMAL(24,6))) AS `avgValue`, " +
            "COUNT(*) AS `count` FROM `${tableName}` " +
            "WHERE device_code = #{deviceCode} AND var_name = #{varName} " +
            "AND record_time >= #{start} AND record_time <= #{end} " +
            "GROUP BY `time` ORDER BY `time` ASC")
    List<Map<String, Object>> selectAggregate(@Param("tableName") String tableName,
                                              @Param("deviceCode") String deviceCode,
                                              @Param("varName") String varName,
                                              @Param("start") LocalDateTime start,
                                              @Param("end") LocalDateTime end,
                                              @Param("bucketSeconds") long bucketSeconds);

    /** 删除月度表（保留期清理） */
    @Update("DROP TABLE IF EXISTS `${tableName}`")
    void dropTable(@Param("tableName") String tableName);
}
