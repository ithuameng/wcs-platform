package com.warehouse.wcs.config;

import cn.hutool.core.util.StrUtil;
import com.warehouse.wcs.constant.CommonConst;
import lombok.Getter;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 车辆品类注册表（Spring Bean）—— S1 品类配置化核心。
 *
 * <p>读取 {@code rcs.vehicle-classes.<CLASS>.{robotTag, enabled, areaLimit}}，
 * 新增车辆品类只需 yml 增加一段配置，Java 代码零改动。</p>
 *
 * <p>robotTag 解析经 core 模块的 {@code RobotTagResolver} SPI 暴露；
 * 由组合根（wcs-app）在装配时注册到 StepBuilder 的静态钩子（rule-engine 与
 * 本模块互不依赖，不能直接引用）。未注册时 StepBuilder 回退存量行为。</p>
 *
 * <p>内置默认：LATENT→"2"、CARRY→"1"（与存量 CommonConst.ROBOT_TAG 一致），
 * 旧 yml 未配置该节时行为逐比特不变。</p>
 *
 * 示例配置：
 * <pre>
 * rcs:
 *   vehicle-classes:
 *     LATENT: { robotTag: "2", enabled: true }
 *     CARRY:  { robotTag: "1", enabled: true }
 *     CTU:    { robotTag: "3", enabled: false }   # 新品类：仅配置即接入
 * </pre>
 */
@Component
@Getter
@Setter
@ConfigurationProperties(prefix = "rcs.vehicle-classes")
public class VehicleClassRegistry {

    private static final Logger log = LoggerFactory.getLogger(VehicleClassRegistry.class);

    /** 品类定义表（key 大小写不敏感，init 时归一化为大写） */
    private Map<String, VehicleClassDef> classes = new LinkedHashMap<>();

    @PostConstruct
    public void init() {
        // 1. key 归一化为大写（yml 键大小写敏感，品类编码统一大写）
        Map<String, VehicleClassDef> normalized = new LinkedHashMap<>();
        if (classes != null) {
            for (Map.Entry<String, VehicleClassDef> e : classes.entrySet()) {
                if (e.getKey() == null || e.getKey().trim().isEmpty()) continue;
                normalized.put(e.getKey().trim().toUpperCase(), e.getValue() != null ? e.getValue() : new VehicleClassDef());
            }
        }

        // 2. 内置默认：存量两品类缺省时按原硬编码补齐（零配置兼容）
        normalized.computeIfAbsent("LATENT", k -> new VehicleClassDef(CommonConst.ROBOT_TAG.LATENT, true));
        normalized.computeIfAbsent("CARRY", k -> new VehicleClassDef(CommonConst.ROBOT_TAG.CARRY, true));
        classes = normalized;

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, VehicleClassDef> e : classes.entrySet()) {
            sb.append(e.getKey()).append("(tag=").append(e.getValue().getRobotTag())
              .append(", enabled=").append(e.getValue().isEnabled()).append(") ");
        }
        log.info("车辆品类注册表初始化: {}", sb);
    }

    /**
     * 解析品类的 RCS robotTag。
     *
     * @return 品类已注册且有 robotTag 时返回之；未注册返回 null（调用方回退存量映射）
     */
    public String robotTag(String vehicleClass) {
        VehicleClassDef def = lookup(vehicleClass);
        return def != null ? def.getRobotTag() : null;
    }

    /** 品类是否启用（enabled=false 时提交步骤将被拒绝） */
    public boolean isEnabled(String vehicleClass) {
        VehicleClassDef def = lookup(vehicleClass);
        return def == null || def.isEnabled();
    }

    /** 品类的区域限制（如巷道编码前缀），未配置返回 null */
    public String areaLimit(String vehicleClass) {
        VehicleClassDef def = lookup(vehicleClass);
        return def != null ? def.getAreaLimit() : null;
    }

    /** 品类是否已注册 */
    public boolean exists(String vehicleClass) {
        return lookup(vehicleClass) != null;
    }

    private VehicleClassDef lookup(String vehicleClass) {
        if (StrUtil.isBlank(vehicleClass)) return null;
        return classes.get(vehicleClass.trim().toUpperCase());
    }

    /** 单个品类定义 */
    @Getter
    @Setter
    public static class VehicleClassDef {
        /** RCS 机器人标签（下发给 RCS 区分车型） */
        private String robotTag;
        /** 是否启用（false 时该品类步骤拒绝派发） */
        private boolean enabled = true;
        /** 区域限制（预留，如限定巷道前缀） */
        private String areaLimit;

        public VehicleClassDef() {}

        public VehicleClassDef(String robotTag, boolean enabled) {
            this.robotTag = robotTag;
            this.enabled = enabled;
        }
    }
}
