package com.warehouse.simulator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.simulator.entity.AisleDockConfigEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 巷道指定接驳位配置 Mapper
 */
@Mapper
public interface AisleDockConfigMapper extends BaseMapper<AisleDockConfigEntity> {
}
