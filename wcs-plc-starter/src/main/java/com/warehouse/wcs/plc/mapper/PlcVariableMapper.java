package com.warehouse.wcs.plc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * PLC 变量点表 Mapper
 *
 * 注：scale / offset / byte_order / deadband 四个列由部署时手工执行 DDL 添加
 * （见 script/sql/wcs-platform-upgrade-plc-variable.sql），不在应用启动时自动迁移。
 */
@Mapper
public interface PlcVariableMapper extends BaseMapper<PlcVariableEntity> {
}
