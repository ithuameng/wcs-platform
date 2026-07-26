package com.warehouse.wcs.plc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcProductEntity;
import com.warehouse.wcs.plc.entity.PlcProductVariableEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.mapper.PlcProductMapper;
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
    private final PlcProductVariableService productVariableService;
    private final PlcDeviceService deviceService;
    private final PlcVariableService variableService;

    /**
     * 产品编码 → 产品实体 缓存
     */
    private final Map<String, PlcProductEntity> cache = new ConcurrentHashMap<>();

    public PlcProductService(PlcProductMapper productMapper,
                             PlcProductVariableService productVariableService,
                             PlcDeviceService deviceService,
                             PlcVariableService variableService) {
        this.productMapper = productMapper;
        this.productVariableService = productVariableService;
        this.deviceService = deviceService;
        this.variableService = variableService;
        reloadCache();
    }

    /**
     * 按产品编码查产品（缓存优先）
     */
    public PlcProductEntity getByProductCode(String productCode) {
        return cache.get(productCode);
    }

    /**
     * 按协议类型查所有产品
     */
    public List<PlcProductEntity> listByProtocol(String protocol) {
        List<PlcProductEntity> result = new ArrayList<>();
        for (PlcProductEntity p : cache.values()) {
            if (protocol == null || protocol.equalsIgnoreCase(p.getProtocol())) {
                result.add(p);
            }
        }
        return result;
    }

    /**
     * 查询所有已启用的产品
     */
    public List<PlcProductEntity> listAllEnabled() {
        return productMapper.selectList(
                new LambdaQueryWrapper<PlcProductEntity>().eq(PlcProductEntity::getEnabled, true));
    }

    /**
     * 查询全部产品
     */
    public List<PlcProductEntity> listAll() {
        return productMapper.selectList(null);
    }

    /**
     * 保存产品（新增或更新）
     */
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

    /**
     * 删除产品
     */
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

    /**
     * 物模型版本自增（点表变更后调用，便于差量同步追溯）
     */
    public void bumpVersion(String productCode) {
        PlcProductEntity entity = productMapper.selectOne(
                new LambdaQueryWrapper<PlcProductEntity>()
                        .eq(PlcProductEntity::getProductCode, productCode));
        if (entity == null) {
            return;
        }
        Integer v = entity.getVersion();
        entity.setVersion(v == null ? 1 : v + 1);
        productMapper.updateById(entity);
        reloadCache();
    }

    /**
     * 计算产品最新物模型与所有继承设备的点表差异（预览，不落库）。
     *
     * @return { productCode, version, devices:[ {deviceCode, added[], modified[{varName,fields}], deprecated[]} ] }
     */
    public Map<String, Object> syncDiff(String productCode) {
        Map<String, Object> result = new LinkedHashMap<>();
        PlcProductEntity product = getByProductCode(productCode);
        result.put("productCode", productCode);
        result.put("version", product == null ? null : product.getVersion());

        List<PlcProductVariableEntity> template = productVariableService.listByProductCode(productCode);
        Map<String, PlcProductVariableEntity> templateMap = new HashMap<>();
        for (PlcProductVariableEntity pv : template) {
            templateMap.put(pv.getVarName(), pv);
        }

        List<PlcDeviceEntity> devices = deviceService.listByProductCode(productCode);
        List<Map<String, Object>> deviceDiffs = new ArrayList<>();
        for (PlcDeviceEntity dev : devices) {
            List<PlcVariableEntity> devVars = variableService.getByDeviceCode(dev.getDeviceCode());
            Map<String, PlcVariableEntity> devMap = new HashMap<>();
            for (PlcVariableEntity v : devVars) {
                devMap.put(v.getVarName(), v);
            }
            List<String> added = new ArrayList<>();
            List<Map<String, String>> modified = new ArrayList<>();
            List<String> deprecated = new ArrayList<>();

            for (PlcProductVariableEntity pv : template) {
                PlcVariableEntity dv = devMap.get(pv.getVarName());
                if (dv == null) {
                    added.add(pv.getVarName());
                } else {
                    List<String> changes = new ArrayList<>();
                    if (!Objects.equals(dv.getVarAddress(), pv.getVarAddress())) changes.add("address");
                    if (!Objects.equals(dv.getDataType(), pv.getDataType())) changes.add("dataType");
                    if (!Objects.equals(dv.getReadWrite(), pv.getReadWrite())) changes.add("readWrite");
                    if (!Objects.equals(dv.getPollEnable(), pv.getPollEnable())) changes.add("pollEnable");
                    if (!Objects.equals(dv.getPollInterval(), pv.getPollInterval())) changes.add("pollInterval");
                    if (!Objects.equals(dv.getWriteVerify(), pv.getWriteVerify())) changes.add("writeVerify");
                    if (!Objects.equals(dv.getStrLength(), pv.getStrLength())) changes.add("strLength");
                    if (!changes.isEmpty()) {
                        Map<String, String> m = new HashMap<>();
                        m.put("varName", pv.getVarName());
                        m.put("fields", String.join(",", changes));
                        modified.add(m);
                    }
                }
            }
            for (PlcVariableEntity v : devVars) {
                if (!templateMap.containsKey(v.getVarName())) {
                    deprecated.add(v.getVarName());
                }
            }
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("deviceCode", dev.getDeviceCode());
            d.put("added", added);
            d.put("modified", modified);
            d.put("deprecated", deprecated);
            deviceDiffs.add(d);
        }
        result.put("devices", deviceDiffs);
        return result;
    }

    /**
     * 将产品最新物模型差量同步到所有继承设备（新增+覆盖，删除项保留设备侧点不自动删除）。
     */
    public Map<String, Object> applySync(String productCode) {
        List<PlcDeviceEntity> devices = deviceService.listByProductCode(productCode);
        List<String> applied = new ArrayList<>();
        int totalChanged = 0;
        for (PlcDeviceEntity dev : devices) {
            int changed = deviceService.syncProductPoints(dev.getDeviceCode());
            totalChanged += changed;
            applied.add(dev.getDeviceCode());
        }
        bumpVersion(productCode);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("devices", applied);
        summary.put("changed", totalChanged);
        return summary;
    }

    /**
     * 刷新内存缓存
     **/
    public void reloadCache() {
        List<PlcProductEntity> all = productMapper.selectList(null);
        cache.clear();
        for (PlcProductEntity p : all) {
            cache.put(p.getProductCode(), p);
        }
        log.info("[PlcProductService] 产品缓存已刷新，共 {} 条", cache.size());
    }
}
