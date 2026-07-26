package com.warehouse.wcs.plc;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.controller.IoModuleController;
import com.warehouse.wcs.plc.engine.IoPollEngine;
import com.warehouse.wcs.plc.modbus.IoModuleDriver;
import com.warehouse.wcs.plc.modbus.ModbusConnectionManager;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import org.mockito.MockedStatic;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class IoModuleControllerTest {

    private ModbusConnectionManager connectionManager;
    private IoPollEngine pollEngine;
    private IoModuleDriver ioModuleDriver;
    private PlcDeviceService deviceService;
    private IoModuleController controller;

    private PlcDeviceEntity ioDevice(String code) {
        PlcDeviceEntity d = new PlcDeviceEntity();
        d.setDeviceCode(code);
        d.setDeviceName(code + "-name");
        d.setIp("10.0.0.9");
        d.setPort(10001);
        d.setProtocol("MODBUS_IO");
        return d;
    }

    @BeforeEach
    void setUp() {
        connectionManager = mock(ModbusConnectionManager.class);
        pollEngine = mock(IoPollEngine.class);
        ioModuleDriver = mock(IoModuleDriver.class);
        deviceService = mock(PlcDeviceService.class);
        controller = new IoModuleController();
        // 通过反射注入依赖（构造器未暴露）
        setField(controller, "pollEngine", pollEngine);
        setField(controller, "connectionManager", connectionManager);
        setField(controller, "ioModuleDriver", ioModuleDriver);
        setField(controller, "deviceService", deviceService);
    }

    private void setField(Object target, String name, Object value) {
        try {
            java.lang.reflect.Field f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object o) {
        return (Map<String, Object>) o;
    }

    @Test
    @DisplayName("设备列表：仅返回 MODBUS_IO 设备")
    void devices_filtersModbusIo() {
        when(deviceService.listAll()).thenReturn(Arrays.asList(ioDevice("IO1"), ioDevice("IO2")));
        // 混入一个 S7 设备，应被过滤
        PlcDeviceEntity s7 = ioDevice("S7DEV");
        s7.setProtocol("S7");
        when(deviceService.listAll()).thenReturn(Arrays.asList(ioDevice("IO1"), s7));
        when(ioModuleDriver.getStationMapping("IO1")).thenReturn(Arrays.asList("CH-01", "CH-02"));

        Map<String, Object> r = asMap(controller.listDevices());
        assertThat(r.get("success")).isEqualTo(true);
        assertThat((List<?>) r.get("data")).hasSize(1);
    }

    @Test
    @DisplayName("保存工位映射：deviceCode 为空 -> 失败")
    void stationsSave_emptyDeviceCode_fail() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("deviceCode", "");
        body.put("stations", Arrays.asList("A", "B", "C", "D", "E", "F", "G", "H"));
        Map<String, Object> r = asMap(controller.saveStations(body));
        assertThat(r.get("success")).isEqualTo(false);
        assertThat((String) r.get("message")).contains("deviceCode");
    }

    @Test
    @DisplayName("保存工位映射：数量不为 8 -> 失败")
    void stationsSave_not8_fail() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("deviceCode", "IO1");
        body.put("stations", Arrays.asList("A", "B", "C"));
        Map<String, Object> r = asMap(controller.saveStations(body));
        assertThat(r.get("success")).isEqualTo(false);
        assertThat((String) r.get("message")).contains("8");
    }

    @Test
    @DisplayName("保存工位映射：合法 8 通道 -> 成功并调用驱动")
    void stationsSave_valid_success() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("deviceCode", "IO1");
        body.put("stations", Arrays.asList("A", "B", "C", "D", "E", "F", "G", "H"));
        Map<String, Object> r = asMap(controller.saveStations(body));
        assertThat(r.get("success")).isEqualTo(true);
        verify(ioModuleDriver).updateStationMapping(eq("IO1"), anyList());
    }

    @Test
    @DisplayName("工位映射缺省：无设备时返回 8 路默认标签")
    void stations_default() {
        when(pollEngine.getFirstDeviceCode()).thenReturn(null);
        when(deviceService.listAll()).thenReturn(Collections.emptyList());

        Map<String, Object> r = asMap(controller.getDefaultStations(null));
        assertThat(r.get("success")).isEqualTo(true);
        Map<String, Object> data = asMap(r.get("data"));
        assertThat((List<?>) data.get("stations")).hasSize(8);
        assertThat(data.get("deviceCode")).isNull();
    }

    @Test
    @DisplayName("引擎状态：无 MODBUS_IO 设备 -> 失败提示")
    void engine_noDevice_fail() {
        when(pollEngine.getFirstDeviceCode()).thenReturn(null);
        when(deviceService.listAll()).thenReturn(Collections.emptyList());

        Map<String, Object> r = asMap(controller.engineStatus(null));
        assertThat(r.get("success")).isEqualTo(false);
        assertThat((String) r.get("message")).contains("无 MODBUS_IO");
    }

    @Test
    @DisplayName("连通性测试：调用 ModbusConnectionManager.testConnect 并返回可达性")
    void ping_staticMock() {
        try (MockedStatic<ModbusConnectionManager> ms = mockStatic(ModbusConnectionManager.class)) {
            ms.when(() -> ModbusConnectionManager.testConnect(anyString(), anyInt(), anyInt()))
                    .thenReturn(true);
            Map<String, Object> r = asMap(controller.ping("10.0.0.9", 10001, 1));
            assertThat(r.get("success")).isEqualTo(true);
            Map<String, Object> data = asMap(r.get("data"));
            assertThat(data.get("reachable")).isEqualTo(true);
        }
    }
}
