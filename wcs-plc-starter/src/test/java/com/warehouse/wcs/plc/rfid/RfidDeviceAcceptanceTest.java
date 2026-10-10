package com.warehouse.wcs.plc.rfid;

import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcp;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.modbus.ModbusRfidConnectionManager;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * RFID 读写器真机验收测试 —— 逐项对照 docs/modbus模式开发指南.docx。
 *
 * <p>不启动 Spring 容器，直接复用生产同款 {@link ModbusTcp}（iot-communication 标准 Modbus TCP / MBAP 头）
 * 与 {@link TagDataParser}，跑一遍：连接 → 设备地址 → 天线状态 → 操作状态码 →
 * 配置写读回 → 触发盘点 → 数据区解析 → 标签结构校验 → 可选永久保存。
 * 每项输出 PASS / WARN / FAIL，最后汇总；有 FAIL 则测试失败。
 *
 * <p>用法（不传 ip 自动跳过，不影响日常构建）：
 * <pre>
 *   mvn -pl wcs-plc-starter test -Dtest=RfidDeviceAcceptanceTest ^
 *       -Dplc.accept.ip=192.168.1.100 -Dplc.accept.port=8080 -Dplc.accept.unitId=2
 * </pre>
 * IDE 里在 Run Configuration 的 VM options 传同样参数即可。
 *
 * <p>可调参数：
 * <ul>
 *   <li>{@code plc.accept.ip}            设备 IP（必传，否则跳过）</li>
 *   <li>{@code plc.accept.port}          端口，默认 8080</li>
 *   <li>{@code plc.accept.unitId}        设备地址，默认 2 (0x02)</li>
 *   <li>{@code plc.accept.inventoryTime} 单个天线盘点时长 ms，默认 500</li>
 *   <li>{@code plc.accept.antennaMask}   盘点天线选择，默认 1（天线1）</li>
 *   <li>{@code plc.accept.persist}       true 时执行 0x018E 永久保存</li>
 * </ul>
 *
 * <p>现场注意：天线范围内放置测试标签，否则 0x0190 返回 N=0（视为正常但提示告警）。
 */
class RfidDeviceAcceptanceTest {

    private static final String PROP_IP = "plc.accept.ip";
    private static final String PROP_PORT = "plc.accept.port";
    private static final String PROP_UNIT_ID = "plc.accept.unitId";
    private static final String PROP_INVENTORY_TIME = "plc.accept.inventoryTime";
    private static final String PROP_ANTENNA_MASK = "plc.accept.antennaMask";
    private static final String PROP_PERSIST = "plc.accept.persist";

    private final List<String> failures = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();

    @Test
    void acceptRealDevice() {
        String ip = System.getProperty(PROP_IP);
        assumeTrue(ip != null && !ip.isBlank(),
                "未提供 -D" + PROP_IP + "=设备IP，跳过真机验收");
        int port = Integer.getInteger(PROP_PORT, 8080);
        int unitId = Integer.getInteger(PROP_UNIT_ID, 0x02);
        int inventoryTime = Integer.getInteger(PROP_INVENTORY_TIME, 500);
        int antennaMask = Integer.getInteger(PROP_ANTENNA_MASK, 0x0001);

        System.out.println("============================================================");
        System.out.println("RFID 读写器真机验收  目标=" + ip + ":" + port
                + "  unitId=0x" + Integer.toHexString(unitId));
        System.out.println("对照文档: docs/modbus模式开发指南.docx");
        System.out.println("============================================================");

        // 读超时放大：读 0x0190 需等待「盘点时长×天线数」后才返回
        ModbusTcp client = new ModbusTcp(unitId, ip, port);
        client.setConnectTimeout(3000);
        client.setReceiveTimeout(10_000);
        try {
            client.connect();
            printResult("连接", "PASS", "TCP 已连接 " + ip + ":" + port);

            checkDeviceAddress(client, unitId);
            checkAntennaPortStatus(client);
            checkOperationStatus(client);
            checkConfigWriteBack(client, RfidRegisters.ANTENNA_INVENTORY_TIME, inventoryTime, "单个天线盘点时长(0x0002)");
            checkConfigWriteBack(client, RfidRegisters.ANTENNA_SELECTION, antennaMask, "盘点天线选择(0x0003)");

            int n = triggerInventory(client);
            checkInventoryStatus(client);
            if (n > 0) {
                readAndParseTags(client, n);
            } else {
                warning("0x0190 返回 N=0：本次无标签（确认天线范围内放置了测试标签）");
            }

            if (Boolean.getBoolean(PROP_PERSIST)) {
                persistConfig(client);
            }
        } catch (Exception e) {
            fail("通信失败: " + e.getMessage()
                    + "（排查：IP/端口/网段/防火墙/设备供电/unitId 是否与设备地址一致）");
        } finally {
            client.close();
        }

        System.out.println("------------------------------------------------------------");
        System.out.println("验收结果: " + (failures.isEmpty() ? "PASS" : "FAIL"));
        if (!warnings.isEmpty()) {
            System.out.println("-- 告警（不影响通过，建议确认）--");
            warnings.forEach(w -> System.out.println("  [WARN] " + w));
        }
        if (!failures.isEmpty()) {
            System.out.println("-- 失败项 --");
            failures.forEach(f -> System.out.println("  [FAIL] " + f));
        }
        if (!failures.isEmpty()) {
            throw new AssertionError("真机验收 " + failures.size() + " 项失败，详见上方输出");
        }
    }

