package com.warehouse.wcs.plc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.PlcDeviceEntity;
import com.warehouse.wcs.entity.PlcProductEntity;
import com.warehouse.wcs.entity.PlcProductVariableEntity;
import com.warehouse.wcs.entity.PlcVariableEntity;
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
    private final PlcProductVariableService productVariableService;
    private final PlcVariableService variableService;
    private final PlcProductService productService;
    private final ConcurrentHashMap<String, PlcDeviceEntity> cache = new ConcurrentHashMap<>();

    public PlcDeviceService(PlcDeviceMapper mapper,
                            PlcProductVariableService productVariableService,
                            PlcVariableService variableService,
                            PlcProductService productService) {
        this.mapper = mapper;
        this.productVariableService = productVariableService;
        this.variableService = variableService;
        this.productService = productService;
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
        // 非 S7 协议设备清空 plcType（避免 DB 默认值污染）
        resolveAndClearNonS7PlcType(entity);

        LambdaQueryWrapper<PlcDeviceEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcDeviceEntity::getDeviceCode, entity.getDeviceCode());
        PlcDeviceEntity existing = mapper.selectOne(wrapper);
        if (existing != null) {
            entity.setId(existing.getId());
            mapper.updateById(entity);
        } else {
            mapper.insert(entity);
            // 方式 A（克隆快照）：首次创建且选择了产品时，从产品物模型克隆点表到本设备，
            // 使同型号 N 台设备无需逐台重复录入相同的 DB 块点表。
            clonePointsFromProduct(entity);
        }
        reloadCache();
        log.info("PLC 设备已保存: {}", entity.getDeviceCode());
        return entity;
    }

    /**
     * 非 S7 协议设备清空 plcType。
     * 设备实体的 protocol 优先，若为空则从关联产品继承。
     */
    private void resolveAndClearNonS7PlcType(PlcDeviceEntity entity) {
        String protocol = entity.getProtocol();
        if (protocol == null && entity.getProductCode() != null) {
            PlcProductEntity product = productService.getByProductCode(entity.getProductCode());
            if (product != null) {
                protocol = product.getProtocol();
            }
        }
        if (protocol != null && !"S7".equalsIgnoreCase(protocol)) {
            entity.setPlcType(null);
        }
    }

    /**
     * 从产品物模型点表克隆到本设备（方式 A）。
     * 仅首次创建时调用；产品模板后续修改不会影响已克隆的设备点（除非显式「同步」）。
     */
    private void clonePointsFromProduct(PlcDeviceEntity entity) {
        if (entity.getProductCode() == null) {
            return;
        }
        List<PlcProductVariableEntity> template = productVariableService.listByProductCode(entity.getProductCode());
        if (template == null || template.isEmpty()) {
            return;
        }
        int n = 0;
        for (PlcProductVariableEntity t : template) {
            PlcVariableEntity v = new PlcVariableEntity();
            v.setDeviceCode(entity.getDeviceCode());
            v.setVarName(t.getVarName());
            v.setVarAddress(t.getVarAddress());
            v.setDataType(t.getDataType());
            v.setReadWrite(t.getReadWrite());
            v.setWriteVerify(t.getWriteVerify());
            v.setPollEnable(t.getPollEnable());
            v.setPollInterval(t.getPollInterval());
            v.setStrLength(t.getStrLength());
            v.setRemark(t.getRemark());
            variableService.save(v);
            n++;
        }
        log.info("PLC 设备 {} 已从产品 {} 克隆 {} 个点表", entity.getDeviceCode(), entity.getProductCode(), n);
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
