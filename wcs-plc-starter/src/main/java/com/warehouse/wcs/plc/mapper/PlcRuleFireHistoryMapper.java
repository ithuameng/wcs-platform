package com.warehouse.wcs.plc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.warehouse.wcs.plc.entity.PlcRuleFireHistoryEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 规则触发历史 Mapper
 */
@Mapper
public interface PlcRuleFireHistoryMapper extends BaseMapper<PlcRuleFireHistoryEntity> {

    /** 按规则统计触发次数和最近触发时间（仅 triggered=true 的记录） */
    @Select("SELECT rule_code AS ruleCode, COUNT(*) AS fireCount, MAX(create_time) AS lastFireTime " +
            "FROM t_plc_rule_fire_history WHERE triggered = 1 GROUP BY rule_code")
    List<Map<String, Object>> selectFireStats();
}