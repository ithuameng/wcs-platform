package com.warehouse.simulator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.simulator.entity.LocationEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 库位表 Mapper
 */
@Mapper
public interface LocationMapper extends BaseMapper<LocationEntity> {

    /** 查询所有巷道编码（去重，升序） */
    @Select("SELECT DISTINCT aisle_code FROM t_location ORDER BY aisle_code")
    List<String> selectDistinctAisleCodes();
}
