package com.warehouse.wcs.plc.service;

import com.warehouse.wcs.plc.entity.PlcRuleActionLogEntity;
import com.warehouse.wcs.plc.mapper.PlcRuleActionLogMapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 规则动作执行日志服务
 */
@Service
public class PlcRuleActionLogService {

    private final PlcRuleActionLogMapper actionLogMapper;

    public PlcRuleActionLogService(PlcRuleActionLogMapper actionLogMapper) {
        this.actionLogMapper = actionLogMapper;
    }

    public void insert(PlcRuleActionLogEntity entity) {
        actionLogMapper.insert(entity);
    }

    public void update(PlcRuleActionLogEntity entity) {
        actionLogMapper.updateById(entity);
    }

    public PlcRuleActionLogEntity getById(Long id) {
        return actionLogMapper.selectById(id);
    }

    public List<PlcRuleActionLogEntity> getByHistoryId(Long historyId) {
        return actionLogMapper.selectByHistoryId(historyId);
    }
}