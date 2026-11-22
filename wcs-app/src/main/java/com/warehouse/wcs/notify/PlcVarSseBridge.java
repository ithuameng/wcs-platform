package com.warehouse.wcs.notify;

import com.warehouse.wcs.plc.core.PlcDataEvent;
import com.warehouse.wcs.plc.core.PlcLatestValueCache;
import com.warehouse.wcs.sse.SsePushService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * PLC 变量值变化 → SSE 实时推送桥接。
 *
 * <p>链路：{@code PlcPollEngine} 采集到值变化发布 {@link PlcDataEvent}
 * → 本类按设备聚合 → 经 {@link SsePushService} 广播给订阅了 {@code plc-var}
 * topic 的浏览器（变量点表实时值列、监控看板卡片/状态组件实时刷新）。
 *
 * <p><b>聚合节流</b>：不逐事件推送，而是按 {@link #FLUSH_MS} 窗口把同一设备的
 * 多次变化合并为一条 {@code VAR_UPDATE} 事件（payload 带 deviceCode 与
 * {@code values: {varName: value}}）。仿真模式下 temp/hum/speed 每 500ms 动画
 * 一次，聚合后每设备每窗口最多一条，推送量可控。
 *
 * <p><b>连接快照</b>：连接建立/断线重连时立即补发 {@link PlcLatestValueCache}
 * 全量现状（SNAPSHOT 事件，shape 为 {@code {devices: {device: {var: value}}}}），
 * 前端无需再拉一轮 read-batch。
 *
 * <p>注意：只有采集引擎覆盖的变量（{@code pollEnable=1}）会推送；WRITE-only 或
 * 未启用轮询的变量前端仍需手动读取。
 */
@Component
public class PlcVarSseBridge {

    private static final Logger log = LoggerFactory.getLogger(PlcVarSseBridge.class);

    public static final String TOPIC_PLC_VAR = "plc-var";

    /** 聚合窗口（ms）：窗口内的变化合并为一条推送 */
    private static final long FLUSH_MS = 400;

    private final SsePushService ssePush;
    private final PlcLatestValueCache valueCache;

    /** 待推送缓冲：deviceCode → (varName → 最新值)。flush 时整块取走（swap），新事件进新 Map */
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, Object>> pending = new ConcurrentHashMap<>();

    private ScheduledExecutorService flusher;

    public PlcVarSseBridge(SsePushService ssePush, PlcLatestValueCache valueCache) {
        this.ssePush = ssePush;
        this.valueCache = valueCache;

        // 连接快照：新连接/重连建立时立即补发全部采集变量现状
        ssePush.registerSnapshotProvider(TOPIC_PLC_VAR,
                topic -> Map.of("devices", valueCache.snapshot()));
    }

    @PostConstruct
    void start() {
        flusher = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sse-var-flush");
            t.setDaemon(true);
            return t;
        });
        flusher.scheduleAtFixedRate(this::flush, FLUSH_MS, FLUSH_MS, TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    void stop() {
        if (flusher != null) {
            flusher.shutdownNow();
        }
    }

    @EventListener
    public void onPlcData(PlcDataEvent event) {
        pending.computeIfAbsent(event.getDeviceCode(), k -> new ConcurrentHashMap<>())
                .put(event.getVarName(), event.getValue());
    }

    /** 聚合窗口到期：按设备取出缓冲，各广播一条 VAR_UPDATE */
    void flush() {
        if (pending.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (String deviceCode : pending.keySet()) {
            Map<String, Object> values = pending.remove(deviceCode);
            if (values == null || values.isEmpty()) {
                continue;
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("deviceCode", deviceCode);
            payload.put("values", values);
            payload.put("ts", now);
            ssePush.publish(TOPIC_PLC_VAR, "VAR_UPDATE", payload);
        }
    }
}
