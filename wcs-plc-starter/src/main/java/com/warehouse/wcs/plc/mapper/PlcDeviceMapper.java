package com.warehouse.wcs.plc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * PLC 设备配置 Mapper
 */
@Mapper
public interface PlcDeviceMapper extends BaseMapper<PlcDeviceEntity> {
}
