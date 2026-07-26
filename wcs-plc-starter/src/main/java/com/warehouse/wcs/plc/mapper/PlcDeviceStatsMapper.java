package com.warehouse.wcs.plc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.plc.entity.PlcDeviceStatsEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * PLC 设备运行统计 Mapper
 */
@Mapper
public interface PlcDeviceStatsMapper extends BaseMapper<PlcDeviceStatsEntity> {
}
