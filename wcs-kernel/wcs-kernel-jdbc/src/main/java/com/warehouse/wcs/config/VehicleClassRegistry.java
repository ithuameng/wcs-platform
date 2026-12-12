package com.warehouse.wcs.config;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.constant.CommonConst;
import com.warehouse.wcs.entity.RcsVehicleClassEntity;
import com.warehouse.wcs.kernel.port.VehicleClassStateProvider;
import com.warehouse.wcs.mapper.RcsVehicleClassMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 车辆品类注册表（Spring Bean）—— S1 品类配置化核心。
 *
 * <p>数据源为数据库 {@code t_rcs_vehicle_class}，由「RCS 配置」页
 * （{@code /api/rcs-config}）可视化维护，取代原 {@code rcs.vehicle-classes.*} yml 配置。
 * 启动时全量加载到内存，运行期只读缓存。</p>
 *
 * <p><b>生效方式</b>：配置页保存只写库，重启后端或在配置页点「重载到内存」
 * 后调用 {@link #reload()} 生效。</p>
 *
 * <p>robotTag 解析经 core 模块的 {@code RobotTagResolver} SPI 暴露；
 * 由组合根（wcs-app）在装配时注册到 StepBuilder 的静态钩子（rule-engine 与
 * 本模块互不依赖，不能直接引用）。</p>
 *
 * <p>库内无数据（或宿主无数据库）时按存量硬编码兜底 LATENT→"2"、CARRY→"1"
 * （仅内存，不落库），保证空库首次启动时编排仍可用。</p>
 */
@Component
public class VehicleClassRegistry implements VehicleClassStateProvider {

    private static final Logger log = LoggerFactory.getLogger(VehicleClassRegistry.class);

    /** 品类编码 → 定义（key 统一大写），保持配置顺序 */
    private final Map<String, RcsVehicleClassEntity> classes = new LinkedHashMap<>();

    private final ObjectProvider<RcsVehicleClassMapper> mapperProvider;

    public VehicleClassRegistry(ObjectProvider<RcsVehicleClassMapper> mapperProvider) {
        this.mapperProvider = mapperProvider;
    }

    @PostConstruct
    public void init() {
        reload();
    }

    /**
     * 从数据库重载品类缓存（启动与配置页「重载到内存」共用）。
     * 加载失败时保留原缓存；库内为空时补内存兜底项。
     */
    public synchronized void reload() {
        Map<String, RcsVehicleClassEntity> loaded = new LinkedHashMap<>();
        RcsVehicleClassMapper mapper = mapperProvider != null ? mapperProvider.getIfAvailable() : null;
        if (mapper == null) {
            log.warn("未检测到 RcsVehicleClassMapper（宿主无数据库），品类使用内存兜底默认值");
        } else {
            try {
                List<RcsVehicleClassEntity> list = mapper.selectList(
                        new LambdaQueryWrapper<RcsVehicleClassEntity>()
                                .orderByAsc(RcsVehicleClassEntity::getSortNo)
                                .orderByAsc(RcsVehicleClassEntity::getId));
                if (list != null) {
                    for (RcsVehicleClassEntity e : list) {
                        if (e == null || StrUtil.isBlank(e.getClassCode())) {
                            continue;
                        }
                        e.setClassCode(e.getClassCode().trim().toUpperCase());
                        loaded.put(e.getClassCode(), e);
                    }
                }
            } catch (Exception ex) {
                log.error("车辆品类配置加载失败，保持原缓存（{} 条）: {}", classes.size(), ex.getMessage(), ex);
                return;
            }
        }

        // 存量兼容兜底：两品类缺省时按原硬编码补齐（仅内存，不落库）
        loaded.computeIfAbsent("LATENT", k -> fallback("LATENT", "潜伏车", CommonConst.ROBOT_TAG.LATENT, 0));
        loaded.computeIfAbsent("CARRY", k -> fallback("CARRY", "搬运车", CommonConst.ROBOT_TAG.CARRY, 1));

        classes.clear();
        classes.putAll(loaded);

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, RcsVehicleClassEntity> e : classes.entrySet()) {
            sb.append(e.getKey()).append("(tag=").append(e.getValue().getRobotTag())
              .append(", enabled=").append(Boolean.TRUE.equals(e.getValue().getEnabled()))
              .append(", instance=").append(StrUtil.blankToDefault(e.getValue().getRcsInstance(), "-"))
              .append(") ");
        }
        log.info("车辆品类注册表加载完成: {}", sb);
    }

    // ────────────────────────── 运行期只读查询 ──────────────────────────

    /**
     * 解析品类的 RCS robotTag。
     *
     * @return 品类已注册且有 robotTag 时返回之；未注册返回 null（调用方回退存量映射）
     */
    public String robotTag(String vehicleClass) {
        RcsVehicleClassEntity def = lookup(vehicleClass);
        return def != null ? def.getRobotTag() : null;
    }

    /** 品类是否启用（enabled=false 时提交步骤将被拒绝）；未注册视为启用 */
    public boolean isEnabled(String vehicleClass) {
        RcsVehicleClassEntity def = lookup(vehicleClass);
        return def == null || Boolean.TRUE.equals(def.getEnabled());
    }

    /** 品类的区域限制（如巷道编码前缀），未配置返回 null */
    public String areaLimit(String vehicleClass) {
        RcsVehicleClassEntity def = lookup(vehicleClass);
        return def != null ? def.getAreaLimit() : null;
    }

    /**
     * 品类所属 RCS 实例 key；未配置返回 null，由 {@code RcsRouter} 回落 {@code default} 实例。
     */
    public String rcsInstance(String vehicleClass) {
        RcsVehicleClassEntity def = lookup(vehicleClass);
        return def != null ? def.getRcsInstance() : null;
    }

    /** 品类是否已注册 */
    public boolean exists(String vehicleClass) {
        return lookup(vehicleClass) != null;
    }

    /** 缓存中的全部品类（页面列表用，含内存兜底项；id 为空表示尚未落库） */
    public synchronized List<RcsVehicleClassEntity> listAll() {
        return new ArrayList<>(classes.values());
    }

    /** 缓存中的品类定义（只读展示用） */
    public synchronized RcsVehicleClassEntity get(String classCode) {
        return StrUtil.isBlank(classCode) ? null : classes.get(classCode.trim().toUpperCase());
    }

    // ────────────────────────── 写库（不刷新缓存） ──────────────────────────

    /**
     * 新增/更新品类（按 id 判定；新增时 classCode 唯一）。只写库，不刷新内存缓存。
     */
    public RcsVehicleClassEntity save(RcsVehicleClassEntity form) {
        if (form == null) {
            throw new IllegalArgumentException("品类配置不能为空");
        }
        String code = form.getClassCode() == null ? "" : form.getClassCode().trim().toUpperCase();
        if (code.isEmpty()) {
            throw new IllegalArgumentException("品类编码不能为空");
        }
        if (!code.matches("[A-Z0-9_-]{1,32}")) {
            throw new IllegalArgumentException("品类编码仅支持大写字母/数字/下划线/短横线，长度 1~32");
        }
        form.setClassCode(code);
        if (form.getEnabled() == null) {
            form.setEnabled(Boolean.TRUE);
        }
        if (form.getSortNo() == null) {
            form.setSortNo(0);
        }
        if (StrUtil.isNotBlank(form.getRcsInstance())) {
            form.setRcsInstance(form.getRcsInstance().trim());
        } else {
            form.setRcsInstance(null);
        }

        RcsVehicleClassMapper mapper = requireMapper();
        if (form.getId() != null) {
            RcsVehicleClassEntity old = mapper.selectById(form.getId());
            if (old == null) {
                throw new IllegalArgumentException("品类不存在或已被删除: id=" + form.getId());
            }
            RcsVehicleClassEntity byCode = findByCode(code);
            if (byCode != null && !byCode.getId().equals(form.getId())) {
                throw new IllegalArgumentException("品类编码已存在: " + code);
            }
            mapper.updateById(form);
        } else {
            if (findByCode(code) != null) {
                throw new IllegalArgumentException("品类编码已存在: " + code);
            }
            form.setId(null);
            mapper.insert(form);
        }
        log.info("车辆品类配置已保存: code={}, robotTag={}, enabled={}, rcsInstance={}",
                code, form.getRobotTag(), form.getEnabled(), form.getRcsInstance());
        return form;
    }

    /** 删除品类（只写库，不刷新缓存）。 */
    public void delete(String classCode) {
        String code = StrUtil.isBlank(classCode) ? "" : classCode.trim().toUpperCase();
        if (code.isEmpty()) {
            throw new IllegalArgumentException("品类编码不能为空");
        }
        RcsVehicleClassMapper mapper = requireMapper();
        RcsVehicleClassEntity e = findByCode(code);
        if (e == null) {
            return;
        }
        mapper.deleteById(e.getId());
        log.info("车辆品类配置已删除: code={}", code);
    }

    // ────────────────────────── 内部 ──────────────────────────

    private RcsVehicleClassEntity lookup(String vehicleClass) {
        if (StrUtil.isBlank(vehicleClass)) return null;
        return classes.get(vehicleClass.trim().toUpperCase());
    }

    private RcsVehicleClassMapper requireMapper() {
        RcsVehicleClassMapper mapper = mapperProvider != null ? mapperProvider.getIfAvailable() : null;
        if (mapper == null) {
            throw new IllegalStateException("当前宿主无数据库，无法保存车辆品类配置");
        }
        return mapper;
    }

    /** 直查库（写校验用，不受缓存影响，故只匹配已落库记录） */
    private RcsVehicleClassEntity findByCode(String code) {
        List<RcsVehicleClassEntity> list = mapperProvider.getIfAvailable().selectList(
                new LambdaQueryWrapper<RcsVehicleClassEntity>().eq(RcsVehicleClassEntity::getClassCode, code));
        return list == null || list.isEmpty() ? null : list.get(0);
    }

    private static RcsVehicleClassEntity fallback(String code, String name, String robotTag, int sortNo) {
        RcsVehicleClassEntity e = new RcsVehicleClassEntity();
        e.setClassCode(code);
        e.setClassName(name);
        e.setRobotTag(robotTag);
        e.setEnabled(true);
        e.setSortNo(sortNo);
        return e;
    }
}
