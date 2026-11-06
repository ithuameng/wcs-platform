package com.warehouse.wcs.config;

import com.warehouse.wcs.model.StepType;
import lombok.Getter;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.BindResult;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.ResolvableType;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AGV 车队配置（Spring Bean）—— S1 品类配置化
 *
 * 车队按"车辆品类（vehicleClass）"组织，不再限定潜伏/搬运两种：
 * <ul>
 *   <li>新格式（任意品类）：{@code rcs.fleet.classes.<CLASS>: [{id: ...}]}</li>
 *   <li>平铺写法：{@code rcs.fleet.<CLASS>: [{id: ...}]}</li>
 *   <li>旧格式（兼容）：{@code rcs.fleet.latent/carry}，原样可启动</li>
 * </ul>
 * 未配置任何车辆时自动回退单台模式（LATENT-01 / CARRY-01）。
 *
 * 示例配置：
 * <pre>
 * rcs:
 *   fleet:
 *     classes:
 *       LATENT: [{ id: "60002" }]
 *       CARRY:  [{ id: "80001" }]
 *       CTU:    [{ id: "CTU-01" }]   # 新品类：仅配置即接入，Java 零改动
 * </pre>
 */
@Component
@Getter
@Setter
@ConfigurationProperties(prefix = "rcs.fleet")
public class AgvFleetConfig {

    private static final Logger log = LoggerFactory.getLogger(AgvFleetConfig.class);

    /** @deprecated 旧格式潜伏AGV 列表；init() 中合并进 classes 视图，新配置请用 classes.LATENT */
    @Deprecated
    private List<AgvInfo> latent = new ArrayList<>();

    /** @deprecated 旧格式搬运AGV 列表；init() 中合并进 classes 视图，新配置请用 classes.CARRY */
    @Deprecated
    private List<AgvInfo> carry = new ArrayList<>();

    /** 新格式：品类 → AGV 列表（绑定 rcs.fleet.classes.<CLASS>，key 大小写不敏感） */
    private Map<String, List<AgvInfo>> classes = new LinkedHashMap<>();

    /** 归一化结果：品类(大写) → AGV 列表，保持配置顺序（init 后只读） */
    private final Map<String, List<AgvInfo>> typeGroup = new LinkedHashMap<>();

    private final Environment env;

    public AgvFleetConfig(Environment env) {
        this.env = env;
    }

    @PostConstruct
    public void init() {
        Map<String, List<AgvInfo>> merged = new LinkedHashMap<>();

        // 1. 新格式 classes 字段（rcs.fleet.classes.<CLASS>）
        if (classes != null) {
            classes.forEach((k, v) -> mergeClass(merged, k, v));
        }

        // 2. 平铺写法兜底读取（rcs.fleet.<CLASS>，Binder 读取全部键；失败仅告警回退字段绑定）
        try {
            ResolvableType listType = ResolvableType.forClassWithGenerics(
                    List.class, ResolvableType.forClass(AgvInfo.class));
            BindResult<Map<String, List<AgvInfo>>> r = Binder.get(env).bind(
                    "rcs.fleet",
                    Bindable.<Map<String, List<AgvInfo>>>of(
                            ResolvableType.forClassWithGenerics(Map.class,
                                    ResolvableType.forClass(String.class), listType)));
            if (r.isBound() && r.get() != null) {
                r.get().forEach((k, v) -> {
                    // Spring 的 Map 绑定会把嵌套 map 压平成带点的 key（classes → "classes.latent" 等），
                    // classes 配置已由字段绑定（第 1 步）读取，这里必须整体跳过，否则同一批 AGV
                    // 会被当成伪品类 CLASSES.LATENT/CLASSES.CARRY 重复注册，触发全局去重校验失败
                    String lower = k == null ? "" : k.trim().toLowerCase();
                    if (lower.equals("classes") || lower.startsWith("classes.")) {
                        return;
                    }
                    mergeClass(merged, k, v);
                });
            }
        } catch (Exception e) {
            log.warn("rcs.fleet 平铺键 Binder 读取失败（回退字段绑定）: {}", e.getMessage());
        }

        // 3. 旧格式字段兜底：LATENT/CARRY 未在新格式中配置时合并旧列表
        mergeIfAbsent(merged, "LATENT", latent);
        mergeIfAbsent(merged, "CARRY", carry);

        // 4. 默认单台：配置为空时自动补格（与旧版一致）
        if (!merged.containsKey("LATENT")) {
            List<AgvInfo> l = new ArrayList<>();
            l.add(new AgvInfo("LATENT-01"));
            merged.put("LATENT", l);
            log.info("LATENT 未配置，自动默认: [LATENT-01]");
        }
        if (!merged.containsKey("CARRY")) {
            List<AgvInfo> c = new ArrayList<>();
            c.add(new AgvInfo("CARRY-01"));
            merged.put("CARRY", c);
            log.info("CARRY 未配置，自动默认: [CARRY-01]");
        }

        // 5. 全局去重校验（同一 id 不能出现多次）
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

        // 6. 归一化落地（大写 key，只读列表）
        typeGroup.clear();
        for (Map.Entry<String, List<AgvInfo>> e : merged.entrySet()) {
            typeGroup.put(e.getKey().toUpperCase(), Collections.unmodifiableList(e.getValue()));
        }

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<AgvInfo>> e : typeGroup.entrySet()) {
            sb.append(e.getKey()).append("=").append(e.getValue().size()).append("台 ");
        }
        log.info("AGV 车队初始化完成: {}", sb);
    }

    private void mergeClass(Map<String, List<AgvInfo>> merged, String key, List<AgvInfo> list) {
        if (key == null || key.trim().isEmpty() || list == null || list.isEmpty()) return;
        String k = key.trim().toUpperCase();
        if (!merged.containsKey(k)) {
            merged.put(k, new ArrayList<>(list));
        }
    }

    private void mergeIfAbsent(Map<String, List<AgvInfo>> merged, String key, List<AgvInfo> list) {
        if (list != null && !list.isEmpty() && !merged.containsKey(key)) {
            merged.put(key, new ArrayList<>(list));
        }
    }

    /** 根据品类获取 AGV 列表（key 大小写不敏感） */
    public List<AgvInfo> getByClass(String vehicleClass) {
        if (vehicleClass == null) {
            return Collections.emptyList();
        }
        return typeGroup.getOrDefault(vehicleClass.trim().toUpperCase(), Collections.emptyList());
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
