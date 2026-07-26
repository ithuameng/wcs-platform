package com.warehouse.wcs.plc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.plc.entity.PlcAlarmRecordEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * PLC 告警记录 Mapper
 */
@Mapper
public interface PlcAlarmRecordMapper extends BaseMapper<PlcAlarmRecordEntity> {
}
