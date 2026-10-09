package com.warehouse.wcs.plc.rfid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.util.Collections;
import java.util.List;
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
    private final ConcurrentHashMap<String, Object> deviceLocks = new ConcurrentHashMap<>();

    public RfidInventoryService(RfidRegisterAccessor accessor) {
        this.accessor = accessor;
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
            // 1. 写配置（可选）
            if (options != null) {
                if (options.inventoryTimeMs != null) {
                    accessor.writeRegister(deviceCode, RfidRegisters.ANTENNA_INVENTORY_TIME, options.inventoryTimeMs);
                }
                if (options.antennaMask != null) {
                    accessor.writeRegister(deviceCode, RfidRegisters.ANTENNA_SELECTION, options.antennaMask);
                }
            }

            // 2. 计算触发盘点的读超时：盘点耗时 ≈ 盘点时长×天线数，期间设备阻塞不回复
            int readTimeoutMs = computeInventoryReadTimeout(deviceCode, options);

            // 3. 读 0x0190 触发盘点，获取第一批数据总字节数 N（阻塞至盘点完成，超时按盘点配置放宽）
            int n = accessor.readRegister(deviceCode, RfidRegisters.INVENTORY_DATA_LEN, readTimeoutMs);

            // 4. 检查 0x0191 盘点操作状态（协议要求：0=成功，其他值表示出错）
            int status = accessor.readRegister(deviceCode, RfidRegisters.INVENTORY_STATUS);
            if (status != 0) {
                log.warn("RFID 盘点操作出错 device={} 状态码=0x{}（0x0191 寄存器）", deviceCode, Integer.toHexString(status));
                return Collections.emptyList();
            }

            if (n <= 0) {
                log.debug("RFID 盘点无标签 device={}", deviceCode);
                return Collections.emptyList();
            }

            // 5-6. 循环读取 0x0200 批次数据（含 0x0201 续批判断）
            ByteArrayOutputStream allData = new ByteArrayOutputStream(Math.min(n + 64, 512));
            int tagCount = -1;
            int batches = 0;
            while (n > 0 && batches++ < MAX_BATCHES) {
                // 单批最多 125 寄存器（Modbus 协议上限），N 最大 250 → N/2 最大 125
                int qty = Math.max(1, Math.min(n / 2, 125));
                int[] regs = accessor.readRegisters(deviceCode, RfidRegisters.TAG_COUNT_REGISTER, qty);

                // 头寄存器：reg[0]=标签个数（第一批有效）、reg[1]=下一批字节数 M
                if (qty >= 2) {
                    if (tagCount < 0) {
                        tagCount = regs[0];
                    }
                    n = regs[1];
                    // 标签数据 = 2*qty - 4 字节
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

            // 7. 解析标签
            byte[] raw = allData.toByteArray();
            List<TagData> tags = TagDataParser.parse(raw, tagCount);
            log.info("RFID 盘点完成 device={} 批次={} 原始数据={}B 标签={}",
                    deviceCode, batches, raw.length, tags.size());
            return tags;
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
        return Math.max(timeMs * antennaCount + 500, 3000);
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
