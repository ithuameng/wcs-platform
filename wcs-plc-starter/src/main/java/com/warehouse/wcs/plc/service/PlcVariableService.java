package com.warehouse.wcs.plc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.mapper.PlcVariableMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PLC 变量点表服务
 *
 * 职责：CRUD + 内存缓存 + 启动时加载；为读写工具类与轮询引擎提供变量查询。
 * 缓存键：deviceCode#varName。
 */
@Service
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcVariableService {

    private static final Logger log = LoggerFactory.getLogger(PlcVariableService.class);

    private final PlcVariableMapper mapper;
    private final ConcurrentHashMap<String, PlcVariableEntity> cache = new ConcurrentHashMap<>();

    public PlcVariableService(PlcVariableMapper mapper) {
        this.mapper = mapper;
    }

    @PostConstruct
    public void init() {
        reloadCache();
    }

    private static String key(String deviceCode, String varName) {
        return deviceCode + "#" + varName;
    }

    public PlcVariableEntity getByVarName(String deviceCode, String varName) {
        return cache.get(key(deviceCode, varName));
    }

    /** 获取指定设备下的所有变量 */
    public List<PlcVariableEntity> getByDeviceCode(String deviceCode) {
        List<PlcVariableEntity> result = new ArrayList<>();
        for (PlcVariableEntity v : cache.values()) {
            if (deviceCode.equals(v.getDeviceCode())) {
                result.add(v);
            }
        }
        return result;
    }

    public List<PlcVariableEntity> listAll() {
        return new ArrayList<>(cache.values());
    }

    /** 返回所有开启了轮询的变量 */
    public List<PlcVariableEntity> listPollEnabled() {
        List<PlcVariableEntity> result = new ArrayList<>();
        for (PlcVariableEntity v : cache.values()) {
            if (Boolean.TRUE.equals(v.getPollEnable())) {
                result.add(v);
            }
        }
        return result;
    }

    /** 保存或更新（按 deviceCode + varName 唯一键 upsert） */
    public PlcVariableEntity save(PlcVariableEntity entity) {
        LambdaQueryWrapper<PlcVariableEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcVariableEntity::getDeviceCode, entity.getDeviceCode())
               .eq(PlcVariableEntity::getVarName, entity.getVarName());
        PlcVariableEntity existing = mapper.selectOne(wrapper);
        if (existing != null) {
            entity.setId(existing.getId());
            mapper.updateById(entity);
        } else {
            mapper.insert(entity);
        }
        reloadCache();
        log.info("PLC 变量已保存: {}/{}", entity.getDeviceCode(), entity.getVarName());
        return entity;
    }

    public boolean delete(Long id) {
        int rows = mapper.deleteById(id);
        if (rows > 0) {
            reloadCache();
            log.info("PLC 变量已删除: id={}", id);
            return true;
        }
        return false;
    }

    /** 删除某设备下的全部变量点表（删除设备时联动清理） */
    public int deleteByDeviceCode(String deviceCode) {
        LambdaQueryWrapper<PlcVariableEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcVariableEntity::getDeviceCode, deviceCode);
        int rows = mapper.delete(wrapper);
        if (rows > 0) {
            reloadCache();
            log.info("PLC 变量已按设备删除: deviceCode={}, count={}", deviceCode, rows);
        }
        return rows;
    }

    /** 更新已有变量（按 id） */
    public void update(PlcVariableEntity entity) {
        mapper.updateById(entity);
        reloadCache();
    }

    /** 切换是否轮询（仅更新 pollEnable 字段，刷新缓存） */
    public PlcVariableEntity togglePoll(Long id, Boolean pollEnable) {
        PlcVariableEntity v = mapper.selectById(id);
        if (v == null) throw new RuntimeException("变量不存在: id=" + id);
        v.setPollEnable(pollEnable);
        mapper.updateById(v);
        reloadCache();
        log.info("PLC 变量轮询状态已切换: id={}, pollEnable={}", id, pollEnable);
        return v;
    }

    public void reloadCache() {
        List<PlcVariableEntity> entities = mapper.selectList(null);
        cache.clear();
        if (entities != null) {
            for (PlcVariableEntity e : entities) {
                cache.put(key(e.getDeviceCode(), e.getVarName()), e);
            }
        }
        log.info("PLC 变量缓存已刷新，共 {} 条", cache.size());
    }
}
