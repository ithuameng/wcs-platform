package com.warehouse.wcs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.entity.ApiLogEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 接口调用日志表 Mapper（WMS + RCS）
 */
@Mapper
public interface ApiLogMapper extends BaseMapper<ApiLogEntity> {
}
