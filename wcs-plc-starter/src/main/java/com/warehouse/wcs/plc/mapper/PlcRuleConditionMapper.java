package com.warehouse.wcs.plc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.plc.entity.PlcRuleConditionEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * PLC 复合条件规则 - 条件行 Mapper
 */
@Mapper
public interface PlcRuleConditionMapper extends BaseMapper<PlcRuleConditionEntity> {
}
