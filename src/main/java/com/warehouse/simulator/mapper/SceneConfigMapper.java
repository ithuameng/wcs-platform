package com.warehouse.simulator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.simulator.entity.SceneConfigEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 场景配置 Mapper
 */
@Mapper
public interface SceneConfigMapper extends BaseMapper<SceneConfigEntity> {

    /**
     * 查询当前激活的场景
     */
    @Select("SELECT * FROM t_scene_config WHERE active = 1 LIMIT 1")
    SceneConfigEntity selectActive();

    /**
     * 取消所有场景的激活状态
     */
    @Update("UPDATE t_scene_config SET active = 0")
    int deactivateAll();

    /**
     * 激活指定场景
     */
    @Update("UPDATE t_scene_config SET active = 1 WHERE id = #{id}")
    int activateById(Long id);

    /**
     * 按场景编码查询
     */
    @Select("SELECT * FROM t_scene_config WHERE scene_code = #{sceneCode}")
    SceneConfigEntity selectByCode(String sceneCode);
}
