package com.warehouse.wcs.plc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.plc.entity.PlcRuleConditionEntity;
import com.warehouse.wcs.plc.entity.PlcRuleEntity;
import com.warehouse.wcs.plc.mapper.PlcRuleConditionMapper;
import com.warehouse.wcs.plc.mapper.PlcRuleMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PLC 复合条件规则服务
 *
 * 职责：规则头 + 条件行的 CRUD、内存缓存（O(1) 查询）、启动时加载。
 * 引擎通过 listEnabled / listConditions 读取规则，所有写操作后刷新缓存。
 */
@Service
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcRuleService {

    private static final Logger log = LoggerFactory.getLogger(PlcRuleService.class);

    private final PlcRuleMapper ruleMapper;
    private final PlcRuleConditionMapper conditionMapper;
    private final PlcRuleWriteService writeService;

    /** ruleCode → 规则 */
    private final ConcurrentHashMap<String, PlcRuleEntity> ruleCache = new ConcurrentHashMap<>();
    /** ruleId → 条件列表 */
    private final ConcurrentHashMap<Long, List<PlcRuleConditionEntity>> conditionCache = new ConcurrentHashMap<>();

    public PlcRuleService(PlcRuleMapper ruleMapper, PlcRuleConditionMapper conditionMapper, PlcRuleWriteService writeService) {
        this.ruleMapper = ruleMapper;
        this.conditionMapper = conditionMapper;
        this.writeService = writeService;
    }

    @PostConstruct
    public void init() {
        reloadCache();
    }

    public void reloadCache() {
        List<PlcRuleEntity> rules = ruleMapper.selectList(null);
        ruleCache.clear();
        conditionCache.clear();
        if (rules != null) {
            for (PlcRuleEntity r : rules) {
                ruleCache.put(r.getRuleCode(), r);
                LambdaQueryWrapper<PlcRuleConditionEntity> w = new LambdaQueryWrapper<>();
                w.eq(PlcRuleConditionEntity::getRuleId, r.getId())
                 .orderByAsc(PlcRuleConditionEntity::getSeq);
                List<PlcRuleConditionEntity> conds = conditionMapper.selectList(w);
                conditionCache.put(r.getId(), conds == null ? new ArrayList<>() : conds);
            }
        }
        log.info("PLC 规则缓存已刷新，规则 {} 条", ruleCache.size());
    }

    /** 所有启用的规则 */
    public List<PlcRuleEntity> listEnabled() {
        List<PlcRuleEntity> result = new ArrayList<>();
        for (PlcRuleEntity r : ruleCache.values()) {
            if (Boolean.TRUE.equals(r.getEnabled())) {
                result.add(r);
            }
        }
        return result;
    }

    /** 全部规则（含停用） */
    public List<PlcRuleEntity> listAll() {
        return new ArrayList<>(ruleCache.values());
    }

    public PlcRuleEntity getByCode(String ruleCode) {
        return ruleCache.get(ruleCode);
    }

    /** 某规则的条件列表 */
    public List<PlcRuleConditionEntity> listConditions(Long ruleId) {
        return conditionCache.getOrDefault(ruleId, new ArrayList<>());
    }

    // ==================== 规则头 CRUD ====================

    public PlcRuleEntity saveRule(PlcRuleEntity entity) {
        LambdaQueryWrapper<PlcRuleEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcRuleEntity::getRuleCode, entity.getRuleCode());
        PlcRuleEntity existing = ruleMapper.selectOne(wrapper);
        if (existing != null) {
            entity.setId(existing.getId());
            ruleMapper.updateById(entity);
        } else {
            ruleMapper.insert(entity);
        }
        reloadCache();
        log.info("PLC 规则已保存: {}", entity.getRuleCode());
        return entity;
    }

    public boolean deleteRule(Long id) {
        // 先删条件与写回动作
        LambdaQueryWrapper<PlcRuleConditionEntity> w = new LambdaQueryWrapper<>();
        w.eq(PlcRuleConditionEntity::getRuleId, id);
        conditionMapper.delete(w);
        writeService.deleteByRuleId(id);
        int rows = ruleMapper.deleteById(id);
        if (rows > 0) {
            reloadCache();
            log.info("PLC 规则已删除: id={}", id);
            return true;
        }
        return false;
    }

    // ==================== 条件行 CRUD ====================

    public PlcRuleConditionEntity saveCondition(PlcRuleConditionEntity entity) {
        if (entity.getId() != null) {
            conditionMapper.updateById(entity);
        } else {
            conditionMapper.insert(entity);
        }
        reloadCache();
        log.info("PLC 规则条件已保存: ruleId={}, var={}", entity.getRuleId(),
                entity.getVarName() != null ? entity.getVarName() : entity.getVarAddress());
        return entity;
    }

    public boolean deleteCondition(Long id) {
        int rows = conditionMapper.deleteById(id);
        if (rows > 0) {
            reloadCache();
            log.info("PLC 规则条件已删除: id={}", id);
            return true;
        }
        return false;
    }
}
