package com.warehouse.wcs.plc.s7.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.PlcDeviceEntity;
import com.warehouse.wcs.mapper.PlcDeviceMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PLC 设备配置服务
 *
 * 职责：CRUD + 内存缓存（O(1) 查询）+ 启动时加载。
 * 连接管理器通过 getByDeviceCode 取得设备连接参数。
 */
@Service
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcDeviceService {

    private static final Logger log = LoggerFactory.getLogger(PlcDeviceService.class);

    private final PlcDeviceMapper mapper;
    private final ConcurrentHashMap<String, PlcDeviceEntity> cache = new ConcurrentHashMap<>();

    public PlcDeviceService(PlcDeviceMapper mapper) {
        this.mapper = mapper;
    }

    @PostConstruct
    public void init() {
        reloadCache();
    }

    public PlcDeviceEntity getByDeviceCode(String deviceCode) {
        return cache.get(deviceCode);
    }

    public List<PlcDeviceEntity> listAll() {
        return new ArrayList<>(cache.values());
    }

    /** 保存或更新（按 deviceCode 唯一键 upsert） */
    public PlcDeviceEntity save(PlcDeviceEntity entity) {
        LambdaQueryWrapper<PlcDeviceEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcDeviceEntity::getDeviceCode, entity.getDeviceCode());
        PlcDeviceEntity existing = mapper.selectOne(wrapper);
        if (existing != null) {
            entity.setId(existing.getId());
            mapper.updateById(entity);
        } else {
            mapper.insert(entity);
        }
        reloadCache();
        log.info("PLC 设备已保存: {}", entity.getDeviceCode());
        return entity;
    }

    public boolean delete(String deviceCode) {
        LambdaQueryWrapper<PlcDeviceEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcDeviceEntity::getDeviceCode, deviceCode);
        int rows = mapper.delete(wrapper);
        if (rows > 0) {
            cache.remove(deviceCode);
            log.info("PLC 设备已删除: {}", deviceCode);
            return true;
        }
        return false;
    }

    public void reloadCache() {
        List<PlcDeviceEntity> entities = mapper.selectList(null);
        cache.clear();
        if (entities != null) {
            for (PlcDeviceEntity e : entities) {
                cache.put(e.getDeviceCode(), e);
            }
        }
        log.info("PLC 设备缓存已刷新，共 {} 条", cache.size());
    }
}
