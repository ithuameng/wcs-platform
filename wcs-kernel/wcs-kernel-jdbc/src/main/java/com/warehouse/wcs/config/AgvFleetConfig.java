package com.warehouse.wcs.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.AgvFleetEntity;
import com.warehouse.wcs.kernel.port.AgvClassResolver;
import com.warehouse.wcs.kernel.port.AgvFleetProvider;
import com.warehouse.wcs.mapper.AgvFleetMapper;
import com.warehouse.wcs.model.StepType;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * AGV 车队配置（Spring Bean）
 *
 * <p>配置权威在数据库 {@code t_agv_fleet}（原 {@code rcs.fleet.*} yml 已迁移），
 * 由「RCS 配置 → AGV 车队」页可视化维护。按车辆品类（vehicleClass）组织，
 * 不限潜伏/搬运两种；新增品类只需在页面配置，Java 零改动。</p>
 *
 * <p>保存/删除只写库，不自动刷新内存；页面点「重载到内存」或重启后生效，
 * 与 RCS 实例/品类配置保持一致。</p>
 */
@Component
public class AgvFleetConfig implements AgvClassResolver, AgvFleetProvider {

    private static final Logger log = LoggerFactory.getLogger(AgvFleetConfig.class);

    private final AgvFleetMapper mapper;

    /** 归一化结果：品类(大写) → AGV 列表，保持配置顺序（reload 后只读） */
    @Getter
    private final Map<String, List<AgvInfo>> typeGroup = new LinkedHashMap<>();

    public AgvFleetConfig(AgvFleetMapper mapper) {
        this.mapper = mapper;
    }

    @PostConstruct
    public void init() {
        reload();
    }

    @Override
    public Map<String, List<String>> getFleetByClass() {
        Map<String, List<String>> result = new LinkedHashMap<>();
        typeGroup.forEach((vehicleClass, infos) -> result.put(vehicleClass,
                infos.stream().map(AgvInfo::getId).collect(Collectors.toList())));
        return result;
    }

    // ==================== 运行期查询（AgvTaskQueue 使用） ====================

    /** 根据品类获取 AGV 列表（key 大小写不敏感） */
    public List<AgvInfo> getByClass(String vehicleClass) {
        if (vehicleClass == null) {
            return Collections.emptyList();
        }
        return typeGroup.getOrDefault(vehicleClass.trim().toUpperCase(Locale.ROOT), Collections.emptyList());
    }

    /** @deprecated 语义收窄为品类查询，新代码用 {@link #getByClass(String)} */
    @Deprecated
    public List<AgvInfo> getByType(StepType type) {
        return type != null ? getByClass(type.name()) : Collections.emptyList();
    }

    /** 根据车辆 ID 反查所属品类；未匹配返回 null */
    public String classOfAgv(String agvId) {
        if (agvId == null) return null;
        for (Map.Entry<String, List<AgvInfo>> e : typeGroup.entrySet()) {
            for (AgvInfo info : e.getValue()) {
                if (agvId.equals(info.getId())) {
                    return e.getKey();
                }
            }
        }
        return null;
    }

    /** 所有已配置品类（大写，保持配置顺序） */
    public List<String> classNames() {
        return new ArrayList<>(typeGroup.keySet());
    }

    /** 获取所有 AGV */
    public List<AgvInfo> getAll() {
        List<AgvInfo> all = new ArrayList<>();
        for (List<AgvInfo> list : typeGroup.values()) {
            all.addAll(list);
        }
        return all;
    }

    // ==================== 管理接口（RCS 配置页使用） ====================

    public List<AgvFleetEntity> listAll() {
        LambdaQueryWrapper<AgvFleetEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.orderByAsc(AgvFleetEntity::getVehicleClass,
                AgvFleetEntity::getSortNo, AgvFleetEntity::getId);
        return mapper.selectList(wrapper);
    }

