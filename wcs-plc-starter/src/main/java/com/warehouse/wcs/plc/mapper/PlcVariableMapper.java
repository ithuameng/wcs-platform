package com.warehouse.wcs.plc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * PLC 变量点表 Mapper
 */
@Mapper
public interface PlcVariableMapper extends BaseMapper<PlcVariableEntity> {
}
