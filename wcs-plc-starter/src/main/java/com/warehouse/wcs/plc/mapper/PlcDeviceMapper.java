package com.warehouse.wcs.plc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * PLC 设备配置 Mapper
 */
@Mapper
public interface PlcDeviceMapper extends BaseMapper<PlcDeviceEntity> {

    /** 检测 t_plc_device 是否已有 station_mapping 列（MySQL information_schema） */
    @Select("SELECT COUNT(*) FROM information_schema.columns " +
            "WHERE table_schema = DATABASE() AND table_name = 't_plc_device' AND column_name = 'station_mapping'")
    int stationMappingColumnExists();

    /** 为旧库自动补加 station_mapping 列（幂等：仅在检测到缺失时调用） */
    @Update("ALTER TABLE `t_plc_device` " +
            "ADD COLUMN `station_mapping` varchar(255) NULL COMMENT 'IO工位映射(逗号分隔,8路)' AFTER `group_name`")
    void addStationMappingColumn();
}