    /** 当前内存已生效的车队（品类 → AGV ID 列表），供页面对比「已保存 vs 已生效」 */
    public Map<String, List<String>> runtimeFleet() {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<AgvInfo>> e : typeGroup.entrySet()) {
            result.put(e.getKey(), e.getValue().stream().map(AgvInfo::getId).collect(Collectors.toList()));
        }
        return result;
    }

    public Map<String, Object> save(Long id, String agvId, String vehicleClass, String agvName,
                                    Boolean enabled, Integer sortNo, String remark) {
        String code = requireText(agvId, "AGV编号");
        String cls = normalizeClass(vehicleClass);

        AgvFleetEntity entity;
        boolean update = false;
        if (id != null) {
            entity = mapper.selectById(id);
            if (entity == null) {
                throw new IllegalArgumentException("记录不存在: id=" + id);
            }
            update = true;
        } else {
            LambdaQueryWrapper<AgvFleetEntity> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(AgvFleetEntity::getAgvId, code);
            entity = mapper.selectOne(wrapper);
            update = entity != null;
        }
        if (!update) {
            entity = new AgvFleetEntity();
        }
        entity.setAgvId(code);
        entity.setVehicleClass(cls);
        entity.setAgvName(agvName == null || agvName.trim().isEmpty() ? null : agvName.trim());
        entity.setEnabled(!Boolean.FALSE.equals(enabled));
        entity.setSortNo(sortNo == null ? 0 : sortNo);
        entity.setRemark(remark == null || remark.trim().isEmpty() ? null : remark.trim());

        if (update) {
            mapper.updateById(entity);
        } else {
            mapper.insert(entity);
        }
        // 与 RCS 实例/品类一致：只写库，运行期缓存由「重载到内存」统一刷新
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", update ? "AGV 已更新" : "AGV 已新增");
        result.put("id", entity.getId());
        return result;
    }

    /** 返回 false 表示记录不存在 */
    public boolean delete(Long id) {
        if (id == null) {
            return false;
        }
        return mapper.deleteById(id) > 0;
    }

    /** 从数据库全量重建运行期车队缓存 */
    public void reload() {
        List<AgvFleetEntity> entities = mapper.selectList(null);
        Map<String, List<AgvInfo>> merged = new LinkedHashMap<>();
        if (entities != null) {
            for (AgvFleetEntity e : entities) {
                if (Boolean.FALSE.equals(e.getEnabled()) || e.getAgvId() == null || e.getAgvId().trim().isEmpty()) {
                    continue;
                }
                String cls = normalizeClass(e.getVehicleClass());
                merged.computeIfAbsent(cls, k -> new ArrayList<>()).add(new AgvInfo(e.getAgvId().trim()));
            }
        }

        // 整表为空时回退内置默认（与迁移前行为一致，避免空表导致无车可用）
        if (merged.isEmpty()) {
            List<AgvInfo> latent = new ArrayList<>();
            latent.add(new AgvInfo("LATENT-01"));
            merged.put("LATENT", latent);
            List<AgvInfo> carry = new ArrayList<>();
            carry.add(new AgvInfo("CARRY-01"));
            merged.put("CARRY", carry);
            log.info("t_agv_fleet 为空，回退内置默认车队 LATENT-01 / CARRY-01");
        }

        // 全局去重校验（数据库唯一键之外再兜一层，避免历史脏数据）
        Map<String, Integer> idCount = new LinkedHashMap<>();
        for (List<AgvInfo> list : merged.values()) {
            for (AgvInfo info : list) {
                idCount.merge(info.getId(), 1, Integer::sum);
            }
        }
        for (Map.Entry<String, Integer> e : idCount.entrySet()) {
            if (e.getValue() > 1) {
                throw new IllegalStateException("AGV ID 重复: " + e.getKey() + " 出现了 " + e.getValue() + " 次");
            }
        }

        typeGroup.clear();
        for (Map.Entry<String, List<AgvInfo>> e : merged.entrySet()) {
            typeGroup.put(e.getKey(), Collections.unmodifiableList(e.getValue()));
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<AgvInfo>> e : typeGroup.entrySet()) {
            sb.append(e.getKey()).append("=").append(e.getValue().size()).append("台 ");
        }
        log.info("AGV 车队缓存已从数据库重建: {}", sb);
    }

    private static String normalizeClass(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("车辆品类不能为空");
        }
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    private static String requireText(String raw, String label) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException(label + "不能为空");
        }
        return raw.trim();
    }

    /** 单台 AGV 信息 */
    @Getter
    @Setter
    public static class AgvInfo {
        /** AGV 唯一标识，如 LATENT-01 */
        private String id;

        public AgvInfo() {}

        public AgvInfo(String id) {
            this.id = id;
        }

        @Override
        public String toString() {
            return "AgvInfo{id=" + id + "}";
        }
    }
}
