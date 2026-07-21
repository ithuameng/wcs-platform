package com.warehouse.wcs.plc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.PlcProductEntity;
import com.warehouse.wcs.mapper.PlcProductMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PLC 产品模板服务。
 *
 * <p>提供产品模板的 CRUD 和内存缓存，设备创建时可通过 productCode 继承产品默认配置。
 */
@Service
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcProductService {

    private static final Logger log = LoggerFactory.getLogger(PlcProductService.class);

    private final PlcProductMapper productMapper;

    /** 产品编码 → 产品实体 缓存 */
    private final Map<String, PlcProductEntity> cache = new ConcurrentHashMap<>();

    public PlcProductService(PlcProductMapper productMapper) {
        this.productMapper = productMapper;
        reloadCache();
    }

    /** 按产品编码查产品（缓存优先） */
    public PlcProductEntity getByProductCode(String productCode) {
        return cache.get(productCode);
    }

    /** 按协议类型查所有产品 */
    public List<PlcProductEntity> listByProtocol(String protocol) {
        List<PlcProductEntity> result = new ArrayList<>();
        for (PlcProductEntity p : cache.values()) {
            if (protocol == null || protocol.equalsIgnoreCase(p.getProtocol())) {
                result.add(p);
            }
        }
        return result;
    }

    /** 查询所有已启用的产品 */
    public List<PlcProductEntity> listAllEnabled() {
        return productMapper.selectList(
                new LambdaQueryWrapper<PlcProductEntity>().eq(PlcProductEntity::getEnabled, true));
    }

    /** 查询全部产品 */
    public List<PlcProductEntity> listAll() {
        return productMapper.selectList(null);
    }

    /** 保存产品（新增或更新） */
    public PlcProductEntity save(PlcProductEntity entity) {
        PlcProductEntity existing = productMapper.selectOne(
                new LambdaQueryWrapper<PlcProductEntity>()
                        .eq(PlcProductEntity::getProductCode, entity.getProductCode()));
        if (existing != null) {
            entity.setId(existing.getId());
            productMapper.updateById(entity);
        } else {
            productMapper.insert(entity);
        }
        reloadCache();
        return getByProductCode(entity.getProductCode());
    }

    /** 删除产品 */
    public boolean delete(String productCode) {
        PlcProductEntity entity = productMapper.selectOne(
                new LambdaQueryWrapper<PlcProductEntity>()
                        .eq(PlcProductEntity::getProductCode, productCode));
        if (entity == null) {
            return false;
        }
        productMapper.deleteById(entity.getId());
        reloadCache();
        return true;
    }

    /** 刷新内存缓存 */
    public void reloadCache() {
        List<PlcProductEntity> all = productMapper.selectList(null);
        cache.clear();
        for (PlcProductEntity p : all) {
            cache.put(p.getProductCode(), p);
        }
        log.info("[PlcProductService] 产品缓存已刷新，共 {} 条", cache.size());
    }
}
