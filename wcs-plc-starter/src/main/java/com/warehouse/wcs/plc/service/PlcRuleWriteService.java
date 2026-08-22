package com.warehouse.wcs.plc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.plc.entity.PlcRuleWriteEntity;
import com.warehouse.wcs.plc.mapper.PlcRuleWriteMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PLC 规则写回动作服务
 *
 * 职责：CRUD + 按 ruleId 查询（按 seq 排序）+ 内存缓存 + 启动时加载。
 * 引擎在规则触发 WRITE 动作时，通过 listByRuleId 取得该规则的全部写回动作并依次执行。
 */
@Service
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcRuleWriteService {

    private static final Logger log = LoggerFactory.getLogger(PlcRuleWriteService.class);

    private final PlcRuleWriteMapper mapper;
    /** ruleId → 写回动作列表（按 seq 升序） */
    private final ConcurrentHashMap<Long, List<PlcRuleWriteEntity>> cache = new ConcurrentHashMap<>();

    public PlcRuleWriteService(PlcRuleWriteMapper mapper) {
        this.mapper = mapper;
    }

    @jakarta.annotation.PostConstruct
    public void init() {
        reloadCache();
    }

    public void reloadCache() {
        List<PlcRuleWriteEntity> all = mapper.selectList(null);
        cache.clear();
        if (all != null) {
            for (PlcRuleWriteEntity e : all) {
                cache.computeIfAbsent(e.getRuleId(), k -> new ArrayList<>()).add(e);
            }
            for (List<PlcRuleWriteEntity> list : cache.values()) {
                list.sort((a, b) -> {
                    int sa = a.getSeq() != null ? a.getSeq() : 0;
                    int sb = b.getSeq() != null ? b.getSeq() : 0;
                    return Integer.compare(sa, sb);
                });
            }
        }
        log.info("PLC 写回动作缓存已刷新，规则 {} 条", cache.size());
    }

    /** 某规则的写回动作（按 seq 升序）；无则空列表 */
    public List<PlcRuleWriteEntity> listByRuleId(Long ruleId) {
        List<PlcRuleWriteEntity> list = cache.get(ruleId);
        return list != null ? list : new ArrayList<>();
    }

    public PlcRuleWriteEntity save(PlcRuleWriteEntity entity) {
        if (entity.getId() != null) {
            mapper.updateById(entity);
        } else {
            mapper.insert(entity);
        }
        reloadCache();
        log.info("PLC 写回动作已保存: ruleId={}, var={}", entity.getRuleId(),
                entity.getVarName() != null ? entity.getVarName() : entity.getVarAddress());
        return entity;
    }

    public boolean delete(Long id) {
        int rows = mapper.deleteById(id);
        if (rows > 0) {
            reloadCache();
            log.info("PLC 写回动作已删除: id={}", id);
            return true;
        }
        return false;
    }

    /** 删除某规则下的全部写回动作（删除规则时联动） */
    public void deleteByRuleId(Long ruleId) {
        LambdaQueryWrapper<PlcRuleWriteEntity> w = new LambdaQueryWrapper<>();
        w.eq(PlcRuleWriteEntity::getRuleId, ruleId);
        mapper.delete(w);
        cache.remove(ruleId);
    }
}
