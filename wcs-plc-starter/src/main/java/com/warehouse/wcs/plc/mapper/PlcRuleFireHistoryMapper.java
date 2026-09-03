package com.warehouse.wcs.plc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.plc.entity.PlcRuleFireHistoryEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 规则触发历史 Mapper
 */
@Mapper
public interface PlcRuleFireHistoryMapper extends BaseMapper<PlcRuleFireHistoryEntity> {
}