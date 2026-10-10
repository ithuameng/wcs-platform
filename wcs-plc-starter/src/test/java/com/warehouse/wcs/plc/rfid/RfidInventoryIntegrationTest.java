package com.warehouse.wcs.plc.rfid;

import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcp;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.modbus.ModbusRfidConnectionManager;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.sim.ModbusRfidSimEndpoint;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * RFID 盘点流程集成测试（Phase 4.3）。
 *
 * <p>链路与生产完全一致：进程内 {@link ModbusRfidSimEndpoint} 仿真读写器 ←
 * {@link ModbusRfidConnectionManager}（Mock 设备服务提供连接参数）←
 * {@link RfidRegisterAccessor} ← {@link RfidInventoryService} 完整盘点编排。
 * 覆盖验收标准：启动仿真端点 → 写天线配置 → 触发盘点 → 读取解析标签。
 */
class RfidInventoryIntegrationTest {

    private static final List<ModbusRfidSimEndpoint> ENDPOINTS = new ArrayList<>();
    private static final String DEVICE_CODE = "DEV-RFID-E2E";

    @AfterAll
    static void tearDown() {
        ENDPOINTS.forEach(ModbusRfidSimEndpoint::stop);
    }

    private static int freePort() {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("无法获取空闲端口", e);
        }
    }

    private static PlcDeviceService mockDeviceService(int port) {
        PlcDeviceEntity device = new PlcDeviceEntity();
        device.setDeviceCode(DEVICE_CODE);
        device.setDeviceName("RFID 仿真读写器");
        device.setIp("127.0.0.1");
        device.setPort(port);
        device.setProtocol("RFID_MODBUS");
        device.setModbusUnitId(0x02);
        device.setConnectTimeout(3000);
        device.setReceiveTimeout(3000);
        device.setEnabled(true);

        PlcDeviceService service = mock(PlcDeviceService.class);
        when(service.getByDeviceCode(DEVICE_CODE)).thenReturn(device);
        return service;
    }

    private static RfidInventoryService buildStack(int port) {
        ModbusRfidSimEndpoint sim = new ModbusRfidSimEndpoint(DEVICE_CODE, port);
        sim.start();
        assertThat(sim.isAlive()).as("仿真端点应成功启动").isTrue();
        ENDPOINTS.add(sim);

        ModbusRfidConnectionManager cm = new ModbusRfidConnectionManager(mockDeviceService(port));
        RfidRegisterAccessor accessor = new RfidRegisterAccessor(cm);
        return new RfidInventoryService(accessor, cm);
    }

    /** 读单个保持寄存器（0x03） */
    private static int readU16(ModbusTcp client, int addr) {
        byte[] d = client.readHoldRegister(client.getUnitId(), addr, 1);
        return ((d[0] & 0xFF) << 8) | (d[1] & 0xFF);
    }

    /** 读连续保持寄存器（0x03） */
    private static int[] readU16s(ModbusTcp client, int addr, int count) {
        byte[] d = client.readHoldRegister(client.getUnitId(), addr, count);
        int[] out = new int[count];
        for (int i = 0; i < count; i++) {
            out[i] = ((d[i * 2] & 0xFF) << 8) | (d[i * 2 + 1] & 0xFF);
        }
        return out;
    }

    // ==================== 盘点主链路 ====================

    @Test
    void inventory_triggerAndParseTags_structureValid() {
        RfidInventoryService inventoryService = buildStack(freePort());

        List<TagData> tags = inventoryService.inventory(
                DEVICE_CODE, new RfidInventoryService.InventoryOptions(500, 0x0003));

        assertThat(tags).isNotEmpty();
        assertThat(tags.size()).isBetween(1, 5);
        for (TagData t : tags) {
            assertThat(t.getEpc()).hasSize(12);
            assertThat(t.getEpcHex()).hasSize(24);
            assertThat(t.getAntennaId()).isBetween(1, 16);
            assertThat(t.getRssi()).isBetween(-128, 127);
            assertThat(t.getReadCount()).isGreaterThan(0);
            assertThat(t.getBankData()).isEmpty();
        }
    }

    @Test
    void inventory_repeatedCalls_alwaysParses() {
        RfidInventoryService inventoryService = buildStack(freePort());

        for (int i = 0; i < 3; i++) {
            List<TagData> tags = inventoryService.inventory(DEVICE_CODE);
            assertThat(tags.size()).isBetween(1, 5);
            for (TagData t : tags) {
                assertThat(t.getEpc()).hasSize(12);
            }
        }
    }

    // ==================== 写配置生效 ====================

    @Test
    void inventory_writesAntennaConfig_echoBack() throws IOException {
        int port = freePort();
        RfidInventoryService inventoryService = buildStack(port);

        inventoryService.inventory(DEVICE_CODE, new RfidInventoryService.InventoryOptions(500, 0x0003));

        ModbusTcp client = new ModbusTcp(0x02, "127.0.0.1", port);
        client.connect();
        try {
            assertThat(readU16(client, RfidRegisters.ANTENNA_INVENTORY_TIME)).isEqualTo(500);
            assertThat(readU16(client, RfidRegisters.ANTENNA_SELECTION)).isEqualTo(0x0003);
        } finally {
            client.close();
        }
    }

    // ==================== 客户端级 03/06/16 功能码回环 ====================

    @Test
    void clientRoundTrip_writeAndReadRegisters() throws IOException {
        int port = freePort();
        buildStack(port);

        ModbusTcp client = new ModbusTcp(0x02, "127.0.0.1", port);
        client.connect();
        try {
            // 03 读：初始寄存器可读（帧层 unitId 独立，0x0000 寄存器默认值为 0）
            assertThat(readU16(client, RfidRegisters.DEVICE_ADDRESS)).isEqualTo(0);

            // 06 写单寄存器 → 读回
            client.writeUInt16(client.getUnitId(), RfidRegisters.ANTENNA_INVENTORY_TIME, 500);
            assertThat(readU16(client, RfidRegisters.ANTENNA_INVENTORY_TIME)).isEqualTo(500);

            // 16 写多寄存器 → 读回
            client.writeHoldRegister(client.getUnitId(), 0x0100, List.of(1, 2, 3));
            assertThat(readU16s(client, 0x0100, 3)).containsExactly(1, 2, 3);

            // 0x0190 盘点触发返回 N>0
            int n = readU16(client, RfidRegisters.INVENTORY_DATA_LEN);
            assertThat(n).isGreaterThan(0);
        } finally {
            client.close();
        }
    }

    // ==================== 连接失败兜底 ====================

    @Test
    void inventory_deviceNotFound_throws() {
        PlcDeviceService empty = mock(PlcDeviceService.class);
        ModbusRfidConnectionManager cm = new ModbusRfidConnectionManager(empty);
        RfidInventoryService inventoryService = new RfidInventoryService(new RfidRegisterAccessor(cm), cm);

        assertThat(org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> inventoryService.inventory("NO-SUCH-DEVICE"))).hasMessageContaining("PLC 设备不存在");
    }
}
