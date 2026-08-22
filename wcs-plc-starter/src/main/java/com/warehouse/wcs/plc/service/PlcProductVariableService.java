package com.warehouse.wcs.plc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.plc.entity.PlcProductVariableEntity;
import com.warehouse.wcs.plc.mapper.PlcProductVariableMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PLC 产品物模型点表服务
 *
 * <p>职责：CRUD + 内存缓存（按 productCode 聚类，O(1) 取某产品全部点）+ 启动时加载。
 * 设备创建时由 PlcDeviceService 调用 listByProductCode 克隆到设备维度。
 */
@Service
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcProductVariableService {

    private static final Logger log = LoggerFactory.getLogger(PlcProductVariableService.class);

    private final PlcProductVariableMapper mapper;
    /** productCode -> 该产品的物模型点表 */
    private final Map<String, List<PlcProductVariableEntity>> cache = new ConcurrentHashMap<>();

    public PlcProductVariableService(PlcProductVariableMapper mapper) {
        this.mapper = mapper;
    }

    @PostConstruct
    public void init() {
        reloadCache();
    }

    /** 获取某产品的全部物模型点表（无则空列表） */
    public List<PlcProductVariableEntity> listByProductCode(String productCode) {
        return cache.getOrDefault(productCode, Collections.emptyList());
    }

    /**
     * 整体替换某产品的物模型点表（先删后插），幂等。
     * 用于前端「产品点表」编辑后一次性提交。
     */
    public void replaceAll(String productCode, List<PlcProductVariableEntity> points) {
        LambdaQueryWrapper<PlcProductVariableEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcProductVariableEntity::getProductCode, productCode);
        mapper.delete(wrapper);
        if (points != null) {
            for (PlcProductVariableEntity p : points) {
                p.setId(null);
                p.setProductCode(productCode);
                mapper.insert(p);
            }
        }
        reloadCache();
        log.info("PLC 产品 {} 物模型点表已更新，共 {} 条", productCode, points == null ? 0 : points.size());
    }

    public void reloadCache() {
        List<PlcProductVariableEntity> all = mapper.selectList(null);
        cache.clear();
        if (all != null) {
            for (PlcProductVariableEntity e : all) {
                cache.computeIfAbsent(e.getProductCode(), k -> new ArrayList<>()).add(e);
            }
        }
        log.info("PLC 产品物模型缓存已刷新，共 {} 个产品", cache.size());
    }
}
