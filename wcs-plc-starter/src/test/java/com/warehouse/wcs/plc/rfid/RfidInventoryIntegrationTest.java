package com.warehouse.wcs.plc.rfid;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.modbus.ModbusRfidConnectionManager;
import com.warehouse.wcs.plc.modbus.ModbusTcpClient;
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
        return new RfidInventoryService(accessor);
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

        ModbusTcpClient client = new ModbusTcpClient(0x02, "127.0.0.1", port);
        client.connect();
        try {
            int[] time = client.readRegisters(RfidRegisters.ANTENNA_INVENTORY_TIME, 1);
            int[] mask = client.readRegisters(RfidRegisters.ANTENNA_SELECTION, 1);
            assertThat(time[0]).isEqualTo(500);
            assertThat(mask[0]).isEqualTo(0x0003);
        } finally {
            client.close();
        }
    }

    // ==================== 客户端级 03/06/16 功能码回环 ====================

    @Test
    void clientRoundTrip_writeAndReadRegisters() throws IOException {
        int port = freePort();
        buildStack(port);

        ModbusTcpClient client = new ModbusTcpClient(0x02, "127.0.0.1", port);
        client.connect();
        try {
            // 03 读：初始寄存器可读（帧层 unitId 独立，0x0000 寄存器默认值为 0）
            assertThat(client.readRegisters(RfidRegisters.DEVICE_ADDRESS, 1)).hasSize(1);

            // 06 写单寄存器 → 读回
            client.writeSingleRegister(RfidRegisters.ANTENNA_INVENTORY_TIME, 500);
            assertThat(client.readRegisters(RfidRegisters.ANTENNA_INVENTORY_TIME, 1)[0]).isEqualTo(500);

            // 16 写多寄存器 → 读回
            client.writeMultipleRegisters(0x0100, new int[]{1, 2, 3});
            assertThat(client.readRegisters(0x0100, 3)).containsExactly(1, 2, 3);

            // 0x0190 盘点触发返回 N>0
            int n = client.readRegisters(RfidRegisters.INVENTORY_DATA_LEN, 1)[0];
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
        RfidInventoryService inventoryService = new RfidInventoryService(new RfidRegisterAccessor(cm));

        assertThat(org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> inventoryService.inventory("NO-SUCH-DEVICE"))).hasMessageContaining("PLC 设备不存在");
    }
}
