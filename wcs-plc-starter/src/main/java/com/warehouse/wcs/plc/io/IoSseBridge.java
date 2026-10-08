package com.warehouse.wcs.plc.io;

import com.warehouse.wcs.plc.core.PlcDataEvent;
import com.warehouse.wcs.plc.engine.IoPollEngine;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.sse.SsePushService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * IO 模块实时数据 → SSE 推送桥接（供 IO 监控页实时展示，与 {@code RfidSseBridge} 对称）。
 *
 * <p>数据源为 {@link IoPollEngine} 自动轮询发布的事件（通道状态变化才发布）：
 * <ul>
 *   <li>监听 {@code PlcDataEvent} 中 MODBUS_IO 设备的事件，聚合该设备 8 通道全量状态，
 *       以事件名 {@code IO_STATE} 推送到 topic {@code io}；</li>
 *   <li>注册 topic {@code io} 的连接快照提供者：监控页连接建立时立即收到全部 IO 设备的
 *       当前最新快照（事件名 {@code SNAPSHOT}），避免"通道无变化无推送"导致页面空白。</li>
 * </ul>
 *
 * <p>payload 结构与 {@code GET /api/io-module/engine} 的 {@code data} 完全一致，
 * 前端可直接复用 IoEngineStatus 渲染，无需额外映射。
 *
 * <p>前端订阅方式：
 * <pre>
 *   new EventSource("/api/sse/stream?topics=io")
 *   // event.type === "IO_STATE"  → 单台设备通道变化（data.deviceCode 区分设备）
 *   // event.type === "SNAPSHOT"  → 全量设备当前快照（data.devices[]）
 * </pre>
 */
@Component
@ConditionalOnProperty(prefix = "wcs.io-module", name = "enabled", havingValue = "true")
public class IoSseBridge {

    private static final Logger log = LoggerFactory.getLogger(IoSseBridge.class);

    /** 推送主题：监控页订阅该主题即可收到全部 IO 设备数据 */
    public static final String TOPIC = "io";

    private static final int IO_CHANNELS = 8;

    private final SsePushService ssePush;
    private final IoPollEngine pollEngine;
    private final PlcDeviceService deviceService;

    /** 已确认属于 MODBUS_IO 协议的 deviceCode（事件过滤缓存，避免每次查库） */
    private final Set<String> ioDeviceCodes = ConcurrentHashMap.newKeySet();
    /** deviceCode → 最近一次全量 payload，供连接快照使用 */
    private final ConcurrentHashMap<String, Map<String, Object>> latestByDevice = new ConcurrentHashMap<>();

    public IoSseBridge(SsePushService ssePush,
                       IoPollEngine pollEngine,
                       PlcDeviceService deviceService) {
        this.ssePush = ssePush;
        this.pollEngine = pollEngine;
        this.deviceService = deviceService;
        // 连接快照：监控页建立 SSE 连接时立即补发全部 IO 设备现状
        ssePush.registerSnapshotProvider(TOPIC, this::buildSnapshot);
        log.info("IO → SSE 桥接已启动，推送 topic={}，连接快照提供者已注册", TOPIC);
    }

    @EventListener
    public void onChannelChanged(PlcDataEvent event) {
        String deviceCode = event.getDeviceCode();
        if (!isIoDevice(deviceCode)) {
            return;
        }
        Map<String, Object> payload = buildPayload(deviceCode, event.getTimestamp());
        latestByDevice.put(deviceCode, payload);
        ssePush.publish(TOPIC, "IO_STATE", payload);
    }

    // ==================== payload 构造 ====================

    /**
     * 构造单台设备完整 payload（结构对齐 {@code IoModuleController#engineStatus}）。
     * 收到任一通道事件时用轮询引擎缓存聚合 8 通道全量状态。
     */
    private Map<String, Object> buildPayload(String deviceCode, long timestamp) {
        Map<Integer, Boolean> state = pollEngine.getCachedState(deviceCode);
        List<String> mapping = pollEngine.getStationMapping(deviceCode);
        List<Map<String, Object>> stations = new ArrayList<>(IO_CHANNELS);
        int occupiedCount = 0;
        for (int i = 0; i < IO_CHANNELS; i++) {
            Boolean val = state.get(i);
            Map<String, Object> ch = new HashMap<>(4);
            ch.put("index", i);
            ch.put("value", val);
            ch.put("occupied", val != null && !val);
            ch.put("station", i < mapping.size() ? mapping.get(i) : "CH-" + String.format("%02d", i + 1));
            stations.add(ch);
            if (val != null && !val) {
                occupiedCount++;
            }
        }
        Map<String, Object> m = new HashMap<>(10);
        m.put("deviceCode", deviceCode);
        m.put("connected", pollEngine.isConnected(deviceCode));
        m.put("lastPollTime", pollEngine.getLastPollTime(deviceCode));
        m.put("lastError", pollEngine.getLastError(deviceCode));
        m.put("stations", stations);
        m.put("totalChannels", IO_CHANNELS);
        m.put("occupiedChannels", occupiedCount);
        m.put("idleChannels", IO_CHANNELS - occupiedCount);
        m.put("timestamp", timestamp);
        return m;
    }

    /**
     * 连接快照：返回全部 MODBUS_IO 设备的当前最新状态。
     * 从未收到过事件的设备返回占位快照（value 为 null，connected 取轮询引擎实时状态）。
     */
    private Map<String, Object> buildSnapshot(String topic) {
        List<Map<String, Object>> devices = new ArrayList<>();
        for (PlcDeviceEntity dev : pollEngine.ioDevices()) {
            String deviceCode = dev.getDeviceCode();
            Map<String, Object> latest = latestByDevice.get(deviceCode);
            devices.add(latest != null ? latest : buildPayload(deviceCode, 0L));
        }
        Map<String, Object> root = new HashMap<>(2);
        root.put("devices", devices);
        return root;
    }

    /** deviceCode 是否属于 MODBUS_IO 设备（一次性判定后缓存） */
    private boolean isIoDevice(String deviceCode) {
        if (ioDeviceCodes.contains(deviceCode)) {
            return true;
        }
        PlcDeviceEntity dev = deviceService.getByDeviceCode(deviceCode);
        if (dev != null && IoPollEngine.PROTOCOL.equalsIgnoreCase(dev.getProtocol())) {
            ioDeviceCodes.add(deviceCode);
            return true;
        }
        return false;
    }
}
