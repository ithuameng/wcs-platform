package com.warehouse.wcs.plc.rfid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.warehouse.wcs.plc.modbus.ModbusRfidConnectionManager;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * RFID 盘点流程编排器。
 *
 * <p>实现协议文档 2.4 节的完整盘点流程：
 * <pre>
 *   1. 写配置（可选）：设置 0x0002 盘点时长、0x0003 天线选择
 *   2. 读 0x0190 → 触发盘点，返回第一批标签数据总字节数 N（含 0x0200/0x0201 头 4B）
 *      - N=0：无标签，结束
 *   3. 读 0x0200 起始 N/2 个寄存器：
 *      - reg[0] = 0x0200 = 标签个数（第一批有效）
 *      - reg[1] = 0x0201 = 下一批字节数 M（0=最后一批）
 *      - reg[2..] = 标签字节流
 *   4. 若 M>0：N=M，回到步骤 3（单批最多 125 寄存器，N 最大 250 需两批）
 *   5. 拼接所有标签字节流 → {@link TagDataParser} 解析
 * </pre>
 *
 * <p>同一设备的完整盘点流程互斥执行（per-device 锁），避免多线程交叉读写寄存器。
 */
@Service
@ConditionalOnProperty(prefix = "wcs.plc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RfidInventoryService {

    private static final Logger log = LoggerFactory.getLogger(RfidInventoryService.class);

    /** 盘点流程批次迭代上限，防止设备异常导致死循环 */
    private static final int MAX_BATCHES = 50;

    private final RfidRegisterAccessor accessor;
    private final ModbusRfidConnectionManager connectionManager;
    private final ConcurrentHashMap<String, Object> deviceLocks = new ConcurrentHashMap<>();
    /** 已确认未实现 0x0191 状态寄存器的设备（仅首次提示一次，避免 DEBUG 级别下每次盘点刷屏） */
    private final Set<String> statusUnsupportedNotified = ConcurrentHashMap.newKeySet();

    /** 软重启等待时长（ms）：设备重启期间旧连接断开，需等待重启完成再重建连接 */
    @Value("${wcs.rfid.soft-restart-wait-ms:15000}")
    private long restartWaitMs = 15000;

    /** 默认单个天线盘点时长（ms）：盘点标签过多时调大此值可显著提升单次清点数量 */
    @Value("${wcs.rfid.inventory-time-ms:100}")
    private int defaultInventoryTimeMs = RfidRegisters.DEFAULT_INVENTORY_TIME_MS;

    public RfidInventoryService(RfidRegisterAccessor accessor, ModbusRfidConnectionManager connectionManager) {
        this.accessor = accessor;
        this.connectionManager = connectionManager;
    }

    /**
     * 触发一次完整盘点（使用设备当前寄存器配置）。
     *
     * @param deviceCode 设备编码
     * @return 盘点到的标签列表（可能为空）
     */
    public List<TagData> inventory(String deviceCode) {
        return inventory(deviceCode, null);
    }

    /**
     * 触发一次完整盘点，可携带盘点配置。
     *
     * @param deviceCode 设备编码
     * @param options    盘点配置（可为 null，使用设备当前配置）
     * @return 盘点到的标签列表（可能为空）
     */
    public List<TagData> inventory(String deviceCode, InventoryOptions options) {
        Object lock = deviceLocks.computeIfAbsent(deviceCode, k -> new Object());
        synchronized (lock) {
            // 1. 写配置：盘点前强制写天线选择，确保天线掩码不为 0。
            //    实测该设备固件在异常/重启后 0x0003 会被复位为 0，此时触发盘点必返回
            //    slave device failure（"没有选择任何天线"），因此每次盘点前都要确保天线已选。
            //    options 未指定时使用默认值（天线 1-4 全选，DEFAULT_ANTENNA_MASK=0x000F）。
            int antennaMask = options != null && options.antennaMask != null
                    ? options.antennaMask : RfidRegisters.DEFAULT_ANTENNA_MASK;
            int inventoryTimeMs = options != null && options.inventoryTimeMs != null
                    ? options.inventoryTimeMs : defaultInventoryTimeMs;

            try {
                // 盘点前强制写天线配置 + 执行盘点，任一环节失败均进入自愈分支
                writeInventoryConfig(deviceCode, inventoryTimeMs, antennaMask);
                return doInventory(deviceCode, options);
            } catch (Exception e) {
                // 2. 自愈分层（避免每次失败都走 15s 软重启终极大招，过度放大不可用窗口）：
                //    ① 轻量重连后重试一次——覆盖网络抖动/固件瞬断/盘点窗口冲突等瞬态错误；
                //    ② 重试仍失败才软重启设备（写 0x0086=1）——设备固件在持续高频盘点触发下
                //       会进入错误状态（0x0088 非 0，0x0190 返回 slave device failure），
                //       软重启是唯一可靠恢复手段（厂家工具也依赖此复位），仅重试一次。
                log.warn("RFID 盘点失败 device={}: {}，轻量重连后重试一次", deviceCode, e.getMessage());
                try {
                    connectionManager.reconnect(deviceCode);
                    writeInventoryConfig(deviceCode, inventoryTimeMs, antennaMask);
                    return doInventory(deviceCode, options);
                } catch (Exception e2) {
                    log.warn("RFID 盘点重连重试仍失败 device={}: {}，尝试软重启设备后重试", deviceCode, e2.getMessage());
                    boolean restarted = softRestart(deviceCode);
                    if (!restarted) {
                        log.error("RFID 软重启失败或超时 device={}，放弃本次盘点", deviceCode);
                        throw e2;
                    }
                    writeInventoryConfig(deviceCode, inventoryTimeMs, antennaMask);
                    return doInventory(deviceCode, options);
                }
            }
        }
    }

    /**
     * 盘点前写配置寄存器：盘点时长（0x0002）+ 天线选择（0x0003）。
     * 单独成方法以便盘点失败自愈后复用（软重启会复位天线选择）。
     */
    private void writeInventoryConfig(String deviceCode, int inventoryTimeMs, int antennaMask) {
        accessor.writeRegister(deviceCode, RfidRegisters.ANTENNA_INVENTORY_TIME, inventoryTimeMs);
        accessor.writeRegister(deviceCode, RfidRegisters.ANTENNA_SELECTION, antennaMask);
    }

    /**
     * 执行一次完整盘点（不含写配置与自愈逻辑）。
     *
     * <p>协议文档 2.4 节盘点流程：
     * <pre>
     *   1. 读 0x0190 → 触发盘点，返回第一批标签数据总字节数 N（含 0x0200/0x0201 头 4B）
     *      - N=0：无标签，结束
     *   2. 读 0x0200 起始 N/2 个寄存器：
     *      - reg[0] = 0x0200 = 标签个数（第一批有效）
     *      - reg[1] = 0x0201 = 下一批字节数 M（0=最后一批）
     *      - reg[2..] = 标签字节流
     *   3. 若 M>0：N=M，回到步骤 2（单批最多 125 寄存器，N 最大 250 需两批）
     *   4. 拼接所有标签字节流 → {@link TagDataParser} 解析
     * </pre>
     */
    private List<TagData> doInventory(String deviceCode, InventoryOptions options) {
        // 1. 计算触发盘点的读超时：盘点耗时 ≈ 盘点时长×天线数，期间设备阻塞不回复
        int readTimeoutMs = computeInventoryReadTimeout(deviceCode, options);

        // 2. 读 0x0190 触发盘点，获取第一批数据总字节数 N（阻塞至盘点完成，超时按盘点配置放宽）
        int n = accessor.readRegister(deviceCode, RfidRegisters.INVENTORY_DATA_LEN, readTimeoutMs);

        // 3. 检查 0x0191 盘点操作状态（协议要求：0=成功，其他值表示出错）。
        //    实测部分设备固件未实现 0x0191（返回 illegal data address），容错视为成功，不阻断盘点主流程。
        int status = 0;
        try {
            status = accessor.readRegister(deviceCode, RfidRegisters.INVENTORY_STATUS);
        } catch (Exception e) {
            // 该设备固件未实现 0x0191（模拟器与部分真实读写器均如此），读取必失败且无害。
            // 每个设备仅首次提示一次，后续盘点静默跳过，避免 DEBUG 级别下每次盘点刷屏。
            if (statusUnsupportedNotified.add(deviceCode)) {
                log.warn("RFID 设备未实现 0x0191 状态寄存器，跳过后续检查 device={}: {}", deviceCode, e.getMessage());
            }
        }
        if (status != 0) {
            log.warn("RFID 盘点操作出错 device={} 状态码=0x{}（0x0191 寄存器）", deviceCode, Integer.toHexString(status));
            return Collections.emptyList();
        }

        if (n <= 0) {
            log.debug("RFID 盘点无标签 device={}", deviceCode);
            return Collections.emptyList();
        }

        // 4-5. 循环读取 0x0200 批次数据（含 0x0201 续批判断）。
        //      协议实测：0x0190 返回第一批字节数（≤250），0x0201 返回下一批字节数，
        //      批次数据连续拼接即完整标签数据区（"连续一块地址"，可远超 250B）。
        ByteArrayOutputStream allData = new ByteArrayOutputStream(Math.min(n + 64, 512));
        int batches = 0;
        while (n > 0 && batches++ < MAX_BATCHES) {
            // 单批最多 125 寄存器（Modbus 协议上限），N 最大 250 → N/2 最大 125
            int qty = Math.max(1, Math.min(n / 2, 125));
            int[] regs = accessor.readRegisters(deviceCode, RfidRegisters.TAG_COUNT_REGISTER, qty);

            // 头寄存器：reg[0]=本批标签个数（多批时仅第一批有效）、reg[1]=下一批字节数 M
            if (qty >= 2) {
                n = regs[1];
                // 标签数据 = 2*qty - 4 字节（跳过本批头寄存器）
                for (int i = 2; i < qty; i++) {
                    allData.write((regs[i] >> 8) & 0xFF);
                    allData.write(regs[i] & 0xFF);
                }
            } else {
                // 兜底：N 异常小（<4）时退出
                n = 0;
            }
        }
        if (batches >= MAX_BATCHES) {
            log.warn("RFID 盘点批次超过 {} 上限，提前结束 device={}", MAX_BATCHES, deviceCode);
        }

        // 6. 解析标签。
        //    注意：0x0200 的"标签个数"只在单批（数据 ≤250B）时代表总数；多批连续数据
        //    （0x0201 续批，实测 6 批共 896B ≈ 56 条记录）时它仅代表第一批的记录数，
        //    若用它截断解析会把后续批次的标签全部丢弃（实测 896B 只解析出 11 个）。
        //    因此：流式解析全部记录 + 按 EPC 去重（清点会重复唤醒同一标签，readCount 递增）。
        byte[] raw = allData.toByteArray();
        List<TagData> parsed = TagDataParser.parse(raw, 0);
        Map<String, TagData> unique = new LinkedHashMap<>();
        for (TagData t : parsed) {
            unique.putIfAbsent(t.getEpcHex(), t);
        }
        List<TagData> tags = new ArrayList<>(unique.values());
        log.info("RFID 盘点完成 device={} 批次={} 原始数据={}B 原始记录={} 去重标签={}",
                deviceCode, batches, raw.length, parsed.size(), tags.size());
        return tags;
    }

    /**
     * 软重启设备：写 0x0086=1 → 轮询等待设备恢复（连接可建 + 0x0088 归零）。
     *
     * <p>实测设备软重启恢复时间约 5~15s（厂家工具盘点前同样依赖此复位）。
     * 采用轮询等待而非固定 {@code sleep(restartWaitMs)}：
     * <ul>
     *   <li>设备恢复快（实测 ~5s）即提前继续，避免拖长不可用窗口；</li>
     *   <li>用 {@code getOrConnect}（复用已有连接）而非 {@code reconnect}（断开重建）——
     *       软重启期间 gate 轮询等其他线程可能已抢建连接，断开重建会二次中断设备通信；</li>
     *   <li>等待期间 Modbus 请求失败/超时属正常现象，静默轮询直至设备就绪。</li>
     * </ul>
     *
     * @return true=重启成功且连接已恢复（操作状态码 0x0088=0）
     */
    private boolean softRestart(String deviceCode) {
        try {
            accessor.writeRegister(deviceCode, RfidRegisters.RESTART_REGISTER, 1);
            log.info("RFID 设备软重启已触发 device={}（0x0086=1），等待恢复…", deviceCode);
            long deadline = System.currentTimeMillis() + restartWaitMs;
            while (System.currentTimeMillis() < deadline) {
                Thread.sleep(Math.min(500, Math.max(100, restartWaitMs / 20)));
                try {
                    // 复用已有连接：软重启期间其他线程可能已重建连接，勿主动断开
                    connectionManager.getOrConnect(deviceCode);
                    // 重启后读操作状态码 0x0088：0=正常，非 0=设备仍处于错误状态
                    int status = accessor.readRegister(deviceCode, RfidRegisters.OPERATION_STATUS);
                    if (status == 0) {
                        log.info("RFID 设备软重启完成 device={} 操作状态码=0x0", deviceCode);
                        return true;
                    }
                    log.debug("RFID 软重启恢复中 device={} 0x0088=0x{}", deviceCode, Integer.toHexString(status));
                } catch (Exception ignored) {
                    // 设备尚未恢复连接/未就绪，继续轮询
                }
            }
            log.warn("RFID 软重启等待超时 device={}（{}ms），放弃本次盘点", deviceCode, restartWaitMs);
            return false;
        } catch (Exception e) {
            log.warn("RFID 软重启异常 device={}: {}", deviceCode, e.getMessage());
            return false;
        }
    }

    /**
     * 计算触发盘点（读 0x0190）的读超时。
     *
     * <p>协议文档：读 0x0190 会阻塞至本次盘点完成才回复，盘点耗时 ≈ 单个天线盘点时长 × 天线数量。
     * 若沿用连接默认读超时（默认 3000ms），天线多或盘点时长调大时会在盘点完成前超时，被误判为断线重连。
     *
     * <p>优先使用本次盘点配置（options）计算；否则回读 0x0002/0x0003 当前值。
     * 配置读取失败时回退默认值，不影响盘点主流程。
     *
     * @return 读超时 ms = max(盘点时长 × 天线数 + 500, 3000)
     */
    private int computeInventoryReadTimeout(String deviceCode, InventoryOptions options) {
        int timeMs = 100;
        int antennaCount = 1;
        try {
            timeMs = options != null && options.inventoryTimeMs != null
                    ? options.inventoryTimeMs
                    : accessor.readRegister(deviceCode, RfidRegisters.ANTENNA_INVENTORY_TIME);
            int mask = options != null && options.antennaMask != null
                    ? options.antennaMask
                    : accessor.readRegister(deviceCode, RfidRegisters.ANTENNA_SELECTION);
            antennaCount = Math.max(1, Integer.bitCount(mask & 0xFFFF));
        } catch (Exception e) {
            log.debug("RFID 盘点超时计算读取配置失败，使用默认值 device={}: {}", deviceCode, e.getMessage());
        }
        return Math.max(timeMs * antennaCount + 3000, 5000);
    }

    /**
     * 盘点配置项。
     */
    public static class InventoryOptions {
        /** 单个天线盘点时长（ms，有效值 ≥50）；null=不修改，使用设备当前值 */
        private Integer inventoryTimeMs;
        /** 盘点天线选择（Bit0-Bit15 对应天线 1-16）；null=不修改 */
        private Integer antennaMask;

        public InventoryOptions() {
        }

        public InventoryOptions(Integer inventoryTimeMs, Integer antennaMask) {
            this.inventoryTimeMs = inventoryTimeMs;
            this.antennaMask = antennaMask;
        }

        public Integer getInventoryTimeMs() {
            return inventoryTimeMs;
        }

        public void setInventoryTimeMs(Integer inventoryTimeMs) {
            this.inventoryTimeMs = inventoryTimeMs;
        }

        public Integer getAntennaMask() {
            return antennaMask;
        }

        public void setAntennaMask(Integer antennaMask) {
            this.antennaMask = antennaMask;
        }
    }
}
