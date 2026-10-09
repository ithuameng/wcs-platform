package com.warehouse.wcs.plc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcProductEntity;
import com.warehouse.wcs.plc.entity.PlcProductVariableEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.mapper.PlcDeviceMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
                            @Lazy PlcProductService productService) {
        this.mapper = mapper;
        this.productVariableService = productVariableService;
        this.variableService = variableService;
        this.productService = productService;
    }

    @PostConstruct
    public void init() {
        ensureStationMappingColumn();
        reloadCache();
    }

    /**
     * 旧库自动补 station_mapping 列（MySQL）。
     * 非 MySQL（如 SQLite 嵌入模式）或缺少权限时忽略，不影响启动。
     */
    private void ensureStationMappingColumn() {
        try {
            if (mapper.stationMappingColumnExists() == 0) {
                mapper.addStationMappingColumn();
                log.info("[PlcDeviceService] 已为 t_plc_device 补加 station_mapping 列");
            }
        } catch (Exception e) {
            log.debug("[PlcDeviceService] 自动补列跳过（可能非 MySQL）: {}", e.getMessage());
        }
    }

    /**
     * 保存 IO 工位映射（MODBUS_IO 专用，持久化到 t_plc_device.station_mapping）。
     *
     * @param stations 8 路工位名（逗号分隔存储）
     */
    public void saveStationMapping(String deviceCode, List<String> stations) {
        PlcDeviceEntity e = getByDeviceCode(deviceCode);
        if (e == null) {
            throw new IllegalArgumentException("设备不存在: " + deviceCode);
        }
        e.setStationMapping(String.join(",", stations));
        mapper.updateById(e);
        reloadCache();
        log.info("[PlcDeviceService] 工位映射已持久化 deviceCode={} mapping={}", deviceCode, e.getStationMapping());
    }

    /** 解析工位映射：逗号分隔，恰好 8 项才返回，否则 null */
    public static List<String> parseStationMapping(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String[] parts = raw.split(",");
        if (parts.length != 8) {
            return null;
        }
        List<String> list = new ArrayList<>(8);
        for (String p : parts) {
            String s = p == null ? "" : p.trim();
            if (s.isEmpty()) {
                return null;
            }
            list.add(s);
        }
        return list;
    }

    public PlcDeviceEntity getByDeviceCode(String deviceCode) {
        return cache.get(deviceCode);
    }

    public List<PlcDeviceEntity> listAll() {
        List<PlcDeviceEntity> list = new ArrayList<>(cache.values());
        list.sort((a, b) -> naturalCompare(String.valueOf(a.getDeviceCode()), String.valueOf(b.getDeviceCode())));
        return list;
    }

    /** 数字感知排序：gate-2 排在 gate-10 之前 */
    private static int naturalCompare(String a, String b) {
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            char ca = a.charAt(i), cb = b.charAt(j);
            if (Character.isDigit(ca) && Character.isDigit(cb)) {
                int si = i, sj = j;
                while (i < a.length() && Character.isDigit(a.charAt(i))) i++;
                while (j < b.length() && Character.isDigit(b.charAt(j))) j++;
                String na = a.substring(si, i), nb = b.substring(sj, j);
                int cmp = Integer.compare(na.length(), nb.length());
                if (cmp == 0) cmp = na.compareTo(nb);
                if (cmp != 0) return cmp;
            } else {
                int cmp = Character.compare(ca, cb);
                if (cmp != 0) return cmp;
                i++;
                j++;
            }
        }
        return Integer.compare(a.length() - i, b.length() - j);
    }

    /** 按产品编码列出设备（用于产品点表差量同步） */
    public List<PlcDeviceEntity> listByProductCode(String productCode) {
        List<PlcDeviceEntity> result = new ArrayList<>();
        if (productCode == null) {
            return result;
        }
        for (PlcDeviceEntity d : cache.values()) {
            if (productCode.equals(d.getProductCode())) {
                result.add(d);
            }
        }
        return result;
    }

    /**
     * 列出所有分组及设备数量（未分组设备归到 "未分组"）
     */
    public List<Map<String, Object>> listGroups() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (PlcDeviceEntity d : cache.values()) {
            String g = (d.getGroupName() == null || d.getGroupName().isEmpty()) ? "未分组" : d.getGroupName();
            counts.put(g, counts.getOrDefault(g, 0) + 1);
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            Map<String, Object> m = new HashMap<>();
            m.put("groupName", e.getKey());
            m.put("count", e.getValue());
            result.add(m);
        }
        return result;
    }

    /**
     * 批量设置设备分组
     */
    public void setGroup(List<String> deviceCodes, String groupName) {
        if (deviceCodes == null || deviceCodes.isEmpty()) {
            return;
        }
        for (String code : deviceCodes) {
            PlcDeviceEntity e = getByDeviceCode(code);
            if (e != null) {
                e.setGroupName(groupName);
                mapper.updateById(e);
            }
        }
        reloadCache();
    }

    /**
     * 将产品最新物模型差量同步到指定设备：
     * - 产品新增的变量 → 追加到设备
     * - 产品修改的变量 → 覆盖设备对应点（地址/类型/方向/轮询/校验）
     * - 产品删除的变量 → 保留设备侧点（仅标记为产品已废弃，不自动删除，避免影响在运设备）
     *
     * @return 本次实际变更（新增+覆盖）的变量数
     */
    public int syncProductPoints(String deviceCode) {
        PlcDeviceEntity device = getByDeviceCode(deviceCode);
        if (device == null || device.getProductCode() == null) {
            return 0;
        }
        List<PlcProductVariableEntity> template =
                productVariableService.listByProductCode(device.getProductCode());
        List<PlcVariableEntity> deviceVars = getByDeviceCodeVariables(deviceCode);
        Map<String, PlcVariableEntity> existing = new HashMap<>();
        for (PlcVariableEntity v : deviceVars) {
            existing.put(v.getVarName(), v);
        }
        int changed = 0;
        for (PlcProductVariableEntity pv : template) {
            PlcVariableEntity dv = existing.get(pv.getVarName());
            if (dv == null) {
                PlcVariableEntity nv = new PlcVariableEntity();
                copyProductVarToDevice(nv, pv, deviceCode);
                variableService.save(nv);
                changed++;
            } else {
                boolean updated = false;
                if (!Objects.equals(dv.getVarAddress(), pv.getVarAddress())) {
                    dv.setVarAddress(pv.getVarAddress()); updated = true;
                }
                if (!Objects.equals(dv.getDataType(), pv.getDataType())) {
                    dv.setDataType(pv.getDataType()); updated = true;
                }
                if (!Objects.equals(dv.getReadWrite(), pv.getReadWrite())) {
                    dv.setReadWrite(pv.getReadWrite()); updated = true;
                }
                if (!Objects.equals(dv.getPollEnable(), pv.getPollEnable())) {
                    dv.setPollEnable(pv.getPollEnable()); updated = true;
                }
                if (!Objects.equals(dv.getPollInterval(), pv.getPollInterval())) {
                    dv.setPollInterval(pv.getPollInterval()); updated = true;
                }
                if (!Objects.equals(dv.getWriteVerify(), pv.getWriteVerify())) {
                    dv.setWriteVerify(pv.getWriteVerify()); updated = true;
                }
                if (!Objects.equals(dv.getStrLength(), pv.getStrLength())) {
                    dv.setStrLength(pv.getStrLength()); updated = true;
                }
                if (updated) {
                    variableService.update(dv);
                    changed++;
                }
            }
        }
        return changed;
    }

    private List<PlcVariableEntity> getByDeviceCodeVariables(String deviceCode) {
        return variableService.getByDeviceCode(deviceCode);
    }

    private void copyProductVarToDevice(PlcVariableEntity target, PlcProductVariableEntity src, String deviceCode) {
        target.setDeviceCode(deviceCode);
        target.setVarName(src.getVarName());
        target.setVarAddress(src.getVarAddress());
        target.setDataType(src.getDataType());
        target.setReadWrite(src.getReadWrite());
        target.setPollEnable(src.getPollEnable());
        target.setPollInterval(src.getPollInterval());
        target.setWriteVerify(src.getWriteVerify());
        target.setStrLength(src.getStrLength());
        target.setRemark(src.getRemark());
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
        PlcDeviceEntity entity = getByDeviceCode(deviceCode);
        if (entity == null) {
            return false;
        }
        // 校验：启用中的设备必须先停用才能删除
        if (Boolean.TRUE.equals(entity.getEnabled())) {
            throw new IllegalArgumentException("设备仍处于启用状态，请先停用后再删除: " + deviceCode);
        }
        LambdaQueryWrapper<PlcDeviceEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(PlcDeviceEntity::getDeviceCode, deviceCode);
        int rows = mapper.delete(wrapper);
        if (rows > 0) {
            cache.remove(deviceCode);
            // 联动删除该设备关联的变量点表
            int varRows = variableService.deleteByDeviceCode(deviceCode);
            log.info("PLC 设备已删除: {}, 联动删除变量点表 {} 条", deviceCode, varRows);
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
