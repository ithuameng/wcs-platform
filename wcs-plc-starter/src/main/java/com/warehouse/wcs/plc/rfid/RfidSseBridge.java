package com.warehouse.wcs.plc.rfid;

import com.warehouse.wcs.plc.core.DeviceOfflineDetector;
import com.warehouse.wcs.plc.core.PlcDataEvent;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.modbus.ModbusRfidConnectionManager;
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
import java.util.concurrent.ConcurrentHashMap;

/**
 * RFID 实时数据 → SSE 推送桥接（供 RFID 监控页面实时展示）。
 *
 * <p>数据源为 {@link RfidAutoPollEngine} 自动盘点发布的事件（EPC 变化才发布）：
 * <ul>
 *   <li>监听 {@code PlcDataEvent(ALL_EPCS)}，封装为包含辅助字段（天线/RSSI/最近读取时间/在线状态）
 *       的 payload，以事件名 {@code EPC} 推送到 topic {@code rfid}；</li>
 *   <li>注册 topic {@code rfid} 的连接快照提供者：监控页连接建立时立即收到全部 RFID 设备的
 *       当前最新快照（事件名 {@code SNAPSHOT}），避免"EPC 未变化无推送"导致页面空白。</li>
 * </ul>
 *
 * <p>前端订阅方式：
 * <pre>
 *   new EventSource("/api/sse/stream?topics=rfid")
 *   // event.type === "EPC"      → 单台设备 EPC 变化（data.deviceCode 区分设备）
 *   // event.type === "SNAPSHOT" → 全量设备当前快照（data.devices[]）
 * </pre>
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RfidSseBridge {

    private static final Logger log = LoggerFactory.getLogger(RfidSseBridge.class);

    /** 推送主题：监控页订阅该主题即可收到全部 RFID 设备数据 */
    public static final String TOPIC = "rfid";

    private final SsePushService ssePush;
    private final ModbusRfidDriver rfidDriver;
    private final PlcDeviceService deviceService;
    private final DeviceOfflineDetector offlineDetector;
    /** RFID Modbus TCP 连接管理器：connected 判定以真实 socket 连接状态为准 */
    private final ModbusRfidConnectionManager connectionManager;

    /** deviceCode → 最近一次盘点 payload（含 EPC 串与辅助字段），供连接快照使用 */
    private final ConcurrentHashMap<String, Map<String, Object>> latestByDevice = new ConcurrentHashMap<>();

    public RfidSseBridge(SsePushService ssePush,
                         ModbusRfidDriver rfidDriver,
                         PlcDeviceService deviceService,
                         DeviceOfflineDetector offlineDetector,
                         ModbusRfidConnectionManager connectionManager) {
        this.ssePush = ssePush;
        this.rfidDriver = rfidDriver;
        this.deviceService = deviceService;
        this.offlineDetector = offlineDetector;
        this.connectionManager = connectionManager;
        // 连接快照：监控页建立 SSE 连接时立即补发全部 RFID 设备现状
        ssePush.registerSnapshotProvider(TOPIC, this::buildSnapshot);
        log.info("RFID → SSE 桥接已启动，推送 topic={}，连接快照提供者已注册", TOPIC);
    }

    @EventListener
    public void onEpcChanged(PlcDataEvent event) {
        if (!"ALL_EPCS".equals(event.getVarName())) {
            return;
        }
        Map<String, Object> payload = buildPayload(
                event.getDeviceCode(), event.getValue(), event.getPreviousValue(), event.getTimestamp());
        latestByDevice.put(event.getDeviceCode(), payload);
        ssePush.publish(TOPIC, "EPC", payload);
    }

    // ==================== payload 构造 ====================

    /**
     * 构造单台设备完整 payload。
     * 辅助字段（天线/RSSI/最近读取时间）从驱动快照缓存读取——刚被自动盘点刷新，
     * 命中有效期缓存，不会叠加触发一次完整盘点。
     */
    private Map<String, Object> buildPayload(String deviceCode, Object value, Object prev, long timestamp) {
        Map<String, Object> m = new HashMap<>(8);
        m.put("deviceCode", deviceCode);
        m.put("varName", "ALL_EPCS");
        m.put("value", value == null ? "" : value);
        m.put("prev", prev == null ? "" : prev);
        m.put("tagCount", tagCountOf(value));
        m.put("antenna", readInt("ANTENNA", deviceCode));
        m.put("rssi", readInt("RSSI", deviceCode));
        m.put("lastReadTime", readString("LAST_READ_TIME", deviceCode));
        // connected = TCP 连接真实存活 && 未被连续失败判定离线。
        // 只用 !isOffline 有缺陷：auto-poll 关闭时无人上报成功/失败，isOffline 恒 false → 离线设备显示在线
        m.put("connected", connectionManager.isConnected(deviceCode) && !offlineDetector.isOffline(deviceCode));
        m.put("timestamp", timestamp);
        return m;
    }

    /**
     * 连接快照：返回全部启用 RFID 设备的当前最新状态。
     * 从未收到过事件的设备返回空快照占位（value 为空串，connected 取 TCP 连接状态 + 离线检测器状态）。
     */
    private Map<String, Object> buildSnapshot(String topic) {
        List<Map<String, Object>> devices = new ArrayList<>();
        for (PlcDeviceEntity dev : deviceService.listAll()) {
            if (!RfidAutoPollEngine.PROTOCOL.equalsIgnoreCase(dev.getProtocol())
                    || Boolean.FALSE.equals(dev.getEnabled())) {
                continue;
            }
            Map<String, Object> latest = latestByDevice.get(dev.getDeviceCode());
            devices.add(latest != null
                    ? latest
                    : buildPayload(dev.getDeviceCode(), "", null, 0L));
        }
        Map<String, Object> root = new HashMap<>(2);
        root.put("devices", devices);
        return root;
    }

    private int tagCountOf(Object value) {
        if (value == null || String.valueOf(value).isEmpty()) {
            return 0;
        }
        return String.valueOf(value).split(",").length;
    }

    private int readInt(String address, String deviceCode) {
        try {
            Object v = rfidDriver.read(deviceCode, address, PlcDataType.INT, null);
            return v instanceof Number ? ((Number) v).intValue() : 0;
        } catch (Exception e) {
            log.debug("读取 RFID 辅助字段失败 device={} addr={}: {}", deviceCode, address, e.getMessage());
            return 0;
        }
    }

    private String readString(String address, String deviceCode) {
        try {
            Object v = rfidDriver.read(deviceCode, address, PlcDataType.STRING, null);
            return v == null ? "" : String.valueOf(v);
        } catch (Exception e) {
            log.debug("读取 RFID 辅助字段失败 device={} addr={}: {}", deviceCode, address, e.getMessage());
            return "";
        }
    }
}
