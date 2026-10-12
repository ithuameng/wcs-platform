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
 * <p>原理：判向光电接入读写器 GPI（{@code 0x0080}）。<b>双沿顺序判向</b>——按两个
 * 光电遮挡的先后顺序判定方向：
 * <pre>
 *   A 光电（{@code gpi-a-bit}）先被遮挡、B 光电（{@code gpi-b-bit}）后被遮挡 → IN（入库）
 *   B 光电先被遮挡、A 光电后被遮挡                          → OUT（出库）
 * </pre>
 * 一趟货物/AGV 连续通过只判向一次，不会因中途遮挡第二个光电再触发反方向。
 *
 * <p>资源开销（自适应轮询，开销远低于持续高频轮询）：
 * <ul>
 *   <li>主循环按 {@code fast-poll-ms}（默认 50ms）节拍遍历设备，但仅对<b>到期</b>设备发起
 *       Modbus 请求；</li>
 *   <li>空闲/冷却期按 {@code idle-poll-ms}（默认 500ms）低频读 {@code GPI_STATUS}，
 *       平时对连接与自动盘点零干扰；</li>
 *   <li>检测到首个光电沿后先经 {@code debounce-ms}（默认 50ms）去抖确认（防触点抖动
 *       误判），再按 {@code fast-poll-ms}（默认 50ms）快速采样等待第二个沿，保证通过中的
 *       判向及时性；</li>
 *   <li>等待超过 {@code timeout-ms}（默认 5000ms）未等到第二沿，回空闲重来。</li>
 * </ul>
 *
 * <p>判向完成后：
 * <ol>
 *   <li>延迟 {@code inventory-delay-ms}（标签由门边缘光电区进入中心天线区的耗时）触发
 *       一次完整盘点，取回此刻在天线区的 EPC 集合，与方向绑定后发布事件：</li>
 *   <li>发布 {@link PlcDataEvent}（varName={@code GATE}）+ SSE 推送（topic {@code rfid}，
 *       event {@code GATE}），供业务方与前端监控页消费。</li>
 * </ol>
 *
 * <p>判向本身<b>不输出 GPO 声光</b>：声光联动改由 WMS 校验结果驱动
 * （{@code RfidWmsForwarder} 收到 WMS 校验响应后 PASS→绿灯/FAIL→红灯，维持
 * {@code gpo-hold-ms} 后自动熄灭）。
 *
 * <p>边界处理：两光电几乎同时触发（同时遮挡/抖动）无法判向，忽略；第二沿到达时首沿
 * 必须仍处于遮挡（同一物体连续通过，如 AGV 拖货），首沿中途松开视为折返不判向；
 * 判向成功后进入 {@code cooldown-ms} 冷却，物体逗留/晃动不会重复触发。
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
                              @Value("${wcs.rfid.gate.timeout-ms:5000}") long timeoutMs,
                              @Value("${wcs.rfid.gate.debounce-ms:50}") long debounceMs,
                              @Value("${wcs.rfid.gate.cooldown-ms:800}") long cooldownMs,
                              @Value("${wcs.rfid.gate.inventory-delay-ms:300}") long inventoryDelayMs,
                              @Value("${wcs.rfid.gate.gpi-a-bit:0}") int gpiABit,
                              @Value("${wcs.rfid.gate.gpi-b-bit:1}") int gpiBBit,
                              @Value("${wcs.rfid.gate.active-high:true}") boolean activeHigh) {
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
    }

    @PostConstruct
    public void start() {
        // 主轮询线程：fastPollMs 节拍，仅对到期的设备发 Modbus 请求（自适应轮询）
        pollScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "rfid-gate-poll");
            t.setDaemon(true);
            return t;
        });
        // 任务线程：盘点延迟触发（不与主节拍互相阻塞）
        taskScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "rfid-gate-task");
            t.setDaemon(true);
            return t;
        });
        pollScheduler.scheduleAtFixedRate(this::tick, 500, fastPollMs, TimeUnit.MILLISECONDS);
        log.info("RFID 通道门判向引擎已启动（双沿顺序判向）：idle={}ms fast={}ms debounce={}ms timeout={}ms "
                        + "cooldown={}ms GPI_A=bit{} GPI_B=bit{} activeHigh={}（GPO 声光由 WMS 校验结果驱动）",
                idlePollMs, fastPollMs, debounceMs, timeoutMs, cooldownMs,
                Integer.numberOfTrailingZeros(gpiABit), Integer.numberOfTrailingZeros(gpiBBit),
                activeHigh);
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
            // 自适应采样节奏：空闲/冷却低频，等待第二沿时快速采样
            st.nextPollAt = now + pollInterval(st);
            try {
                int gpi = accessor.readRegister(code, RfidRegisters.GPI_STATUS);
                offlineDetector.onSuccess(code);
                processSample(code, st, gpi, now);
            } catch (Exception e) {
                offlineDetector.onFailure(code, e.getMessage());
                log.debug("RFID 通道门 GPI 读取失败 device={}: {}", code, e.getMessage());
                // 失败退避：设备不可用期间放慢巡检节奏，避免每轮一次断线重建造成连接风暴
                st.nextPollAt = now + Math.max(idlePollMs * 4, 3000);
            }
        }
    }

    /** 自适应采样间隔：首沿去抖/等待第二沿期间用 fast，其余用 idle */
    private long pollInterval(DeviceState st) {
        return (st.state == State.WAIT_A || st.state == State.WAIT_B || st.state == State.DEBOUNCE)
                ? fastPollMs : idlePollMs;
    }

    /** 所有启用中的 RFID_MODBUS 设备 */
    private List<PlcDeviceEntity> rfidDevices() {
        return deviceService.listAll().stream()
                .filter(d -> RfidAutoPollEngine.PROTOCOL.equalsIgnoreCase(d.getProtocol()))
                .filter(d -> !Boolean.FALSE.equals(d.getEnabled()))
                .collect(Collectors.toList());
    }

    // ==================== 判向状态机（双沿顺序判向） ====================

    private void processSample(String deviceCode, DeviceState st, int gpi, long now) {
        // 极性归一化：activeHigh=true 遮挡=1，false 遮挡=0，统一按"遮挡出现沿"判定
        int active = activeHigh ? gpi : (~gpi & 0xFFFF);
        int edges = active & ~st.lastActive;
        st.lastActive = active;

        boolean aEdge = (edges & gpiABit) != 0;
        boolean bEdge = (edges & gpiBBit) != 0;

        switch (st.state) {
            case COOLDOWN:
                // 判向成功后冷却：忽略一切新沿，到期回 IDLE
                if (now - st.firstEdgeTs > cooldownMs) {
                    st.state = State.IDLE;
                    // 物体已完全离开（光电全通）→ 立即推送复位；未全通则等 IDLE 分支继续等
                    if (st.pendingClear && isAllClear(active)) {
                        st.pendingClear = false;
                        publishClear(deviceCode, now);
                    }
                }
                return;
            case IDLE:
                // 复位：上一趟判向完成后光电恢复全通 → 推送"无状态"，再接收新沿
                if (st.pendingClear && isAllClear(active)) {
                    st.pendingClear = false;
                    publishClear(deviceCode, now);
                }
                // 两光电几乎同时触发（同时遮挡/抖动），无先后语义，无法判向
                if (aEdge && bEdge) {
                    log.debug("RFID 通道门两光电同时触发 device={}，视为抖动忽略", deviceCode);
                    return;
                }
                // 首个遮挡沿：先经去抖确认（防触点抖动误判），再进入等待对侧沿
                if (aEdge) {
                    st.state = State.DEBOUNCE; // 首沿 A → 去抖 → WAIT_B → IN（入库）
                    st.firstEdgeTs = now;
                    st.pendingMask = gpiABit;
                } else if (bEdge) {
                    st.state = State.DEBOUNCE; // 首沿 B → 去抖 → WAIT_A → OUT（出库）
                    st.firstEdgeTs = now;
                    st.pendingMask = gpiBBit;
                }
                return;
            case DEBOUNCE: {
                // 去抖确认：首沿持续保持 debounce-ms 视为真实沿；期间消失视为抖动回空闲。
                // 去抖未满但对侧沿已出现且首沿保持 → 双沿齐备直接判向（不等待窗口结束）。
                long otherMask = (st.pendingMask == gpiABit) ? gpiBBit : gpiABit;
                boolean firstHold = (active & st.pendingMask) != 0;
                if (now - st.firstEdgeTs >= debounceMs) {
                    st.state = firstHold
                            ? ((st.pendingMask == gpiABit) ? State.WAIT_B : State.WAIT_A)
                            : State.IDLE;
                } else if ((active & otherMask) != 0) {
                    if (firstHold) {
                        finish(deviceCode, st,
                                (st.pendingMask == gpiABit) ? "IN" : "OUT", now);
                    } else {
                        st.state = State.IDLE;
                    }
                } else if (!firstHold) {
                    st.state = State.IDLE;
                }
                return;
            }
            case WAIT_B:
                // 已见 A 沿，等待 B 沿：判 IN 要求 B 沿到达时 A 仍处于遮挡（同一物体连续通过）
                if (bEdge && (active & gpiABit) != 0) {
                    finish(deviceCode, st, "IN", now);
                } else if (now - st.firstEdgeTs > timeoutMs) {
                    log.debug("RFID 通道门等待 B 光电超时 device={}，重置判向", deviceCode);
                    st.state = State.IDLE;
                }
                return;
            case WAIT_A:
                // 已见 B 沿，等待 A 沿：判 OUT 要求 A 沿到达时 B 仍处于遮挡（同一物体连续通过）
                if (aEdge && (active & gpiBBit) != 0) {
                    finish(deviceCode, st, "OUT", now);
                } else if (now - st.firstEdgeTs > timeoutMs) {
                    log.debug("RFID 通道门等待 A 光电超时 device={}，重置判向", deviceCode);
                    st.state = State.IDLE;
                }
                return;
            default:
                st.state = State.IDLE;
        }
    }

    /**
     * 双沿确认完成 → 判向成功。
     * 不输出 GPO 声光（由 WMS 校验结果驱动），延迟盘点后统一发布 GATE 事件。
     */
    private void finish(String deviceCode, DeviceState st, String direction, long now) {
        st.state = State.COOLDOWN; // 冷却期内忽略新的光电沿
        st.pendingClear = true; // 判向完成，等待光电全通后推送复位事件
        long firstEdgeTs = st.firstEdgeTs;
        long intervalMs = now - firstEdgeTs; // 两个光电沿的时间间隔
        st.firstEdgeTs = now; // 冷却从判向完成时刻起算，而非首沿时刻（两沿间隔长时冷却不被压缩）

        log.info("RFID 通道门判向成功 device={} direction={} 两沿间隔={}ms（不联动 GPO，待 WMS 校验结果）",
                deviceCode, direction, intervalMs);

        // 延迟盘点（标签由光电区进入天线区需要时间），盘点完成统一发布事件
        taskScheduler.schedule(() -> {
            try {
                List<TagData> tags = rfidDriver.inventoryAndCache(deviceCode, true);
                // 判向盘点（force=true）不走 auto-poll 链路，若不主动发布 EPC 事件，
                // 前端监控页"当前可见标签"永远停留在 auto-poll/手动盘点的空闲结果（唤醒子集）。
                // 这里将判向盘点全量标签同步推送，保证过门判向后前端实时显示完整标签列表。
                rfidDriver.publishEpcIfChanged(deviceCode, tags);
                List<String> epcs = tags.stream().map(TagData::getEpcHex).collect(Collectors.toList());
                publishGate(deviceCode, direction, epcs, intervalMs, firstEdgeTs);
            } catch (Exception e) {
                log.warn("RFID 通道门判向后盘点失败 device={} direction={}: {}", deviceCode, direction, e.getMessage());
                publishGate(deviceCode, direction, java.util.Collections.emptyList(), intervalMs, firstEdgeTs);
            }
        }, inventoryDelayMs, TimeUnit.MILLISECONDS);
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

    // ==================== 复位事件发布 ====================

    /** 两个判向光电是否均已恢复通光（无遮挡） */
    private boolean isAllClear(int active) {
        return (active & (gpiABit | gpiBBit)) == 0;
    }

    /** 推送判向复位事件（direction=null）：光电全通，前端恢复"无状态"，WMS 可视为一次过门结束 */
    private void publishClear(String deviceCode, long now) {
        // 物体已完全离开：清空判向盘点写入的"当前可见标签"快照，避免监控页/语义变量
        // 继续显示这趟过门的旧标签（标签不随 GATE 复位自动消失，会滞留到下一次真实盘点）。
        rfidDriver.clearSnapshot(deviceCode);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("deviceCode", deviceCode);
        payload.put("direction", null);
        payload.put("epcList", java.util.Collections.emptyList());
        payload.put("light", null);
        payload.put("timestamp", now);
        try {
            String json = objectMapper.writeValueAsString(payload);
            eventPublisher.publish(new PlcDataEvent(
                    deviceCode, EVENT_VAR, "GPI_GATE_CLEAR", PlcDataType.STRING,
                    json, null, now));
            ssePush.publish(SSE_TOPIC, SSE_EVENT, payload);
            log.info("RFID 通道门状态已复位 device={}（光电全通）", deviceCode);
        } catch (Exception e) {
            log.error("RFID GATE 复位事件发布失败 device={}: {}", deviceCode, e.getMessage());
        }
    }

    // ==================== 光电状态查询（供 GPO 声光联动） ====================

    /**
     * 查询通道门当前是否处于"光电全通"（两个判向光电均无遮挡，物体已完全离开）。
     *
     * <p>供 {@code RfidWmsForwarder} 在 WMS 校验结果返回时判断是否需要点亮 GPO 校验灯：
     * 若此刻光电已全通（物体已离开），说明复位事件（{@link #publishClear}）必然早于亮灯
     * 先发出，此时再亮灯将无人看到、且永远等不到复位熄灭 → 应直接保持熄灭。
     * <p>实时读取寄存器（与判向轮询共享连接、客户端锁内串行，线程安全）；
     * 读取失败视为"仍遮挡"，宁亮勿灭（设备通信异常时灯由复位事件兜底熄灭）。
     */
    public boolean isPhotoGateClear(String deviceCode) {
        try {
            int gpi = accessor.readRegister(deviceCode, RfidRegisters.GPI_STATUS);
            int active = activeHigh ? gpi : (~gpi & 0xFFFF);
            return (active & (gpiABit | gpiBBit)) == 0;
        } catch (Exception e) {
            log.debug("RFID 通道门 GPI 读取失败 device={}: {}", deviceCode, e.getMessage());
            return false;
        }
    }

    // ==================== 内部状态 ====================

    /** 判向状态机：IDLE → 去抖 → 等待对侧沿 → 判向完成/超时重置 */
    private enum State {
        /** 空闲：等待首个遮挡沿 */
        IDLE,
        /** 首沿去抖确认中：防触点抖动误判，确认后进入等待对侧沿 */
        DEBOUNCE,
        /** 已见 A 沿，等待 B 沿（A 先 B 后 → IN） */
        WAIT_B,
        /** 已见 B 沿，等待 A 沿（B 先 A 后 → OUT） */
        WAIT_A,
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
        /** 首个遮挡沿时刻（去抖/等待超时/冷却计时用） */
        long firstEdgeTs;
        /** 去抖中的首个遮挡沿掩码（gpiABit/gpiBBit） */
        int pendingMask;
        /** 本趟已判向完成，等待光电全通后推送复位事件 */
        boolean pendingClear;
    }
}
