package com.warehouse.wcs.plc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.plc.entity.PlcRuleEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * PLC 复合条件规则 Mapper
 */
@Mapper
public interface PlcRuleMapper extends BaseMapper<PlcRuleEntity> {
}
