package com.warehouse.wcs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.entity.WmsCallbackRetryEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * WMS 回调重试表 Mapper
 */
@Mapper
public interface WmsCallbackRetryMapper extends BaseMapper<WmsCallbackRetryEntity> {
}