    // ==================== 验收项 ====================

    /** 0x0000 设备地址：应与配置的 unitId 一致（默认 0x02） */
    private void checkDeviceAddress(ModbusTcp client, int unitId) {
        int v = readU16(client, RfidRegisters.DEVICE_ADDRESS);
        if (v == unitId) {
            printResult("设备地址(0x0000)", "PASS",
                    "读=" + hex(v) + " 与 unitId=" + unitId + " 一致");
        } else {
            warning("设备地址(0x0000)=" + hex(v) + " 与配置 unitId=" + unitId
                    + " 不一致（按设备端实际值改 t_plc_device.modbus_unit_id）");
        }
    }

    /** 0x0084 天线端口状态：bit=1 表示该天线在位 */
    private void checkAntennaPortStatus(ModbusTcp client) {
        int v = readU16(client, RfidRegisters.ANTENNA_PORT_STATUS);
        if (v == 0) {
            warning("天线端口状态(0x0084)=0：未检测到天线接入，请接好天线再盘点");
        } else {
            printResult("天线端口状态(0x0084)", "PASS", "在位天线 bitmask=" + hex(v));
        }
    }

    /** 0x0088 操作状态码：0=成功 */
    private void checkOperationStatus(ModbusTcp client) {
        int v = readU16(client, RfidRegisters.OPERATION_STATUS);
        if (v == 0) {
            printResult("操作状态码(0x0088)", "PASS", "0=成功");
        } else {
            fail("操作状态码(0x0088)=" + v + " 非 0，请对照厂商错误码表确认原因");
        }
    }

    /** 配置寄存器写→读回一致 */
    private void checkConfigWriteBack(ModbusTcp client, int addr, int expect, String name) {
        client.writeUInt16(client.getUnitId(), addr, expect);
        int v = readU16(client, addr);
        if (v == expect) {
            printResult("配置写读回 " + name, "PASS", "写=" + expect + " 读=" + v);
        } else {
            fail("配置写读回 " + name + " 不一致：写=" + expect + " 读=" + v);
        }
    }

    /** 读 0x0190 触发盘点，返回数据总字节数 N */
    private int triggerInventory(ModbusTcp client) {
        int n = readU16(client, RfidRegisters.INVENTORY_DATA_LEN);
        printResult("触发盘点(0x0190)", "PASS", "N=" + n + "（>0 有标签 / 0 无标签）");
        return n;
    }

    /** 0x0191 盘点状态：0=成功。设备不支持该寄存器则仅告警（主流程 RfidInventoryService 已容错该情况） */
    private void checkInventoryStatus(ModbusTcp client) {
        try {
            int v = readU16(client, RfidRegisters.INVENTORY_STATUS);
            if (v == 0) {
                printResult("盘点状态(0x0191)", "PASS", "0=成功");
            } else {
                fail("盘点状态(0x0191)=" + v + " 非 0，盘点可能失败");
            }
        } catch (Exception e) {
            warning("盘点状态(0x0191) 读取失败: " + e.getMessage()
                    + "（设备无此寄存器可忽略，主流程已容错）");
        }
    }

    /**
     * 主流程盘点链路验收：与生产完全一致地构造
     * {@link ModbusRfidConnectionManager} → {@link RfidRegisterAccessor} → {@link RfidInventoryService}，
     * 走完整 {@link RfidInventoryService#inventory} 流程（写配置 → 读 0x0190 触发 → 0x0191 容错 → 0x0200 分批读 → 解析）。
     * 该用例直接验证本次修复（设备无 0x0191 寄存器时盘点不再失败）。
     */
    @Test
    void acceptRealDevice_mainFlowInventory() {
        String ip = System.getProperty(PROP_IP);
        assumeTrue(ip != null && !ip.isBlank(),
                "未提供 -D" + PROP_IP + "=设备IP，跳过真机验收");
        int port = Integer.getInteger(PROP_PORT, 8080);
        int unitId = Integer.getInteger(PROP_UNIT_ID, 0x02);
        int inventoryTime = Integer.getInteger(PROP_INVENTORY_TIME, 500);
        int antennaMask = Integer.getInteger(PROP_ANTENNA_MASK, 0x0001);

        System.out.println("============================================================");
        System.out.println("RFID 主流程盘点链路（生产同款代码）  目标=" + ip + ":" + port
                + "  unitId=0x" + Integer.toHexString(unitId));
        System.out.println("============================================================");

        PlcDeviceEntity device = new PlcDeviceEntity();
        device.setDeviceCode("RFID-ACCEPT");
        device.setDeviceName("真机验收设备");
        device.setIp(ip);
        device.setPort(port);
        device.setProtocol("RFID_MODBUS");
        device.setModbusUnitId(unitId);
        device.setConnectTimeout(3000);
        device.setReceiveTimeout(5000);
        device.setEnabled(true);

        PlcDeviceService service = mock(PlcDeviceService.class);
        when(service.getByDeviceCode("RFID-ACCEPT")).thenReturn(device);

        ModbusRfidConnectionManager cm = new ModbusRfidConnectionManager(service);
        RfidInventoryService inventoryService =
                new RfidInventoryService(new RfidRegisterAccessor(cm), cm);
        try {
            List<TagData> tags = inventoryService.inventory("RFID-ACCEPT",
                    new RfidInventoryService.InventoryOptions(inventoryTime, antennaMask));
            if (tags.isEmpty()) {
                warning("主流程盘点无标签（确认天线范围内放置了测试标签）");
                return;
            }
            printResult("主流程盘点(0x0190→0x0200)", "PASS", "解析出标签=" + tags.size());
            for (int i = 0; i < tags.size(); i++) {
                TagData t = tags.get(i);
                System.out.println("    #" + (i + 1) + " EPC=" + t.getEpcHex()
                        + " 天线=" + t.getAntennaId() + " RSSI=" + t.getRssi()
                        + "dBm 频率=" + t.getFrequencyHex() + " 读次数=" + t.getReadCount());
            }
        } catch (Exception e) {
            fail("主流程盘点失败: " + e.getMessage());
        }
        if (!failures.isEmpty()) {
            throw new AssertionError("主流程盘点失败: " + String.join("; ", failures));
        }
    }

