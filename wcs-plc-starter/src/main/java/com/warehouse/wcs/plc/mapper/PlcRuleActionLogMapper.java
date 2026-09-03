package com.warehouse.wcs.plc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.plc.entity.PlcRuleActionLogEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 规则动作执行日志 Mapper
 */
@Mapper
public interface PlcRuleActionLogMapper extends BaseMapper<PlcRuleActionLogEntity> {

    /** 按触发历史 id 查询关联的动作日志 */
    @Select("SELECT * FROM t_plc_rule_action_log WHERE history_id = #{historyId} ORDER BY id ASC")
    List<PlcRuleActionLogEntity> selectByHistoryId(Long historyId);
}