package com.warehouse.wcs.plc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.warehouse.wcs.plc.entity.PlcRuleFireHistoryEntity;
import com.warehouse.wcs.plc.mapper.PlcRuleFireHistoryMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 规则触发历史服务
 */
@Service
public class PlcRuleFireHistoryService {

    private final PlcRuleFireHistoryMapper historyMapper;

    public PlcRuleFireHistoryService(PlcRuleFireHistoryMapper historyMapper) {
        this.historyMapper = historyMapper;
    }

    /**
     * 插入触发历史记录
     */
    public void insert(PlcRuleFireHistoryEntity entity) {
        historyMapper.insert(entity);
    }

    /**
     * 按规则编码查询最近 N 条触发历史
     */
    public List<PlcRuleFireHistoryEntity> getRecentByRule(String ruleCode, int limit) {
        LambdaQueryWrapper<PlcRuleFireHistoryEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcRuleFireHistoryEntity::getRuleCode, ruleCode)
               .orderByDesc(PlcRuleFireHistoryEntity::getCreateTime)
               .last("LIMIT " + limit);
        return historyMapper.selectList(wrapper);
    }

    /**
     * 按规则编码和时间范围查询触发历史（按时间升序，用于图表展示）
     */
    public List<PlcRuleFireHistoryEntity> getByRuleAndTimeRange(String ruleCode, int hoursBack) {
        LambdaQueryWrapper<PlcRuleFireHistoryEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcRuleFireHistoryEntity::getRuleCode, ruleCode);
        if (hoursBack > 0) {
            wrapper.ge(PlcRuleFireHistoryEntity::getCreateTime, LocalDateTime.now().minusHours(hoursBack));
        }
        wrapper.orderByAsc(PlcRuleFireHistoryEntity::getCreateTime);
        return historyMapper.selectList(wrapper);
    }

    /**
     * 分页查询触发历史
     */
    public Map<String, Object> pageQuery(int page, int size, String ruleCode, Boolean triggered) {
        LambdaQueryWrapper<PlcRuleFireHistoryEntity> wrapper = new LambdaQueryWrapper<>();
        if (ruleCode != null && !ruleCode.isEmpty()) {
            wrapper.eq(PlcRuleFireHistoryEntity::getRuleCode, ruleCode);
        }
        if (triggered != null) {
            wrapper.eq(PlcRuleFireHistoryEntity::getTriggered, triggered);
        }
        wrapper.orderByDesc(PlcRuleFireHistoryEntity::getCreateTime);

        Page<PlcRuleFireHistoryEntity> resultPage = historyMapper.selectPage(new Page<>(page, size), wrapper);

        Map<String, Object> result = new HashMap<>();
        result.put("records", resultPage.getRecords());
        result.put("total", resultPage.getTotal());
        result.put("page", resultPage.getCurrent());
        result.put("size", resultPage.getSize());
        return result;
    }

    /**
     * 获取所有规则最近一次触发时间（用于规则列表展示）
     */
    public Map<String, Date> getLastFireTimeByRules(Collection<String> ruleCodes) {
        // 简单实现：逐条查询
        Map<String, Date> result = new LinkedHashMap<>();
        for (String code : ruleCodes) {
            LambdaQueryWrapper<PlcRuleFireHistoryEntity> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(PlcRuleFireHistoryEntity::getRuleCode, code)
                   .orderByDesc(PlcRuleFireHistoryEntity::getCreateTime)
                   .last("LIMIT 1");
            PlcRuleFireHistoryEntity last = historyMapper.selectOne(wrapper);
            if (last != null && last.getCreateTime() != null) {
                // LocalDateTime → Date 转换
                result.put(code, java.sql.Timestamp.valueOf(last.getCreateTime()));
            }
        }
        return result;
    }

    /** 获取所有规则的触发统计（触发次数 + 最近触发时间） */
    public List<Map<String, Object>> getFireStats() {
        return historyMapper.selectFireStats();
    }
}