    /** 读 0x0200 数据区并用 TagDataParser 解析（对照文档标签字节流格式） */
    private void readAndParseTags(ModbusTcp client, int n) {
        int qty = Math.max(1, Math.min(n / 2, 125));
        if (n / 2 > 125) {
            warning("N=" + n + " 超过单批上限(125 寄存器)，本脚本仅验证首批，完整流程由 RfidInventoryService 分批处理");
        }
        int[] regs = readU16s(client, RfidRegisters.TAG_COUNT_REGISTER, qty);
        if (qty < 2) {
            warning("数据区不足 2 寄存器(N=" + n + ")，无法取头信息");
            return;
        }
        int tagCount = regs[0];
        int nextBatch = regs[1];
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        for (int i = 2; i < qty; i++) {
            raw.write((regs[i] >> 8) & 0xFF);
            raw.write(regs[i] & 0xFF);
        }
        List<TagData> tags = TagDataParser.parse(raw.toByteArray(), tagCount);
        printResult("数据区(0x0200)", "PASS",
                "标签个数=" + tagCount + " 下一批字节数=" + nextBatch
                        + " 解析出标签=" + tags.size());

        for (int i = 0; i < tags.size(); i++) {
            TagData t = tags.get(i);
            System.out.println("    #" + (i + 1) + " EPC=" + t.getEpcHex()
                    + " 天线=" + t.getAntennaId() + " RSSI=" + t.getRssi()
                    + "dBm 频率=" + t.getFrequencyHex() + " 读次数=" + t.getReadCount());
        }
        for (TagData t : tags) {
            int len = t.getEpc().length;
            if (len < 4 || len > 32) {
                fail("标签 EPC 长度异常: len=" + len + " EPC=" + t.getEpcHex()
                        + "（文档示例为 12 字节，超出 4~32 合理范围说明解析可能错位）");
                break;
            }
        }
    }

    /** 0x018E 永久保存（仅在 -Dplc.accept.persist=true 时执行） */
    private void persistConfig(ModbusTcp client) {
        client.writeUInt16(client.getUnitId(), RfidRegisters.SAVE_CONFIG, 1);
        printResult("永久保存(0x018E)", "PASS", "已写 1，配置将掉电保存");
    }

    // ==================== 寄存器访问辅助 ====================

    /** 读单个保持寄存器（0x03），返回 0~0xFFFF */
    private static int readU16(ModbusTcp client, int addr) {
        byte[] d = client.readHoldRegister(client.getUnitId(), addr, 1);
        return ((d[0] & 0xFF) << 8) | (d[1] & 0xFF);
    }

    /** 读连续保持寄存器（0x03），返回 0~0xFFFF 数组 */
    private static int[] readU16s(ModbusTcp client, int addr, int count) {
        byte[] d = client.readHoldRegister(client.getUnitId(), addr, count);
        int[] out = new int[count];
        for (int i = 0; i < count; i++) {
            out[i] = ((d[i * 2] & 0xFF) << 8) | (d[i * 2 + 1] & 0xFF);
        }
        return out;
    }

    // ==================== 输出 ====================

    private void printResult(String name, String status, String detail) {
        System.out.println("[" + status + "] " + name + " - " + detail);
    }

    private void fail(String msg) {
        failures.add(msg);
        System.out.println("[FAIL] " + msg);
    }

    private void warning(String msg) {
        warnings.add(msg);
        System.out.println("[WARN] " + msg);
    }

    private static String hex(int v) {
        return "0x" + String.format("%04X", v & 0xFFFF);
    }
}
