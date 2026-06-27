package com.warehouse.simulator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.simulator.entity.ActiveChannelEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 活跃通道 Mapper
 */
@Mapper
public interface ActiveChannelMapper extends BaseMapper<ActiveChannelEntity> {
}
