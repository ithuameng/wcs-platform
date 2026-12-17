package com.warehouse.wcs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.entity.SceneConfigEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 场景配置 Mapper
 */
@Mapper
public interface SceneConfigMapper extends BaseMapper<SceneConfigEntity> {

    /**
     * 查询唯一场景（单场景模式）
     */
    @Select("SELECT * FROM t_scene_config ORDER BY id LIMIT 1")
    SceneConfigEntity selectFirst();

    /**
     * 按场景编码查询
     */
    @Select("SELECT * FROM t_scene_config WHERE scene_code = #{sceneCode}")
    SceneConfigEntity selectByCode(String sceneCode);
}
