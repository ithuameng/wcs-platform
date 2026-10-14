package com.warehouse.wcs.plc.rfid;

import com.warehouse.wcs.plc.core.PlcDataEvent;
import com.warehouse.wcs.plc.core.PlcDataPublisher;
import com.warehouse.wcs.plc.core.PlcDriver;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Modbus TCP RFID 读写器驱动（协议标识 {@code RFID_MODBUS}）。
 *
 * <p>在 {@link RfidRegisterAccessor} + {@link RfidInventoryService} 之上实现 {@link PlcDriver} 接口，
 * 由 DriverRegistry 按协议自动注册（协议标识 {@code RFID_MODBUS}）。
 *
 * <p>变量地址约定（对应 t_plc_variable.var_address，
 * 使前端 RfidMonitor.vue 无感切换）：
 * <pre>
 *   EPC           → 触发一次盘点，返回第一个标签的 EPC（STRING）
 *   ALL_EPCS      → 触发一次盘点，返回全部标签 EPC 逗号分隔（STRING）
 *   ANTENNA       → 最近一次盘点第一标签的天线 ID（INT）
 *   RSSI          → 最近一次盘点第一标签的信号强度（INT）
 *   TAG_COUNT     → 最近一次盘点标签数量（INT，缓存为空时触发一次盘点）
 *   LAST_READ_EPC → 最近一次盘点第一个 EPC（STRING）
 *   LAST_READ_TIME → 最近一次盘点时间（STRING，格式 HH:mm:ss.SSS）
 *   INVENTORY     → 写 true 触发一次盘点；读返回最近一次标签数量（INT）
 * </pre>
 *
 * <p>除此之外的 var_address 解析为寄存器地址（支持 {@code 0x0190} 十六进制或 {@code 400} 十进制），
 * 走单寄存器直读/直写，用于操作状态、GPI、天线端口等只读寄存器的监控。
 */
