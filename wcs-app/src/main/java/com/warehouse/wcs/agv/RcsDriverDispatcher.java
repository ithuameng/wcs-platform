package com.warehouse.wcs.agv;

import com.warehouse.wcs.dto.RcsCallbackEvent;
import com.warehouse.wcs.dto.RcsPermissionRequest;
import com.warehouse.wcs.dto.RcsPermissionResult;
import com.warehouse.wcs.spi.AgvDriver;
import com.warehouse.wcs.spi.RcsInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AGV 驱动分发器（多厂商协议支持，组合根装配）。
 *
 * <p>对上层（{@code StepExecutor} / {@code DispatchHandler}）暴露唯一的 {@link AgvDriver} 门面
 * （{@code @Primary}），内部按目标实例的 {@link RcsInstance#getAdapter()} 把调用转给对应的
 * {@link AgvDriver} 实现，实现"一个实例一套协议"：</p>
 *
 * <pre>
 *   step.vehicleClass → 品类.rcsInstance → RcsInstance(adapter=shuttle-x)
 *                                              ↓
 *                        RcsDriverDispatcher → ShuttleRcsDriver（adapter()="shuttle-x"）
 * </pre>
 *
 * <h3>接入新厂商（如穿梭车 RCS）</h3>
 * <ol>
 *   <li>新增一个 {@link AgvDriver} 实现（Spring Bean），用 {@link AgvDriver#adapter()} 声明协议标识；</li>
 *   <li>「RCS 配置」页新增实例，把 {@code adapter} 填成该标识；</li>
 *   <li>车辆品类指向该实例。Java 侧无需改动本类。</li>
 * </ol>
 *
 * <h3>兜底策略（可用性优先，与 {@link RcsInstanceRegistry} 一致）</h3>
 * <ul>
 *   <li>adapter 为空 → 视为 {@link #DEFAULT_ADAPTER}；</li>
 *   <li>adapter 未注册 → 记 ERROR 日志并回落 {@code legacy} 驱动（避免一处标识笔误导致整站不下发）；</li>
 *   <li>连 {@code legacy} 也没有且全环境只有唯一驱动 → 按该唯一驱动下发（如只部署了某厂商驱动的现场）；</li>
 *   <li>一个可用驱动都没有 → 记 ERROR 日志，跳过下发（不抛异常，避免把步骤直接判失败）。</li>
 * </ul>
 *
 * <p>驱动表在首次使用时惰性解析（避免与 {@code VirtualAgvDriver} → {@code StepExecutor} 形成启动期循环），
 * 配置页「重载到内存」会调 {@link #refresh()} 重新解析。</p>
 */
@Primary
@Component
public class RcsDriverDispatcher implements AgvDriver {

    /** 默认协议标识（内置 HTTP 老协议；实例 adapter 留空时按此处理） */
    public static final String DEFAULT_ADAPTER = "legacy";

    private static final Logger log = LoggerFactory.getLogger(RcsDriverDispatcher.class);
    private static final String TAG = "[RcsDriverDispatcher]";

    private final ObjectProvider<AgvDriver> driversProvider;

    /** adapter(小写) → 驱动；保持注册顺序 */
    private volatile Map<String, AgvDriver> registry;

    public RcsDriverDispatcher(ObjectProvider<AgvDriver> driversProvider) {
        this.driversProvider = driversProvider;
    }

    // ────────────────────────── 驱动表 ──────────────────────────

    /**
     * 重新解析所有已注册驱动（新实现上线后可调用，等同重启）。
     *
     * @return 解析后的 adapter → 驱动（只读快照）
     */
    public synchronized Map<String, AgvDriver> refresh() {
        Map<String, AgvDriver> built = new LinkedHashMap<>();
        for (AgvDriver driver : driversProvider) {
            if (driver == null || driver == this) {
                continue;
            }
            String key = normalize(driver.adapter());
            AgvDriver exist = built.get(key);
            if (exist != null) {
                log.warn("{} 适配器标识 {} 重复注册，保留 {}，忽略 {}", TAG, key,
                        exist.getClass().getSimpleName(), driver.getClass().getSimpleName());
                continue;
            }
            built.put(key, driver);
        }
        this.registry = built;

        if (built.isEmpty()) {
            log.error("{} 未发现任何 AgvDriver 实现，AGV 任务将无法下发", TAG);
        } else {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, AgvDriver> e : built.entrySet()) {
                sb.append(e.getKey()).append('=').append(e.getValue().getClass().getSimpleName()).append(' ');
            }
            log.info("{} 适配器注册表: {}", TAG, sb.toString().trim());
        }
        return built;
    }

    private Map<String, AgvDriver> registry() {
        Map<String, AgvDriver> current = registry;
        if (current == null) {
            synchronized (this) {
                current = registry;
                if (current == null) {
                    current = refresh();
                }
            }
        }
        return current;
    }

    /** 已注册的适配器标识（有序快照，页面下拉用） */
    public List<String> adapterKeys() {
        return new ArrayList<>(registry().keySet());
    }

    /** 该标识是否有已注册驱动（页面保存时给非阻断提示用） */
    public boolean supports(String adapter) {
        return registry().containsKey(normalize(adapter));
    }

    /**
     * 适配器清单（标识 + 实现类 + 是否启用 + 扩展点覆写矩阵），供「RCS 配置」页展示。
     *
     * <p>每项额外带 {@code capabilities}（各多厂商扩展点是否被该驱动覆写）与
     * {@code silentLegacyRisks}（非内置适配器上"高风险且未覆写"的方法名清单，
     * 即会静默套用 legacy 语义的项），由 {@link AgvDriverCapabilities} 反射探测得出。</p>
     */
    public List<Map<String, Object>> describe() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map.Entry<String, AgvDriver> e : registry().entrySet()) {
            AgvDriver driver = e.getValue();
            boolean builtin = DEFAULT_ADAPTER.equals(e.getKey());

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("adapter", e.getKey());
            item.put("driver", driver.getClass().getSimpleName());
            item.put("builtin", builtin);
            boolean enabled;
            try {
                enabled = driver.isEnabled();
            } catch (Exception ex) {
                enabled = false;
            }
            item.put("enabled", enabled);
            item.putAll(AgvDriverCapabilities.inspect(driver, builtin));
            list.add(item);
        }
        return list;
    }

    /**
     * 按实例的 adapter 挑选驱动。
     *
     * @param target 目标实例；{@code null} 视为默认实例（用 {@link #DEFAULT_ADAPTER}）
     * @return 目标驱动；无可用驱动时返回 {@code null}
     */
    public AgvDriver driverFor(RcsInstance target) {
        Map<String, AgvDriver> table = registry();
        String adapter = normalize(target != null ? target.getAdapter() : null);

        AgvDriver driver = table.get(adapter);
        if (driver != null) {
            return driver;
        }

        AgvDriver fallback = table.get(DEFAULT_ADAPTER);
        if (fallback != null) {
            log.error("{} 实例 {} 的 adapter={} 未注册对应驱动，回落 {} 驱动"
                            + "（请部署该厂商驱动，或核对该实例的适配器标识）",
                    TAG, label(target), adapter, DEFAULT_ADAPTER);
            return fallback;
        }

        if (table.size() == 1) {
            driver = table.values().iterator().next();
            log.warn("{} 未注册 {} 驱动，环境内仅有唯一驱动 {}，按其下发（instance={}）",
                    TAG, DEFAULT_ADAPTER, driver.getClass().getSimpleName(), label(target));
            return driver;
        }

        log.error("{} 实例 {} 的 adapter={} 无可用驱动（已注册: {}），任务不下发",
                TAG, label(target), adapter, table.keySet());
        return null;
    }

    // ────────────────────────── AgvDriver 门面 ──────────────────────────

    /** 门面自身的标识（仅作兜底展示，不代表真实协议实现） */
    @Override
    public String adapter() {
        return DEFAULT_ADAPTER;
    }

    @Override
    public String dispatchTask(String requestData) {
        return dispatchTask(null, requestData);
    }

    @Override
    public String dispatchTask(RcsInstance target, String requestData) {
        AgvDriver driver = driverFor(target);
        if (driver == null) {
            return null;
        }
        return driver.dispatchTask(target, requestData);
    }

    @Override
    public boolean cancelTask(String batchNumber) {
        return cancelTask(null, batchNumber);
    }

    @Override
    public boolean cancelTask(RcsInstance target, String batchNumber) {
        AgvDriver driver = driverFor(target);
        if (driver == null) {
            return false;
        }
        return driver.cancelTask(target, batchNumber);
    }

    @Override
    public boolean isEnabled() {
        for (AgvDriver driver : registry().values()) {
            if (driver.isEnabled()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isEnabled(RcsInstance target) {
        AgvDriver driver = driverFor(target);
        if (driver == null) {
            return false;
        }
        return driver.isEnabled(target);
    }

    // ────────────────────────── 入站解析 / 出站补充动作 门面 ──────────────────────────

    @Override
    public RcsCallbackEvent parseCallback(RcsInstance target, String rawBody) {
        AgvDriver driver = driverFor(target);
        if (driver == null) {
            // 无可用驱动时按内置 legacy 协议兜底解析，避免入站回调整体丢失
            return RcsCallbackEvent.fromLegacy(rawBody);
        }
        return driver.parseCallback(target, rawBody);
    }

    @Override
    public RcsPermissionRequest parsePermission(RcsInstance target, String rawBody) {
        AgvDriver driver = driverFor(target);
        if (driver == null) {
            return RcsPermissionRequest.fromLegacy(rawBody);
        }
        return driver.parsePermission(target, rawBody);
    }

    @Override
    public String formatPermissionResponse(RcsInstance target, RcsPermissionResult result) {
        AgvDriver driver = driverFor(target);
        if (driver == null) {
            return result == null ? null : result.toJson();
        }
        return driver.formatPermissionResponse(target, result);
    }

    @Override
    public String buildDispatchRequest(RcsInstance target, String requestData, String robotId) {
        AgvDriver driver = driverFor(target);
        if (driver == null) {
            // 无可用驱动（任务本就不会下发）：兜底按内置 legacy 规则组装，保持 step 持久化报文的存量形态
            return AgvDriver.legacyBuildDispatchRequest(requestData, robotId);
        }
        return driver.buildDispatchRequest(target, requestData, robotId);
    }

    @Override
    public String checkDispatchResponse(RcsInstance target, String rawResponse) {
        AgvDriver driver = driverFor(target);
        if (driver == null) {
            // 无可用驱动时按内置 legacy 规则兜底判定，避免厂商差异导致静默放行
            return AgvDriver.legacyCheckDispatchResponse(rawResponse);
        }
        return driver.checkDispatchResponse(target, rawResponse);
    }

    @Override
    public boolean resumeReceiveTask(RcsInstance target, String robotId) {
        AgvDriver driver = driverFor(target);
        return driver != null && driver.resumeReceiveTask(target, robotId);
    }

    @Override
    public boolean pauseReceiveTask(RcsInstance target, String robotId) {
        AgvDriver driver = driverFor(target);
        return driver != null && driver.pauseReceiveTask(target, robotId);
    }

    // ────────────────────────── 内部 ──────────────────────────

    /** 标识归一化：去空白 + 小写；空值视为默认标识 */
    private static String normalize(String adapter) {
        if (adapter == null) {
            return DEFAULT_ADAPTER;
        }
        String trimmed = adapter.trim();
        return trimmed.isEmpty() ? DEFAULT_ADAPTER : trimmed.toLowerCase();
    }

    private static String label(RcsInstance target) {
        return target != null && target.getKey() != null ? target.getKey() : RcsInstanceRegistry.DEFAULT_KEY;
    }
}
