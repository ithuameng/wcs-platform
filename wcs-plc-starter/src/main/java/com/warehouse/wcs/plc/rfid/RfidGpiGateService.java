package com.warehouse.wcs.plc.rfid;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.wcs.plc.core.DeviceOfflineDetector;
import com.warehouse.wcs.plc.core.PlcDataEvent;
import com.warehouse.wcs.plc.core.PlcDataPublisher;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.sse.SsePushService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * RFID 通道门光电判向引擎（GPI 时序判向，事件驱动）。
 *
 * <p>原理：通道门一侧前后间隔安装两个光电（光电A 靠外先触发、光电B 靠内后触发），
 * 接入读写器 GPI1/GPI2（{@code 0x0080} Bit0/Bit1）。判向依据是两个光电被遮挡的
 * <b>先后顺序</b>，与速度无关：
 * <pre>
 *   先 A 后 B → 从外往里 → IN（入库）
 *   先 B 后 A → 从里往外 → OUT（出库）
 * </pre>
 *
 * <p>资源开销（比持续高频轮询低一个数量级，自适应轮询）：
 * <ul>
 *   <li>主循环 50ms 节拍遍历设备，但仅对<b>到期</b>设备发起 Modbus 请求：</li>
 *   <li>空闲（IDLE/COOLDOWN）设备每 {@code idle-poll-ms}（默认 500ms）读一次
 *       {@code GPI_STATUS}，平时对连接与自动盘点零干扰；</li>
 *   <li>检测到第一个光电沿后进入 WAIT 状态，切换为 {@code fast-poll-ms}（默认 50ms）
 *       快速采样，捕获第二个沿完成判向，随后立即恢复低频巡检。</li>
 * </ul>
 *
 * <p>判向完成后：
 * <ol>
 *   <li>立即写 GPO（{@code 0x0082}，绿灯=IN/红灯=OUT），声光反馈不等待盘点，维持
 *       {@code gpo-hold-ms} 后自动熄灭；</li>
 *   <li>延迟 {@code inventory-delay-ms}（标签由门边缘光电区进入中心天线区的耗时）触发
 *       一次完整盘点，取回此刻在天线区的 EPC 集合，与方向绑定后发布事件：</li>
 *   <li>发布 {@link PlcDataEvent}（varName={@code GATE}）+ SSE 推送（topic {@code rfid}，
 *       event {@code GATE}），供业务方与前端监控页消费。</li>
 * </ol>
 *
 * <p>边界处理：仅单光电触发（超时无第二个沿）不判向；双沿间隔小于
 * {@code debounce-ms}（几乎同时遮挡/抖动）视为无效；判向成功后进入
 * {@code cooldown-ms} 冷却，物体反向逗留/来回晃动不会重复触发。
 *
 * <p>开关：{@code wcs.rfid.gate.enabled=true}（默认开）。GPI 极性与接线位可通过
 * {@code gpi-a-bit / gpi-b-bit / active-high} 调整。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.rfid.gate", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RfidGpiGateService {

    private static final Logger log = LoggerFactory.getLogger(RfidGpiGateService.class);

    /** 判向事件变量名（PlcDataEvent.varName） */
    public static final String EVENT_VAR = "GATE";
    /** SSE 推送主题（与 RfidSseBridge 共用 rfid 主题） */
    public static final String SSE_TOPIC = "rfid";
    public static final String SSE_EVENT = "GATE";

    private final RfidRegisterAccessor accessor;
    private final ModbusRfidDriver rfidDriver;
    private final PlcDataPublisher eventPublisher;
    private final PlcDeviceService deviceService;
    private final DeviceOfflineDetector offlineDetector;
    private final SsePushService ssePush;
    private final ObjectMapper objectMapper;

    // ==================== 配置（wcs.rfid.gate.*） ====================
    private final long idlePollMs;
    private final long fastPollMs;
    private final long timeoutMs;
    private final long debounceMs;
    private final long cooldownMs;
    private final long inventoryDelayMs;
    private final int gpiABit;
    private final int gpiBBit;
    private final boolean activeHigh;
    private final boolean gpoLight;
    private final int gpoGreenValue;
    private final int gpoRedValue;
    private final long gpoHoldMs;

    private ScheduledExecutorService pollScheduler;
    private ScheduledExecutorService taskScheduler;
    /** deviceCode → 判向状态机 */
    private final ConcurrentHashMap<String, DeviceState> states = new ConcurrentHashMap<>();

    public RfidGpiGateService(RfidRegisterAccessor accessor,
                              ModbusRfidDriver rfidDriver,
                              PlcDataPublisher eventPublisher,
                              PlcDeviceService deviceService,
                              DeviceOfflineDetector offlineDetector,
                              SsePushService ssePush,
                              ObjectMapper objectMapper,
                              @Value("${wcs.rfid.gate.idle-poll-ms:500}") long idlePollMs,
                              @Value("${wcs.rfid.gate.fast-poll-ms:50}") long fastPollMs,
                              @Value("${wcs.rfid.gate.timeout-ms:1500}") long timeoutMs,
                              @Value("${wcs.rfid.gate.debounce-ms:50}") long debounceMs,
                              @Value("${wcs.rfid.gate.cooldown-ms:800}") long cooldownMs,
                              @Value("${wcs.rfid.gate.inventory-delay-ms:300}") long inventoryDelayMs,
                              @Value("${wcs.rfid.gate.gpi-a-bit:0}") int gpiABit,
                              @Value("${wcs.rfid.gate.gpi-b-bit:1}") int gpiBBit,
                              @Value("${wcs.rfid.gate.active-high:true}") boolean activeHigh,
                              @Value("${wcs.rfid.gate.gpo-light:true}") boolean gpoLight,
                              @Value("${wcs.rfid.gate.gpo-green-value:2}") int gpoGreenValue,
                              @Value("${wcs.rfid.gate.gpo-red-value:1}") int gpoRedValue,
                              @Value("${wcs.rfid.gate.gpo-hold-ms:3000}") long gpoHoldMs) {
        this.accessor = accessor;
        this.rfidDriver = rfidDriver;
        this.eventPublisher = eventPublisher;
        this.deviceService = deviceService;
        this.offlineDetector = offlineDetector;
        this.ssePush = ssePush;
        this.objectMapper = objectMapper;
        this.idlePollMs = Math.max(100, idlePollMs);
        this.fastPollMs = Math.max(20, fastPollMs);
        this.timeoutMs = Math.max(200, timeoutMs);
        this.debounceMs = Math.max(10, debounceMs);
        this.cooldownMs = Math.max(200, cooldownMs);
        this.inventoryDelayMs = Math.max(0, inventoryDelayMs);
        this.gpiABit = 1 << gpiABit;
        this.gpiBBit = 1 << gpiBBit;
        this.activeHigh = activeHigh;
        this.gpoLight = gpoLight;
        this.gpoGreenValue = gpoGreenValue & 0xFFFF;
        this.gpoRedValue = gpoRedValue & 0xFFFF;
        this.gpoHoldMs = Math.max(100, gpoHoldMs);
    }

    @PostConstruct
    public void start() {
        // 主轮询线程：50ms 节拍，仅对到期的设备发 Modbus 请求（自适应轮询）
        pollScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "rfid-gate-poll");
            t.setDaemon(true);
            return t;
        });
        // 任务线程：盘点延迟触发 + GPO 灯延时熄灭（不与主节拍互相阻塞）
        taskScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "rfid-gate-task");
            t.setDaemon(true);
            return t;
        });
        pollScheduler.scheduleAtFixedRate(this::tick, 500, fastPollMs, TimeUnit.MILLISECONDS);
        log.info("RFID 通道门判向引擎已启动：idle={}ms fast={}ms timeout={}ms debounce={}ms cooldown={}ms "
                        + "GPI_A=bit{} GPI_B=bit{} activeHigh={} GPO={}",
                idlePollMs, fastPollMs, timeoutMs, debounceMs, cooldownMs,
                Integer.numberOfTrailingZeros(gpiABit), Integer.numberOfTrailingZeros(gpiBBit),
                activeHigh, gpoLight);
    }

    @PreDestroy
    public void stop() {
        if (pollScheduler != null) {
            pollScheduler.shutdownNow();
        }
        if (taskScheduler != null) {
            taskScheduler.shutdownNow();
        }
    }

    // ==================== 主轮询 ====================

    private void tick() {
        for (PlcDeviceEntity dev : rfidDevices()) {
            String code = dev.getDeviceCode();
            DeviceState st = states.computeIfAbsent(code, k -> new DeviceState());
            long now = System.currentTimeMillis();
            if (now < st.nextPollAt) {
                continue;
            }
            // 自适应采样间隔：空闲/冷却低频巡检，判向等待中快速采样
            long interval = (st.state == State.WAIT_FOR_A || st.state == State.WAIT_FOR_B)
                    ? fastPollMs : idlePollMs;
            st.nextPollAt = now + interval;
            try {
                int gpi = accessor.readRegister(code, RfidRegisters.GPI_STATUS);
                offlineDetector.onSuccess(code);
                processSample(code, st, gpi, now);
            } catch (Exception e) {
                offlineDetector.onFailure(code, e.getMessage());
                log.debug("RFID 通道门 GPI 读取失败 device={}: {}", code, e.getMessage());
            }
        }
    }

    /** 所有启用中的 RFID_MODBUS 设备 */
    private List<PlcDeviceEntity> rfidDevices() {
        return deviceService.listAll().stream()
                .filter(d -> RfidAutoPollEngine.PROTOCOL.equalsIgnoreCase(d.getProtocol()))
                .filter(d -> !Boolean.FALSE.equals(d.getEnabled()))
                .collect(Collectors.toList());
    }

    // ==================== 判向状态机 ====================

    private void processSample(String deviceCode, DeviceState st, int gpi, long now) {
        // 极性归一化：activeHigh=true 遮挡=1，false 遮挡=0，统一按"遮挡出现沿"判定
        int active = activeHigh ? gpi : (~gpi & 0xFFFF);
        int edges = active & ~st.lastActive;
        st.lastActive = active;
        if (edges == 0) {
            // 无新遮挡沿：处理等待超时 / 冷却到期
            if (st.state == State.WAIT_FOR_A || st.state == State.WAIT_FOR_B) {
                if (now - st.firstEdgeTs > timeoutMs) {
                    reset(st, "超时无第二个光电沿，无法判向（可能仅有单个光电被触发）");
                }
            } else if (st.state == State.COOLDOWN) {
                if (now - st.firstEdgeTs > cooldownMs) {
                    st.state = State.IDLE;
                }
            }
            return;
        }

        boolean aEdge = (edges & gpiABit) != 0;
        boolean bEdge = (edges & gpiBBit) != 0;
        switch (st.state) {
            case IDLE: {
                if (aEdge) {
                    st.state = State.WAIT_FOR_B;
                    st.firstEdgeA = true;
                    st.firstEdgeTs = now;
                    log.debug("RFID 通道门捕获 A 光电沿 device={}，等待 B 沿判向", deviceCode);
                } else if (bEdge) {
                    st.state = State.WAIT_FOR_A;
                    st.firstEdgeA = false;
                    st.firstEdgeTs = now;
                    log.debug("RFID 通道门捕获 B 光电沿 device={}，等待 A 沿判向", deviceCode);
                }
                break;
            }
            case WAIT_FOR_B: {
                if (bEdge) {
                    finish(deviceCode, st, "IN", now);
                } else if (aEdge) {
                    log.debug("RFID 通道门 A 光电重复触发 device={}，忽略", deviceCode);
                }
                break;
            }
            case WAIT_FOR_A: {
                if (aEdge) {
                    finish(deviceCode, st, "OUT", now);
                } else if (bEdge) {
                    log.debug("RFID 通道门 B 光电重复触发 device={}，忽略", deviceCode);
                }
                break;
            }
            default:
                break;
        }
    }

    /**
     * 两个光电沿先后到达 → 判向成功。
     * 立即响应 GPO 灯，延迟盘点后统一发布 GATE 事件。
     */
    private void finish(String deviceCode, DeviceState st, String direction, long now) {
        long intervalMs = now - st.firstEdgeTs;
        if (intervalMs < debounceMs) {
            reset(st, "两光电沿间隔 " + intervalMs + "ms 小于防抖阈值 " + debounceMs + "ms，视为抖动无效");
            return;
        }
        long edgeTs = st.firstEdgeTs;
        st.state = State.COOLDOWN; // 冷却期内忽略新的光电沿
        st.firstEdgeTs = now;      // 复用字段记录冷却开始时刻

        log.info("RFID 通道门判向成功 device={} direction={} 光电间隔={}ms", deviceCode, direction, intervalMs);

        // 1. GPO 声光反馈（不等待盘点，立即响应）
        if (gpoLight) {
            int value = "IN".equals(direction) ? gpoGreenValue : gpoRedValue;
            writeGpo(deviceCode, value);
        }

        // 2. 延迟盘点（标签由光电区进入天线区需要时间），盘点完成统一发布事件
        final long interval = intervalMs;
        taskScheduler.schedule(() -> {
            try {
                List<TagData> tags = rfidDriver.inventoryAndCache(deviceCode);
                List<String> epcs = tags.stream().map(TagData::getEpcHex).collect(Collectors.toList());
                publishGate(deviceCode, direction, epcs, interval, edgeTs);
            } catch (Exception e) {
                log.warn("RFID 通道门判向后盘点失败 device={} direction={}: {}", deviceCode, direction, e.getMessage());
                publishGate(deviceCode, direction, java.util.Collections.emptyList(), interval, edgeTs);
            }
        }, inventoryDelayMs, TimeUnit.MILLISECONDS);
    }

    /** 重置状态机并记录原因 */
    private void reset(DeviceState st, String reason) {
        st.state = State.IDLE;
        log.info("RFID 通道门判向中止：{}", reason);
    }

    // ==================== GPO 声光输出 ====================

    private void writeGpo(String deviceCode, int value) {
        try {
            accessor.writeRegister(deviceCode, RfidRegisters.GPO_STATUS, value);
            // 维持 gpoHoldMs 后自动熄灭（写 0 幂等，多次调度无副作用）
            taskScheduler.schedule(() -> {
                try {
                    accessor.writeRegister(deviceCode, RfidRegisters.GPO_STATUS, 0);
                } catch (Exception e) {
                    log.debug("RFID GPO 熄灭失败 device={}: {}", deviceCode, e.getMessage());
                }
            }, gpoHoldMs, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            log.debug("RFID GPO 写入失败 device={}: {}", deviceCode, e.getMessage());
        }
    }

    // ==================== GATE 事件发布 ====================

    private void publishGate(String deviceCode, String direction, List<String> epcs,
                             long intervalMs, long edgeTs) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("deviceCode", deviceCode);
        payload.put("direction", direction);
        payload.put("epcList", epcs);
        payload.put("intervalMs", intervalMs);
        payload.put("light", "IN".equals(direction) ? "GREEN" : "RED");
        payload.put("edgeTime", edgeTs);
        payload.put("timestamp", System.currentTimeMillis());

        try {
            String json = objectMapper.writeValueAsString(payload);
            eventPublisher.publish(new PlcDataEvent(
                    deviceCode, EVENT_VAR, "GPI_GATE", PlcDataType.STRING,
                    json, null, System.currentTimeMillis()));
            ssePush.publish(SSE_TOPIC, SSE_EVENT, payload);
            log.info("RFID 通道门事件已发布 device={} direction={} 标签={} epc={}",
                    deviceCode, direction, epcs.size(), String.join(",", epcs));
        } catch (Exception e) {
            log.error("RFID GATE 事件发布失败 device={}: {}", deviceCode, e.getMessage());
        }
    }

    // ==================== 内部状态 ====================

    /** 判向状态机 */
    private enum State {
        /** 空闲：等待第一个光电沿 */
        IDLE,
        /** 已见 A 沿，等待 B 沿 → IN */
        WAIT_FOR_B,
        /** 已见 B 沿，等待 A 沿 → OUT */
        WAIT_FOR_A,
        /** 判向完成冷却：忽略新沿，到期回 IDLE */
        COOLDOWN
    }

    /** 单设备判向状态（线程内单写、无并发竞争） */
    private static class DeviceState {
        State state = State.IDLE;
        /** 归一化后的上一个遮挡状态（沿检测用） */
        int lastActive;
        /** 下次轮询时刻 */
        long nextPollAt;
        /** 第一个光电沿时刻（判向间隔 / 冷却计时共用） */
        long firstEdgeTs;
        /** 第一个沿是否为 A 光电 */
        boolean firstEdgeA;
    }
}
