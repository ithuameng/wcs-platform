package com.warehouse.wcs.plc.core;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * PLC 变量最新值缓存。
 *
 * <p>数据源是 {@link PlcPollEngine} 的采集链路：值变化（过死区）发布 {@link PlcDataEvent} 时
 * 更新缓存。因此缓存只包含 {@code pollEnable=1} 的变量，且值与 HTTP 直读一致
 * （均为字序重排 + 工程量换算后的工程值）。
 *
 * <p>用途：
 * <ul>
 *   <li>变量实时值 / 看板改走 SSE 后，{@code read-batch} 缓存优先，未命中才回源真实读，
 *       大幅减少对 PLC 的同步通讯压力</li>
 *   <li>SSE {@code plc-var} topic 的连接快照（SNAPSHOT）从这里取全量现状</li>
 * </ul>
 *
 * <p>缓存值可能滞后最多一个变量的 {@code pollInterval}（默认 1s）——这正是采集引擎的
 * 读取周期，比一次同步直读并不更旧。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PlcLatestValueCache {

    /** deviceCode → (varName → 最新工程值)。值永不为 null（采集引擎跳过空值） */
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, Object>> cache = new ConcurrentHashMap<>();

    @EventListener
    public void onPlcData(PlcDataEvent event) {
        cache.computeIfAbsent(event.getDeviceCode(), k -> new ConcurrentHashMap<>())
                .put(event.getVarName(), event.getValue());
    }

    /**
     * 手动写入后立即刷新缓存：真实设备由轮询采集自然更新，仿真模式下写入值若被动画覆盖前
     * 未同步缓存，read-batch 会在一个轮询周期内返回旧值，看起来像"写值没生效"。
     */
    public void put(String deviceCode, String varName, Object value) {
        if (deviceCode == null || varName == null || value == null) {
            return;
        }
        cache.computeIfAbsent(deviceCode, k -> new ConcurrentHashMap<>()).put(varName, value);
    }

    /** 读单个变量最新值；未采集/无数据返回 null（调用方回源直读） */
    public Object get(String deviceCode, String varName) {
        ConcurrentHashMap<String, Object> dev = cache.get(deviceCode);
        return dev == null ? null : dev.get(varName);
    }

    /** 批量取缓存中存在的值；缺失的变量不出现在返回 Map 中 */
    public Map<String, Object> getPresent(String deviceCode, Collection<String> varNames) {
        ConcurrentHashMap<String, Object> dev = cache.get(deviceCode);
        if (dev == null) {
            return Map.of();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        for (String name : varNames) {
            Object v = dev.get(name);
            if (v != null) {
                out.put(name, v);
            }
        }
        return out;
    }

    /** 全量快照（深拷贝）：deviceCode → (varName → value)，供 SSE SNAPSHOT 使用 */
    public Map<String, Map<String, Object>> snapshot() {
        Map<String, Map<String, Object>> out = new HashMap<>();
        for (Map.Entry<String, ConcurrentHashMap<String, Object>> e : cache.entrySet()) {
            out.put(e.getKey(), new HashMap<>(e.getValue()));
        }
        return out;
    }

    /** 清空（设备删除/点表重载等场景可调用） */
    public void clear() {
        cache.clear();
    }
}
