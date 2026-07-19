package com.warehouse.wcs.plc.engine;

import com.warehouse.wcs.plc.core.PlcDataEvent;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.modbus.IoModuleClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * IO 模块后台轮询引擎。
 *
 * <p>与 {@link PlcPollEngine} 互补：后者轮询注册在 DB 中的 PLC 变量，本引擎轮询
 * 无线 IO 模块的 8 路离散输入。两者都通过 {@link PlcDataEvent} 通知上层业务，
 * 监听器写法完全一致。
 *
 * <p>工作机制：
 * <ul>
 *   <li>由 Spring {@code @Scheduled} 驱动，按 {@code wcs.io-module.poll-interval-ms} 定时触发</li>
 *   <li>通过裸 Socket Modbus TCP 功能码 02 一次读取全部 8 路离散输入</li>
 *   <li>与上一次值逐通道比较，变化的通道发布 {@link PlcDataEvent}（deviceCode = "IO-MODULE"）</li>
 *   <li>首次读到所有通道也会触发事件（previousValue = null）</li>
 * </ul>
 *
 * <p>使用方式：在任意 Spring Bean 中
 * <pre>{@code
 *   @EventListener(PlcDataEvent.class)
 *   public void onIoChanged(PlcDataEvent e) {
 *       if ("IO-MODULE".equals(e.getDeviceCode()) && Boolean.FALSE.equals(e.getValue())) {
 *           // CH-XX 通道被遮挡（有货）
 *       }
 *   }
 * }</pre>
 */
@Component
@ConditionalOnProperty(prefix = "wcs.io-module", name = "enabled", havingValue = "true")
@ConfigurationProperties(prefix = "wcs.io-module")
public class IoPollEngine {

    private static final Logger log = LoggerFactory.getLogger(IoPollEngine.class);
    public static final String DEVICE_CODE = "IO-MODULE";

    // ─── 由 application.yml 注入 ───
    private String ip;
    private int port;
    private int unitId = 1;
    private int pollIntervalMs = 500;
    private int connectTimeout = 3000;
    private int readTimeout = 3000;
    private List<String> stationMapping = Arrays.asList(
            "CH-01", "CH-02", "CH-03", "CH-04", "CH-05", "CH-06", "CH-07", "CH-08");

    private final ApplicationEventPublisher eventPublisher;

    /** channelIndex(0~7) → 上一次的布尔值（null=从未读到） */
    private final ConcurrentHashMap<Integer, Boolean> lastValues = new ConcurrentHashMap<>();

    /** channelIndex(0~7) → 最后一次读到的时间戳 */
    private final ConcurrentHashMap<Integer, Long> lastTimestamps = new ConcurrentHashMap<>();

    /** 最近一次轮询是否成功 */
    private volatile boolean connected = false;

    /** 最近一次失败信息 */
    private volatile String lastError = null;

    /** 最近一次轮询时间戳 */
    private volatile long lastPollTime = 0;

    public IoPollEngine(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    // ─── Setters for @ConfigurationProperties ───

    public void setIp(String ip) { this.ip = ip; }
    public void setPort(int port) { this.port = port; }
    public void setUnitId(int unitId) { this.unitId = unitId; }
    public void setPollIntervalMs(int pollIntervalMs) { this.pollIntervalMs = pollIntervalMs; }
    public void setConnectTimeout(int connectTimeout) { this.connectTimeout = connectTimeout; }
    public void setReadTimeout(int readTimeout) { this.readTimeout = readTimeout; }
    public void setStationMapping(List<String> stationMapping) { this.stationMapping = stationMapping; }

    // ─── 定时轮询 ───

    @Scheduled(initialDelay = 3000, fixedDelayString = "${wcs.io-module.poll-interval-ms:500}")
    public void poll() {
        if (ip == null || ip.trim().isEmpty()) {
            return;
        }
        boolean[] bits;
        long now = System.currentTimeMillis();
        try {
            IoModuleClient client = new IoModuleClient(ip, port, unitId, connectTimeout, readTimeout);
            bits = client.readAllMsbOrder();
            connected = true;
            lastError = null;
            lastPollTime = now;
        } catch (Exception e) {
            if (connected) {
                log.warn("IO模块 {}:{} 读取失败: {}", ip, port, e.getMessage());
            } else {
                log.debug("IO模块 {}:{} 读取失败: {}", ip, port, e.getMessage());
            }
            connected = false;
            lastError = e.getMessage();
            return;
        }

        // 逐通道比对并发布事件
        for (int i = 0; i < 8; i++) {
            String varName = i < stationMapping.size() ? stationMapping.get(i) : "CH-" + String.format("%02d", i + 1);
            String address = "DI." + i;
            boolean current = bits[i];

            Boolean previous = lastValues.put(i, current);
            lastTimestamps.put(i, now);

            if (previous == null || previous != current) {
                PlcDataEvent event = new PlcDataEvent(
                        DEVICE_CODE,
                        varName,
                        address,
                        PlcDataType.BOOL,
                        current,
                        previous,
                        now);
                log.debug("IO {}#{} {}→{}", DEVICE_CODE, varName,
                        previous == null ? "null" : previous, current);
                eventPublisher.publishEvent(event);
            }
        }
    }

    // ─── 对外查询（供 IoModuleController 用） ───

    /** 最近一次完整的 8 通道状态 */
    public Map<Integer, Boolean> getCachedState() {
        return new ConcurrentHashMap<>(lastValues);
    }

    public boolean isConnected() {
        return connected;
    }

    public String getLastError() {
        return lastError;
    }

    public long getLastPollTime() {
        return lastPollTime;
    }

    public String getIp() {
        return ip;
    }

    public int getPort() {
        return port;
    }

    public List<String> getStationMapping() {
        return stationMapping;
    }
}
