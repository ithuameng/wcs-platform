package com.warehouse.wcs.plc.sim;

import com.github.xingshuangs.iot.protocol.modbus.service.ModbusTcp;
import com.github.xingshuangs.iot.protocol.s7.enums.EPlcType;
import com.github.xingshuangs.iot.protocol.s7.service.S7PLC;
import com.warehouse.wcs.plc.enums.PlcDataType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 端到端冒烟：用「生产驱动栈同款客户端」直连进程内虚拟 PLC 服务器。
 *
 * <p>驱动栈（S7ConnectionManager / ModbusConnectionManager）正是用 iot-communication 的
 * S7PLC / ModbusTcp 连 127.0.0.1，本测试等价于「驱动读虚拟 PLC」的完整链路：
 * 客户端编码请求 → TCP → S7PLCServer/ModbusTcpServer 解码 → 返回字节 → 客户端解码。
 */
class VirtualPlcEndpointTest {

    private static final List<S7PlcSimEndpoint> S7_ENDPOINTS = new ArrayList<>();
    private static final List<ModbusPlcSimEndpoint> MODBUS_ENDPOINTS = new ArrayList<>();

    @AfterAll
    static void tearDown() {
        S7_ENDPOINTS.forEach(S7PlcSimEndpoint::stop);
        MODBUS_ENDPOINTS.forEach(ModbusPlcSimEndpoint::stop);
    }

    private static int freePort() {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("无法获取空闲端口", e);
        }
    }

    // ==================== S7 ====================

    @Test
    void s7ClientRoundTrip_allDataTypes() throws Exception {
        int port = freePort();
        S7PlcSimEndpoint server = new S7PlcSimEndpoint("DEV-S7-T", port);
        server.ensureDbArea(1);
        server.start();
        S7_ENDPOINTS.add(server);

        S7PLC plc = new S7PLC(EPlcType.S1500, "127.0.0.1", port, 0, 1);
        try {
            plc.connect();
            assertThat(plc.checkConnected()).isTrue();

            // BOOL 位读写（DB1.DBX0.0）
            plc.writeBoolean("DB1.DBX0.0", true);
            assertThat(plc.readBoolean("DB1.DBX0.0")).isTrue();
            plc.writeBoolean("DB1.DBX0.0", false);
            assertThat(plc.readBoolean("DB1.DBX0.0")).isFalse();

            // INT / UINT（DB1.DBW2）
            plc.writeInt16("DB1.DBW2", (short) -12345);
            assertThat(plc.readInt16("DB1.DBW2")).isEqualTo((short) -12345);
            plc.writeUInt16("DB1.DBW4", 60000);
            assertThat(plc.readUInt16("DB1.DBW4")).isEqualTo(60000);

            // DINT / REAL（DB1.DBD6）
            plc.writeInt32("DB1.DBD6", 2000000000);
            assertThat(plc.readInt32("DB1.DBD6")).isEqualTo(2000000000);
            plc.writeFloat32("DB1.DBD10", 3.1415926f);
            assertThat(plc.readFloat32("DB1.DBD10")).isEqualTo(3.1415926f);

            // LREAL（DB1.DBD14）
            plc.writeFloat64("DB1.DBD14", 1.2345678901234567d);
            assertThat(plc.readFloat64("DB1.DBD14")).isEqualTo(1.2345678901234567d);

            // STRING（DB1.DBB20）
            plc.writeString("DB1.DBB20", "SIM-OK");
            assertThat(plc.readString("DB1.DBB20")).isEqualTo("SIM-OK");

            // M 区位（M0.0 / M0.1）
            plc.writeBoolean("M0.0", true);
            assertThat(plc.readBoolean("M0.0")).isTrue();
            plc.writeBoolean("M0.1", true);
            assertThat(plc.readBoolean("M0.1")).isTrue();
            assertThat(plc.readBoolean("M0.0")).isTrue();
        } finally {
            plc.close();
        }
    }

    @Test
    void s7SimEndpoint_typedReadWriteDirect() {
        int port = freePort();
        S7PlcSimEndpoint ep = new S7PlcSimEndpoint("DEV-S7-D", port);
        ep.ensureDbArea(1);
        ep.start();
        S7_ENDPOINTS.add(ep);

        ep.write("DB1.DBD0", PlcDataType.REAL, 25.5f);
        assertThat(ep.read("DB1.DBD0", PlcDataType.REAL, null)).isEqualTo(25.5f);

        ep.write("DB1.DBX0.0", PlcDataType.BOOL, true);
        assertThat(ep.read("DB1.DBX0.0", PlcDataType.BOOL, null)).isEqualTo(true);

        ep.write("DB1.DBB10", PlcDataType.STRING, "HELLO");
        assertThat(ep.read("DB1.DBB10", PlcDataType.STRING, 8)).isEqualTo("HELLO");

        // 停止后 isAlive=false（故障注入/断连场景）
        ep.stop();
        assertThat(ep.isAlive()).isFalse();
        ep.start();
        assertThat(ep.isAlive()).isTrue();
    }

    // ==================== Modbus ====================

    @Test
    void modbusClientRoundTrip_coilAndRegisters() throws Exception {
        int port = freePort();
        ModbusPlcSimEndpoint server = new ModbusPlcSimEndpoint("DEV-MB-T", port, "MODBUS_TCP");
        server.start();
        MODBUS_ENDPOINTS.add(server);

        ModbusTcp plc = new ModbusTcp(1, "127.0.0.1", port);
        try {
            plc.connect();

            // 0x 线圈
            plc.writeCoil(0, true);
            assertThat(plc.readCoil(0, 1).get(0)).isTrue();
            plc.writeCoil(0, false);
            assertThat(plc.readCoil(0, 1).get(0)).isFalse();

            // 4x 保持寄存器：INT / DINT / REAL / STRING
            plc.writeInt16(0, (short) -321);
            assertThat(plc.readInt16(0)).isEqualTo((short) -321);

            plc.writeInt32(2, 123456789);
            assertThat(plc.readInt32(2)).isEqualTo(123456789);

            plc.writeFloat32(4, 98.6f);
            assertThat(plc.readFloat32(4)).isEqualTo(98.6f);

            plc.writeString(10, "MB-OK!");
            assertThat(plc.readString(10, 10)).isEqualTo("MB-OK!");

            // 3x 输入寄存器可读
            byte[] in = plc.readInputRegister(0, 2);
            assertThat(in).hasSize(4);
        } finally {
            plc.close();
        }
    }

    @Test
    void modbusSimEndpoint_ioProtocol_discreteInputs() {
        int port = freePort();
        ModbusPlcSimEndpoint ep = new ModbusPlcSimEndpoint("DEV-IO-T", port, "MODBUS_IO");
        ep.start();
        MODBUS_ENDPOINTS.add(ep);

        // 1x 离散输入（MODBUS_IO 8 路光电）：写 → 读 直接验证
        ep.write("1x0", PlcDataType.BOOL, true);
        assertThat(ep.read("1x0", PlcDataType.BOOL, null)).isEqualTo(true);
        ep.write("1x1", PlcDataType.BOOL, false);
        assertThat(ep.read("1x1", PlcDataType.BOOL, null)).isEqualTo(false);

        assertThat(ep.getProtocol()).isEqualTo("MODBUS_IO");
    }
}
