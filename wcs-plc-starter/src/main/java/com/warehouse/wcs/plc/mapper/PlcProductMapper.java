package com.warehouse.wcs.plc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.plc.entity.PlcProductEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * PLC 产品模板 Mapper
 */
@Mapper
public interface PlcProductMapper extends BaseMapper<PlcProductEntity> {
}
