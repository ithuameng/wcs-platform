package com.warehouse.wcs.agv;

import com.warehouse.wcs.config.VehicleClassRegistry;
import com.warehouse.wcs.spi.RcsInstance;
import com.warehouse.wcs.spi.RcsRouter;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link RcsRouter} 默认实现（组合根装配，多 RCS / 多厂商支持）。
 *
 * <p>实例来源：数据库 {@code t_rcs_instance}（经 {@link RcsConfigService} 加载缓存），
 * 由「RCS 配置」页（{@code /api/rcs-config}）可视化维护。原 {@code rcs.*} /
 * {@code rcs.instances.*} yml 配置已废弃。</p>
 *
 * <p>路由：品类的 {@code rcs_instance} → 实例 key；未配置映射统一走 {@code default}；
 * 映射到未知 key 时记错误日志并回落 {@code default}（可用性优先，避免一处配置笔误导致整站停摆）。</p>
 *
 * <p>配置变更后由配置页触发 {@link #rebuild()} 重新构建路由表（等效于重启）。</p>
 */
@Component
public class RcsInstanceRegistry implements RcsRouter {

    private static final Logger log = LoggerFactory.getLogger(RcsInstanceRegistry.class);

    /** 默认实例 key（路由兜底） */
    public static final String DEFAULT_KEY = "default";

    private final RcsConfigService rcsConfigService;
    private final VehicleClassRegistry vehicleClassRegistry;

    /** key → 实例（含 default），保持配置顺序 */
    private final Map<String, RcsInstance> instances = new LinkedHashMap<>();

    public RcsInstanceRegistry(RcsConfigService rcsConfigService, VehicleClassRegistry vehicleClassRegistry) {
        this.rcsConfigService = rcsConfigService;
        this.vehicleClassRegistry = vehicleClassRegistry;
    }

    @PostConstruct
    public void init() {
        rebuild();
    }

    /**
     * 依据 {@link RcsConfigService} 的缓存重建路由表（启动与配置页「重载到内存」共用）。
     */
    public synchronized void rebuild() {
        Map<String, RcsInstance> rebuilt = new LinkedHashMap<>();
        if (rcsConfigService != null) {
            for (RcsInstance i : rcsConfigService.instances()) {
                if (i == null || i.getKey() == null || i.getKey().trim().isEmpty()) {
                    continue;
                }
                rebuilt.put(i.getKey(), i);
            }
        }
        instances.clear();
        instances.putAll(rebuilt);

        if (instances.isEmpty()) {
            log.warn("RCS 实例注册表为空：t_rcs_instance 无可用实例，任务将无法下发，请到「RCS 配置」页配置");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (RcsInstance i : instances.values()) {
            sb.append(i.getKey()).append("(adapter=").append(i.getAdapter())
              .append(", enabled=").append(i.isEnabled())
              .append(", rcsAssign=").append(i.isRcsAssign())
              .append(", ").append(i.getIp()).append(':').append(i.getPort()).append(") ");
        }
        log.info("RCS 实例注册表初始化: {}", sb);
    }

    @Override
    public RcsInstance resolve(String vehicleClass) {
        String key = vehicleClassRegistry != null ? vehicleClassRegistry.rcsInstance(vehicleClass) : null;
        if (key == null || key.trim().isEmpty()) {
            return instances.get(DEFAULT_KEY);
        }
        RcsInstance inst = instances.get(key.trim());
        if (inst == null) {
            log.error("品类 {} 映射到未知 RCS 实例 key={}，回落 default 实例（请检查「RCS 配置」页的品类映射与实例列表）",
                    vehicleClass, key);
            return instances.get(DEFAULT_KEY);
        }
        return inst;
    }

    @Override
    public boolean isRcsAssign(String vehicleClass) {
        RcsInstance inst = resolve(vehicleClass);
        if (inst != null) {
            return inst.isRcsAssign();
        }
        log.warn("品类 {} 无法解析到 RCS 实例（实例表为空或映射失效），按 WCS 选车处理", vehicleClass);
        return false;
    }

    @Override
    public RcsInstance byKey(String key) {
        return key != null ? instances.get(key.trim()) : null;
    }

    @Override
    public List<RcsInstance> instances() {
        return new ArrayList<>(instances.values());
    }
}