@Component
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ModbusRfidDriver implements PlcDriver {

    private static final Logger log = LoggerFactory.getLogger(ModbusRfidDriver.class);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    /** 最近一次盘点结果快照（deviceCode → snapshot），供 ANTENNA/RSSI/LAST_READ_* 读取 */
    private final ConcurrentHashMap<String, InventorySnapshot> lastInventory = new ConcurrentHashMap<>();
    /** deviceCode → 最近一次盘点触发时刻，用于最小触发间隔限速 */
    private final ConcurrentHashMap<String, Long> lastInventoryTs = new ConcurrentHashMap<>();

    private final RfidInventoryService inventoryService;
    private final RfidRegisterAccessor accessor;
    private final PlcDataPublisher eventPublisher;
    /** 快照有效期(ms)：语义变量读取时若快照在有效期内直接返回缓存，过期才重新触发盘点（默认 2000） */
    private final long snapshotFreshMs;
    /** 最短盘点触发间隔(ms)：防止高频连续触发导致设备不稳定（默认 10000） */
    private final long minInventoryIntervalMs;
    /** EPC 前缀白名单（已大写化，配置逗号分隔）：非空时仅保留 EPC 以任一前缀开头的标签，其余过滤丢弃；空=不过滤 */
    private final List<String> tagFilterPrefixes;
    /** deviceCode → 上次推送的 EPC 逗号分隔串（EPC 变化检测，用于 SSE 事件发布） */
    private final ConcurrentHashMap<String, String> lastEpcValue = new ConcurrentHashMap<>();

    public ModbusRfidDriver(RfidInventoryService inventoryService, RfidRegisterAccessor accessor,
                            PlcDataPublisher eventPublisher,
                            @Value("${wcs.rfid.snapshot-fresh-ms:500}") long snapshotFreshMs,
                            @Value("${wcs.rfid.min-inventory-interval-ms:10000}") long minInventoryIntervalMs,
                            @Value("${wcs.rfid.tag-filter-prefixes:}") String tagFilterPrefixes) {
        this.inventoryService = inventoryService;
        this.accessor = accessor;
        this.eventPublisher = eventPublisher;
        this.snapshotFreshMs = Math.max(0, snapshotFreshMs);
        this.minInventoryIntervalMs = Math.max(3000, minInventoryIntervalMs);
        this.tagFilterPrefixes = parsePrefixes(tagFilterPrefixes);
    }

    @Override
    public String getProtocol() {
        return "RFID_MODBUS";
    }

    @Override
    public Object read(String deviceCode, String address, PlcDataType type, Integer strLength) {
        String addr = address == null ? "" : address.trim().toUpperCase();

        // ============ 语义变量 ============
        switch (addr) {
            case "EPC":
            case "ALL_EPCS":
                return readAllEpc(deviceCode, addr);
            case "TAG_COUNT":
                return readTagCount(deviceCode);
            case "ANTENNA":
                return readFirstField(deviceCode, "ANTENNA", 0);
            case "RSSI":
                return readFirstField(deviceCode, "RSSI", 0);
            case "LAST_READ_EPC":
                return readLastEpc(deviceCode);
            case "LAST_READ_TIME":
                return readLastTime(deviceCode);
            case "INVENTORY":
                return readTagCount(deviceCode);
            default:
                break;
        }

        // ============ 寄存器直读 ============
        int reg = parseAddress(addr);
        int value = accessor.readRegister(deviceCode, reg);
        return convert(value, type);
    }

    @Override
    public void write(String deviceCode, String address, PlcDataType type, Object rawValue) {
        String addr = address == null ? "" : address.trim().toUpperCase();

        if ("INVENTORY".equals(addr)) {
            // 写 true（或任意非零/布尔 true）触发一次真实盘点
            if (toBoolean(rawValue)) {
                // force=true：跳过最小触发间隔限速，确保"手动触发"就是立即盘点；
                // 盘点结果回灌快照缓存（供语义变量/变量点表读取），并按 EPC 变化发布 SSE 事件（驱动监控页实时刷新）。
                List<TagData> tags = inventoryAndCache(deviceCode, true);
                publishEpcIfChanged(deviceCode, tags);
                log.info("RFID_MODBUS INVENTORY 触发盘点 device={} 标签数={}", deviceCode, tags.size());
            }
            return;
        }

        // 寄存器直写
        int reg = parseAddress(addr);
        int value = toRegisterValue(rawValue, type);
        accessor.writeRegister(deviceCode, reg, value);
        log.debug("RFID_MODBUS 写寄存器 device={} addr=0x{} value={}", deviceCode, addr, value);
    }

    @Override
    public Map<String, Object> readVarsBatch(String deviceCode, List<PlcVariableEntity> vars) {
        Map<String, Object> result = new HashMap<>();
        if (vars == null) {
            return result;
        }
        for (PlcVariableEntity v : vars) {
            try {
                Object value = read(deviceCode, v.getVarAddress(),
                        PlcDataType.of(v.getDataType()), v.getStrLength());
                result.put(v.getVarName(), value);
            } catch (Exception e) {
                log.warn("RFID_MODBUS 批量读取失败 varName={}: {}", v.getVarName(), e.getMessage());
                result.put(v.getVarName(), null);
            }
        }
        return result;
    }

    // ==================== 语义变量实现 ====================

    /**
     * 执行一次完整盘点并刷新快照缓存（受最小触发间隔限速）。
     *
     * @param deviceCode 设备编码
     * @return 本次（或缓存）盘点到的标签列表
     * @see #inventoryAndCache(String, boolean)
     */
    public List<TagData> inventoryAndCache(String deviceCode) {
        return inventoryAndCache(deviceCode, false, null);
    }

    /**
     * 执行一次完整盘点并刷新快照缓存。
     *
     * <p>{@code force=true} 跳过最小触发间隔检查，用于通道门判向盘点等对时效性有要求的场景。
     * auto 盘点引擎（{@link RfidAutoPollEngine}）调用时 {@code force=false}，受间隔限速保护，
     * 避免高频连续触发导致设备不稳定（实测该读写器固件在连续盘点时不回复并主动断开连接）。
     *
     * @param deviceCode 设备编码
     * @param force      true=强制触发（跳过间隔检查）
     * @return 本次（或缓存）盘点到的标签列表
     */
    public List<TagData> inventoryAndCache(String deviceCode, boolean force) {
        return inventoryAndCache(deviceCode, force, null);
    }

    /**
     * 执行一次完整盘点并刷新快照缓存（可携带盘点参数）。
     *
     * <p>通道门过门盘点（{@code RfidGpiGateService}）通过此重载传入 {@code gate.inventory-time-ms}，
     * 使用比全场盘点更短的清点时长（过门标签量远小于全场 100+，无需 500ms/天线×4 天线=2s 清点），
     * 显著缩短"光电触发 → GATE 事件 → WMS 校验 → GPO 声光"的链路延迟。</p>
     *
     * @param deviceCode 设备编码
     * @param force      true=强制触发（跳过间隔检查）
     * @param options    盘点参数（可为 null，使用全局 wcs.rfid.inventory-time-ms 与全天线）
     * @return 本次（或缓存）盘点到的标签列表
     */
    public List<TagData> inventoryAndCache(String deviceCode, boolean force,
                                           RfidInventoryService.InventoryOptions options) {
        if (!force) {
            Long last = lastInventoryTs.get(deviceCode);
            long now = System.currentTimeMillis();
            if (last != null && (now - last) < minInventoryIntervalMs) {
                log.trace("RFID 盘点跳过触发 device={}: 距上次 {}ms < 最小间隔 {}ms",
                        deviceCode, now - last, minInventoryIntervalMs);
                InventorySnapshot snap = lastInventory.get(deviceCode);
                return snap == null ? List.of() : snap.tags;
            }
        }
        try {
            List<TagData> tags = inventoryService.inventory(deviceCode, options);
            if (!tagFilterPrefixes.isEmpty()) {
                int before = tags.size();
                List<TagData> kept = tags.stream()
                        .filter(t -> matchesTagPrefix(t.getEpcHex()))
                        .collect(Collectors.toList());
                if (kept.size() != before) {
                    log.info("RFID 标签过滤 device={} 保留 {}/{}（前缀白名单={}）",
                            deviceCode, kept.size(), before, tagFilterPrefixes);
                }
                tags = kept;
            }
            lastInventory.put(deviceCode, new InventorySnapshot(tags, LocalTime.now()));
            return tags;
        } finally {
            // 无论成功还是失败都记录触发时刻，防止失败风暴（失败后依然受最短间隔限速，
            // 否则 auto 盘点引擎每 pollIntervalMs 都会再次真正触发，把设备打到不稳定）。
            lastInventoryTs.put(deviceCode, System.currentTimeMillis());
        }
    }

    /**
     * 读 EPC/ALL_EPCS：优先返回有效期内的盘点快照（避免每次读都触发一次完整盘点，
     * 自动盘点引擎在后台持续刷新快照）；快照缺失或过期才主动触发一次盘点。
     * EPC 场景返回第一个标签 EPC，ALL_EPCS 返回逗号分隔全部 EPC。
     */
    private String readAllEpc(String deviceCode, String addr) {
        List<TagData> tags = snapshotTags(deviceCode);
        if (tags == null) {
            tags = inventoryAndCache(deviceCode);
        }
        if (tags.isEmpty()) {
            return "";
        }
        if ("EPC".equals(addr)) {
            return tags.get(0).getEpcHex();
        }
        StringBuilder sb = new StringBuilder();
        for (TagData t : tags) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(t.getEpcHex());
        }
        return sb.toString();
    }

    private int readTagCount(String deviceCode) {
        List<TagData> tags = snapshotTags(deviceCode);
        if (tags == null) {
            // 快照缺失或过期：触发一次盘点
            tags = inventoryAndCache(deviceCode);
        }
        return tags.size();
    }

    // ==================== 缓存快照读取（供光电触发复用，0ms 无阻塞） ====================

    /**
     * 读取最近一次盘点快照的标签列表（不触发盘点，0ms 无阻塞）。
     *
     * <p>供通道门光电触发引擎直接复用自动盘点缓存：auto-poll 对门洞设备按
     * {@code wcs.rfid.gate.auto-poll-interval-ms}（默认 1s）高频短清点持续刷新，
     * 光电沿触发时读此缓存即可拿到"此刻门洞读区标签"，省掉一次实时清点阻塞，
     * GPO 声光响应最快。缓存标签 = 最近一次清点完成时刻的读区实况。
     *
     * @return 快照标签列表；从未盘点过返回 {@code null}（调用方应回退实时清点）
     */
    public List<TagData> getLatestSnapshotTags(String deviceCode) {
        InventorySnapshot snapshot = lastInventory.get(deviceCode);
        return snapshot == null ? null : snapshot.tags;
    }

    /**
     * 最近一次盘点快照的完成时刻(ms)，供调用方判断缓存新鲜度。
     *
     * @return 快照完成时刻；从未盘点过返回 0
     */
    public long getLatestSnapshotTs(String deviceCode) {
        InventorySnapshot snapshot = lastInventory.get(deviceCode);
        return snapshot == null ? 0L : snapshot.ts;
    }

    /** 取快照标签列表；快照缺失或超过有效期返回 null（调用方决定是否触发盘点） */
    private List<TagData> snapshotTags(String deviceCode) {
        InventorySnapshot snapshot = lastInventory.get(deviceCode);
        if (snapshot != null && System.currentTimeMillis() - snapshot.ts <= snapshotFreshMs) {
            return snapshot.tags;
        }
        return null;
    }

    private int readFirstField(String deviceCode, String field, int def) {
        InventorySnapshot snapshot = lastInventory.get(deviceCode);
        if (snapshot == null || snapshot.tags.isEmpty()) {
            return def;
        }
        TagData first = snapshot.tags.get(0);
        return "RSSI".equals(field) ? first.getRssi() : first.getAntennaId();
    }

    private String readLastEpc(String deviceCode) {
        InventorySnapshot snapshot = lastInventory.get(deviceCode);
        if (snapshot == null || snapshot.tags.isEmpty()) {
            return "";
        }
        return snapshot.tags.get(0).getEpcHex();
    }

    private String readLastTime(String deviceCode) {
        InventorySnapshot snapshot = lastInventory.get(deviceCode);
        return snapshot == null ? "" : snapshot.time.format(TIME_FMT);
    }

    // ==================== EPC 变化事件发布 ====================

    /**
     * 盘点后对比上次 EPC 列表，有变化则发布 {@code PlcDataEvent(ALL_EPCS)}（SSE 桥监听后推送监控页）。
     * 自动盘点引擎与手动触发盘点共用此方法，保证"手动盘点结果实时推送到前端"。
     *
     * <p>synchronized：auto-poll 与判向盘点在不同线程并发调用，必须串行化
     * {@code lastEpcValue} 的"读旧值-比对-写新值"序列，否则并发时两个线程读到同一旧值，
     * 后写者把先写者的结果覆盖回旧值，导致 EPC 变化事件丢失或监控页残留旧标签。
     */
    public synchronized void publishEpcIfChanged(String deviceCode, List<TagData> tags) {
        String allEpc = tags.stream()
                .map(TagData::getEpcHex)
                .collect(Collectors.joining(","));
        String prev = lastEpcValue.get(deviceCode);
        if (!allEpc.equals(prev)) {
            lastEpcValue.put(deviceCode, allEpc);
            eventPublisher.publish(new PlcDataEvent(
                    deviceCode, "ALL_EPCS", "ALL_EPCS", PlcDataType.STRING, allEpc, prev, System.currentTimeMillis()));
            log.info("RFID 盘点变化 device={} 标签数={} prev=[{}] cur=[{}]", deviceCode, tags.size(), prev, allEpc);
        }
    }

    /**
     * 清空设备"当前可见标签"（判向复位/物体完全离开光电区时调用）。
     *
     * <p>判向盘点会把过门标签写入快照缓存并推送 {@code ALL_EPCS}，监控页"当前可见标签"
     * 随之显示这批标签。物体离开后若不主动清空，快照（snapshot-fresh-ms 内）与 SSE 桥的
     * 最近一次 payload 会继续展示这些"实际上已不存在的旧标签"。本方法：
     * <ol>
     *   <li>快照置空（语义变量读取立即返回无标签）；</li>
     *   <li>清空 EPC 变化基线；</li>
     *   <li>发布 {@code ALL_EPCS=""} 事件，SSE 桥收到后监控页立即清空显示。</li>
     * </ol>
     * 仅当上次确实有非空标签才发布清空事件，避免无谓刷屏。
     */
    public synchronized void clearSnapshot(String deviceCode) {
        lastInventory.put(deviceCode, new InventorySnapshot(Collections.emptyList(), LocalTime.now()));
        String prev = lastEpcValue.put(deviceCode, "");
        if (prev != null && !prev.isEmpty()) {
            eventPublisher.publish(new PlcDataEvent(
                    deviceCode, "ALL_EPCS", "ALL_EPCS", PlcDataType.STRING, "", prev, System.currentTimeMillis()));
            log.info("RFID 当前可见标签已清空 device={} prev=[{}]", deviceCode, prev);
        }
    }

    // ==================== 工具 ====================

    /**
     * 解析 EPC 前缀白名单配置（逗号分隔，统一转大写；空串/空白=空列表=不过滤）。
     */
    private static List<String> parsePrefixes(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(String::toUpperCase)
                .collect(Collectors.toList());
    }

    /**
     * 判断 EPC（大写化）是否匹配任一前缀。null/空 EPC 一律视为不匹配（丢弃）。
     */
    private boolean matchesTagPrefix(String epcHex) {
        if (epcHex == null || epcHex.isEmpty()) {
            return false;
        }
        String upper = epcHex.toUpperCase();
        return tagFilterPrefixes.stream().anyMatch(upper::startsWith);
    }

    /**
     * 解析寄存器地址：{@code 0x0190} 十六进制 / {@code 0190}、{@code 400} 十进制。
     */
    public static int parseAddress(String address) {
        if (address == null || address.trim().isEmpty()) {
            throw new IllegalArgumentException("寄存器地址不能为空");
        }
        String s = address.trim();
        if (s.startsWith("0X") || s.startsWith("0x")) {
            return Integer.parseInt(s.substring(2), 16);
        }
        return Integer.parseInt(s, 10);
    }

    /**
     * 按 PLC 数据类型转换寄存器值。
     */
    private static Object convert(int value, PlcDataType type) {
        if (type == null) {
            return value;
        }
        switch (type) {
            case BOOL:
                return value != 0;
            case BYTE:
                return value & 0xFF;
            case INT:
                return (short) value;
            case DINT:
                return value;
            default:
                return value; // UINT/UDINT/REAL/LREAL/STRING 保留原始无符号值
        }
    }

    private static int toRegisterValue(Object rawValue, PlcDataType type) {
        if (rawValue == null) {
            return 0;
        }
        if (rawValue instanceof Number) {
            return ((Number) rawValue).intValue() & 0xFFFF;
        }
        return Integer.parseInt(String.valueOf(rawValue).trim());
    }

    private static boolean toBoolean(Object rawValue) {
        if (rawValue == null) {
            return false;
        }
        if (rawValue instanceof Boolean) {
            return (Boolean) rawValue;
        }
        if (rawValue instanceof Number) {
            return ((Number) rawValue).intValue() != 0;
        }
        String s = String.valueOf(rawValue).trim();
        return "true".equalsIgnoreCase(s) || "1".equals(s);
    }

    // ==================== 内部快照 ====================

    /**
     * 一次盘点结果快照。
     */
    private static class InventorySnapshot {
        final List<TagData> tags;
        final LocalTime time;
        /** 盘点完成时刻(ms)，用于快照有效期判断 */
        final long ts;

        InventorySnapshot(List<TagData> tags, LocalTime time) {
            this.tags = tags;
            this.time = time;
            this.ts = System.currentTimeMillis();
        }
    }
}
