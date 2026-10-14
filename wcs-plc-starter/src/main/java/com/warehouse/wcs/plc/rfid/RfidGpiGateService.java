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
 * RFID 通道门光电触发引擎（GPI 沿触发，事件驱动）。
 *
 * <p>原理：判向光电接入读写器 GPI（{@code 0x0080}）。<b>单光电沿触发</b>——任一
 * 判向光电被遮挡产生上升沿即触发一次过门盘点，<b>不判定方向</b>：
 * <ul>
 *   <li>方向语义由 WMS 业务状态判定（先试探入库单、再试探出库单，见 WMS
 *       {@code /conn/rfid/gate} 校验逻辑），WCS 侧不再依赖双光电时序判向；</li>
 *   <li>一趟货物/AGV 连续通过只触发一次（去抖 + 冷却 + 光电复位复位状态），
 *       不会因物体逗留/晃动重复触发。</li>
 * </ul>
 *
 * <p>资源开销（自适应轮询，开销远低于持续高频轮询）：
 * <ul>
 *   <li>主循环按 {@code fast-poll-ms}（默认 50ms）节拍遍历设备，但仅对<b>到期</b>设备发起
 *       Modbus 请求；</li>
 *   <li>空闲/冷却期按 {@code idle-poll-ms}（默认 500ms）低频读 {@code GPI_STATUS}，
 *       平时对连接与自动盘点零干扰；</li>
 *   <li>检测到光电遮挡沿后经 {@code debounce-ms}（默认 50ms）去抖确认（防触点抖动误判），
 *       期间按 {@code fast-poll-ms}（默认 50ms）快速采样；</li>
 *   <li>去抖期间遮挡持续保持则确认触发，期间消失视为抖动回空闲重来。</li>
 * </ul>
 *
 * <p>触发完成后：
 * <ol>
 *   <li>延迟 {@code inventory-delay-ms}（标签由门边缘光电区进入中心天线区的耗时）触发
 *       一次完整盘点，取回此刻在天线区的 EPC 集合后发布事件：</li>
 *   <li>发布 {@link PlcDataEvent}（varName={@code GATE}）+ SSE 推送（topic {@code rfid}，
 *       event {@code GATE}，eventType=TRIGGER），供业务方与前端监控页消费。</li>
 * </ol>
 *
 * <p>触发引擎本身<b>不输出 GPO 声光、不判定方向</b>：方向与声光联动改由 WMS 校验
 * 结果驱动（{@code RfidWmsForwarder} 收到 WMS 校验响应后 PASS→绿灯/FAIL→红灯，
 * 光电复位时熄灭）。
 *
 * <p>边界处理：任一光电产生上升沿即进入去抖确认（防触点抖动误判），确认后触发盘点；
 * 触发成功后进入 {@code cooldown-ms} 冷却，物体逗留/晃动不会重复触发；光电全通
 * （两个判向光电均无遮挡）后复位，恢复接收下一次触发。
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
    /** 触发事件类型：光电沿触发盘点完成（方向由 WMS 业务判定） */
    public static final String EVENT_TYPE_TRIGGER = "TRIGGER";
    /** 复位事件类型：光电全通，物体已完全离开闸门 */
    public static final String EVENT_TYPE_CLEAR = "CLEAR";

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
    /** 过门盘点单天线时长(ms)：独立于全场盘点(500ms×4天线=2s)，过门标签少用短清点缩短 GPO 响应 */
    private final int gateInventoryTimeMs;
    /** 过门盘点天线选择(0=null 全选，见 RfidRegisters.DEFAULT_ANTENNA_MASK)；门洞仅 2 根天线时设掩码使清点减半 */
    private final int gateAntennaMask;
    private final int gpiABit;
    private final int gpiBBit;
    private final boolean activeHigh;
    /** 光电触发时直接复用自动盘点缓存（0ms 无阻塞，跳过实时清点），GPO 声光响应最快；false=始终实时清点 */
    private final boolean useAutoCache;
    /** 缓存最大可接受年龄(ms)：1s 刷新周期+短清点耗时+余量；缓存超龄视为失效，回退一次实时清点兜底 */
    private final long cacheMaxAgeMs;

    private ScheduledExecutorService pollScheduler;
    private ScheduledExecutorService taskScheduler;
    /** deviceCode → 触发状态机 */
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
                              @Value("${wcs.rfid.gate.inventory-time-ms:200}") int gateInventoryTimeMs,
                              @Value("${wcs.rfid.gate.antenna-mask:0}") int gateAntennaMask,
                              @Value("${wcs.rfid.gate.gpi-a-bit:0}") int gpiABit,
                              @Value("${wcs.rfid.gate.gpi-b-bit:1}") int gpiBBit,
                              @Value("${wcs.rfid.gate.active-high:true}") boolean activeHigh,
                              @Value("${wcs.rfid.gate.use-auto-cache:true}") boolean useAutoCache,
                              @Value("${wcs.rfid.gate.cache-max-age-ms:2500}") long cacheMaxAgeMs) {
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
        this.gateInventoryTimeMs = Math.max(50, gateInventoryTimeMs);
        this.gateAntennaMask = gateAntennaMask & 0xFFFF;
        this.gpiABit = 1 << gpiABit;
        this.gpiBBit = 1 << gpiBBit;
        this.activeHigh = activeHigh;
        this.useAutoCache = useAutoCache;
        this.cacheMaxAgeMs = Math.max(500, cacheMaxAgeMs);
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
        log.info("RFID 通道门触发引擎已启动（单光电沿触发，方向由 WMS 业务判定）：idle={}ms fast={}ms debounce={}ms "
                        + "timeout={}ms cooldown={}ms GPI_A=bit{} GPI_B=bit{} activeHigh={}（GPO 声光由 WMS 校验结果驱动）",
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
                st.failStreak = 0;
                processSample(code, st, gpi, now);
            } catch (Exception e) {
                offlineDetector.onFailure(code, e.getMessage());
                log.debug("RFID 通道门 GPI 读取失败 device={}: {}", code, e.getMessage());
                // 失败退避（2026-10-14 现场修复"灯灭后快速折返不触发"）：
                // 沿检测是状态对比式（edges=active & ~lastActive），退避期间不采样，
                // 快速折返的"遮挡→离开"完整过程若落入采样空洞 → 沿永久丢失 → GATE 不发 → 灯不亮。
                // 曾固定退避 3s→1s：1s 仍可能吞掉 <1s 的快速折返。改为快速重试 + 指数拉长：
                // 前 2 次失败 200ms 重试（空洞 <300ms，折返过门不丢沿；偶发断连 1~2s 也能跨过恢复），
                // 持续断连才指数拉长至 ≤1s（防连接风暴，连续失败离线判定由 DeviceOfflineDetector 兜底）。
                st.failStreak++;
                long backoff = st.failStreak <= 2 ? 200L
                        : Math.min(1000L, 200L << (st.failStreak - 2));
                st.nextPollAt = now + backoff;
            }
        }
    }

    /** 自适应采样间隔：首沿去抖确认期间用 fast，其余用 idle */
    private long pollInterval(DeviceState st) {
        return st.state == State.DEBOUNCE ? fastPollMs : idlePollMs;
    }

    /** 所有启用中的 RFID_MODBUS 设备 */
    private List<PlcDeviceEntity> rfidDevices() {
        return deviceService.listAll().stream()
                .filter(d -> RfidAutoPollEngine.PROTOCOL.equalsIgnoreCase(d.getProtocol()))
                .filter(d -> !Boolean.FALSE.equals(d.getEnabled()))
                .collect(Collectors.toList());
    }

    // ==================== 触发状态机（单光电沿触发，不判向） ====================

    private void processSample(String deviceCode, DeviceState st, int gpi, long now) {
        // 极性归一化：activeHigh=true 遮挡=1，false 遮挡=0，统一按"遮挡出现沿"判定
        int active = activeHigh ? gpi : (~gpi & 0xFFFF);
        int edges = active & ~st.lastActive;
        st.lastActive = active;

        // 任一判向光电被遮挡 → 触发信号（不区分 A/B 先后，方向由 WMS 业务判定）
        boolean anyEdge = (edges & (gpiABit | gpiBBit)) != 0;
        boolean anyHold = (active & (gpiABit | gpiBBit)) != 0;

        switch (st.state) {
            case COOLDOWN:
                // 触发成功后冷却：忽略一切新沿，到期回 IDLE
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
                // 复位：上一趟触发完成后光电恢复全通 → 推送"无状态"，再接收新沿
                if (st.pendingClear && isAllClear(active)) {
                    st.pendingClear = false;
                    publishClear(deviceCode, now);
                }
                // 任一光电遮挡上升沿 → 去抖确认（防触点抖动误判）
                if (anyEdge) {
                    st.state = State.DEBOUNCE;
                    st.firstEdgeTs = now;
                    // 关键（2026-10-14 链路耗时优化）：进入去抖确认后立即切 fast 采样节拍。
                    // 否则下一次采样按上一个 IDLE 周期排期（空闲节拍数百 ms），
                    // 去抖确认被白白拖长（实测"光电沿→触发"278ms，其中大部分是这一个等待）。
                    st.nextPollAt = now + fastPollMs;
                    // 打点：光电沿采样时刻（2026-10-14 链路耗时排查：edgeTs → GATE 事件 → GPO 指令）
                    log.info("RFID 通道门光电沿检测 device={} edgeTs={}（gpi=0x{}，进入去抖确认，fast 采样 {}ms 后确认）",
                            deviceCode, now, Integer.toHexString(gpi & 0xFFFF), fastPollMs);
                }
                return;
            case DEBOUNCE:
                // 去抖确认：任一光电持续遮挡 debounce-ms 视为真实触发；期间消失视为抖动回空闲
                if (now - st.firstEdgeTs >= debounceMs) {
                    if (anyHold) {
                        trigger(deviceCode, st, now);
                    } else {
                        st.state = State.IDLE;
                    }
                } else if (!anyHold) {
                    st.state = State.IDLE;
                }
                return;
            default:
                st.state = State.IDLE;
        }
    }

    /**
     * 光电沿去抖确认完成 → 触发一次过门盘点。
     * 不判定方向、不输出 GPO 声光（方向与声光由 WMS 校验结果驱动），延迟盘点后统一发布 GATE 事件。
     */
    private void trigger(String deviceCode, DeviceState st, long now) {
        st.state = State.COOLDOWN; // 冷却期内忽略新的光电沿
        st.pendingClear = true; // 触发完成，等待光电全通后推送复位事件
        long firstEdgeTs = st.firstEdgeTs;
        st.firstEdgeTs = now; // 冷却从触发完成时刻起算

        log.info("RFID 通道门触发盘点 device={}（单光电沿触发，方向由 WMS 业务校验判定，不联动 GPO）", deviceCode);

        // 延迟盘点（标签由光电区进入天线区需要时间），盘点完成统一发布事件
        taskScheduler.schedule(() -> {
            try {
                // 优先直接复用自动盘点缓存（0ms 无阻塞）：auto-poll 对门洞设备按
                // wcs.rfid.gate.auto-poll-interval-ms（默认 1s）高频短清点持续刷新缓存，
                // 缓存非空且足够新鲜时即代表"此刻门洞读区标签"，跳过实时清点，GPO 响应最快。
                if (useAutoCache) {
                    List<TagData> cached = rfidDriver.getLatestSnapshotTags(deviceCode);
                    long cacheTs = rfidDriver.getLatestSnapshotTs(deviceCode);
                    long cacheAge = cacheTs == 0 ? Long.MAX_VALUE : System.currentTimeMillis() - cacheTs;
                    if (cached != null && !cached.isEmpty() && cacheAge <= cacheMaxAgeMs) {
                        log.info("RFID 通道门触发 device={} 复用自动盘点缓存（0ms 清点，缓存年龄 {}ms，标签 {}）",
                                deviceCode, cacheAge, cached.size());
                        rfidDriver.publishEpcIfChanged(deviceCode, cached);
                        List<String> epcs = cached.stream().map(TagData::getEpcHex).collect(Collectors.toList());
                        publishGate(deviceCode, epcs, firstEdgeTs);
                        return;
                    }
                    log.info("RFID 通道门触发 device={} 缓存不可用（cached={} 年龄={}ms）回退实时清点",
                            deviceCode, cached == null ? "null" : cached.size(),
                            cacheAge == Long.MAX_VALUE ? -1 : cacheAge);
                }
                // 回退路径：实时清点（原逻辑）。过门盘点使用独立短清点时长
                // （gate.inventory-time-ms，默认 150ms×单天线），避免复用全场 500ms×4≈2s。
                Integer mask = gateAntennaMask > 0 ? gateAntennaMask : null;
                RfidInventoryService.InventoryOptions gateOpts =
                        new RfidInventoryService.InventoryOptions(gateInventoryTimeMs, mask);
                List<TagData> tags = rfidDriver.inventoryAndCache(deviceCode, true, gateOpts);
                // 触发盘点（force=true）不走 auto-poll 链路，若不主动发布 EPC 事件，
                // 前端监控页"当前可见标签"永远停留在 auto-poll/手动盘点的空闲结果（唤醒子集）。
                // 这里将触发盘点全量标签同步推送，保证过门后前端实时显示完整标签列表。
                rfidDriver.publishEpcIfChanged(deviceCode, tags);
                List<String> epcs = tags.stream().map(TagData::getEpcHex).collect(Collectors.toList());
                publishGate(deviceCode, epcs, firstEdgeTs);
            } catch (Exception e) {
                log.warn("RFID 通道门触发后盘点失败 device={}: {}", deviceCode, e.getMessage());
                publishGate(deviceCode, java.util.Collections.emptyList(), firstEdgeTs);
            }
        }, inventoryDelayMs, TimeUnit.MILLISECONDS);
    }

    // ==================== GATE 事件发布 ====================

    private void publishGate(String deviceCode, List<String> epcs, long edgeTs) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("deviceCode", deviceCode);
        payload.put("eventType", EVENT_TYPE_TRIGGER);
        payload.put("direction", null); // 方向由 WMS 业务判定，WCS 不预置
        payload.put("epcList", epcs);
        payload.put("light", null); // 声光由 WMS 校验结果驱动
        payload.put("edgeTime", edgeTs);
        payload.put("timestamp", System.currentTimeMillis());

        try {
            String json = objectMapper.writeValueAsString(payload);
            eventPublisher.publish(new PlcDataEvent(
                    deviceCode, EVENT_VAR, "GPI_GATE", PlcDataType.STRING,
                    json, null, System.currentTimeMillis()));
            ssePush.publish(SSE_TOPIC, SSE_EVENT, payload);
            log.info("RFID 通道门触发事件已发布 device={} edgeTs={} 事件链路耗时={}ms 标签={} epc={}（方向待 WMS 校验）",
                    deviceCode, edgeTs, System.currentTimeMillis() - edgeTs, epcs.size(), String.join(",", epcs));
        } catch (Exception e) {
            log.error("RFID GATE 事件发布失败 device={}: {}", deviceCode, e.getMessage());
        }
    }

    // ==================== 复位事件发布 ====================

    /** 两个判向光电是否均已恢复通光（无遮挡） */
    private boolean isAllClear(int active) {
        return (active & (gpiABit | gpiBBit)) == 0;
    }

    /** 推送复位事件（eventType=CLEAR）：光电全通，前端恢复"无状态"，WMS 可视为一次过门结束 */
    private void publishClear(String deviceCode, long now) {
        // 物体已完全离开：清空触发盘点写入的"当前可见标签"快照，避免监控页/语义变量
        // 继续显示这趟过门的旧标签（标签不随 GATE 复位自动消失，会滞留到下一次真实盘点）。
        rfidDriver.clearSnapshot(deviceCode);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("deviceCode", deviceCode);
        payload.put("eventType", EVENT_TYPE_CLEAR);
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

    /** 触发状态机：IDLE → 去抖 → 触发/冷却 → IDLE */
    private enum State {
        /** 空闲：等待任一光电遮挡沿 */
        IDLE,
        /** 遮挡沿去抖确认中：防触点抖动误判，确认后触发盘点 */
        DEBOUNCE,
        /** 触发完成冷却：忽略新沿，到期回 IDLE */
        COOLDOWN
    }

    /** 单设备触发状态（线程内单写、无并发竞争） */
    private static class DeviceState {
        State state = State.IDLE;
        /** 归一化后的上一个遮挡状态（沿检测用） */
        int lastActive;
        /** 下次轮询时刻 */
        long nextPollAt;
        /** 首个遮挡沿时刻（去抖/冷却计时用） */
        long firstEdgeTs;
        /** 本趟已触发完成，等待光电全通后推送复位事件 */
        boolean pendingClear;
        /** 连续 GPI 读取失败次数（失败退避指数拉长用，成功清零） */
        int failStreak;
    }
}
