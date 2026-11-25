package com.warehouse.wcs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.entity.DirectionEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 任务方向字典 Mapper
 */
@Mapper
public interface DirectionMapper extends BaseMapper<DirectionEntity> {

    @Select("SELECT * FROM t_direction WHERE enabled = 1 ORDER BY resolve_order ASC, id ASC")
    List<DirectionEntity> selectAllEnabled();
}
