package com.warehouse.wcs.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.entity.OrchestrationGraphEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 编排策略图定义 Mapper
 */
@Mapper
public interface OrchestrationGraphMapper extends BaseMapper<OrchestrationGraphEntity> {

    /** 按图编码查询 */
    @Select("SELECT * FROM t_orchestration_graph WHERE graph_code = #{graphCode} LIMIT 1")
    OrchestrationGraphEntity selectByGraphCode(String graphCode);

    /** 按策略标识查询启用中的图（运行期按策略名解析） */
    @Select("SELECT * FROM t_orchestration_graph WHERE strategy_name = #{strategyName} AND enabled = 1 " +
            "ORDER BY id DESC LIMIT 1")
    OrchestrationGraphEntity selectEnabledByStrategyName(String strategyName);

    /** 按策略标识查询（含停用，用于保存时同名冲突校验） */
    @Select("SELECT * FROM t_orchestration_graph WHERE strategy_name = #{strategyName} LIMIT 1")
    OrchestrationGraphEntity selectByStrategyName(String strategyName);

    /** 按图编码删除 */
    @Delete("DELETE FROM t_orchestration_graph WHERE graph_code = #{graphCode}")
    int deleteByGraphCode(String graphCode);

    /** 启停 */
    @Update("UPDATE t_orchestration_graph SET enabled = #{enabled} WHERE graph_code = #{graphCode}")
    int updateEnabled(String graphCode, Integer enabled);
}
