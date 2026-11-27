package com.warehouse.wcs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.entity.SysConfigEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 系统运行时配置 Mapper
 */
@Mapper
public interface SysConfigMapper extends BaseMapper<SysConfigEntity> {
}
