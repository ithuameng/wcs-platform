package com.warehouse.simulator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.simulator.entity.PooledOrderEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 蓄单池订单表 Mapper
 */
@Mapper
public interface PooledOrderMapper extends BaseMapper<PooledOrderEntity> {
}
