package com.warehouse.wcs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.entity.PlcRuleWriteEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * PLC 规则写回动作 Mapper
 */
@Mapper
public interface PlcRuleWriteMapper extends BaseMapper<PlcRuleWriteEntity> {
}
