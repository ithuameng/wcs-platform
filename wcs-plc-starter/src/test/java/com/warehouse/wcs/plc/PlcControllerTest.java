package com.warehouse.wcs.plc;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.controller.PlcController;
import com.warehouse.wcs.plc.core.PlcIoRouter;
import com.warehouse.wcs.plc.engine.IoPollEngine;
import com.warehouse.wcs.plc.modbus.IoModuleDriver;
import com.warehouse.wcs.plc.modbus.ModbusConnectionManager;
import com.warehouse.wcs.plc.modbus.ModbusRfidConnectionManager;
import com.warehouse.wcs.plc.s7.S7ConnectionManager;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcDeviceStatsService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import com.warehouse.wcs.plc.service.PlcVariableExcelService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PlcControllerTest {

    private PlcDeviceService deviceService;
    private PlcVariableService variableService;
    private PlcVariableExcelService variableExcelService;
    private PlcDeviceStatsService statsService;
    private S7ConnectionManager connectionManager;
    private ModbusConnectionManager modbusConnectionManager;
    private ModbusRfidConnectionManager rfidConnectionManager;
    private PlcIoRouter ioRouter;
    private IoModuleDriver ioModuleDriver;
    private IoPollEngine ioPollEngine;
    private PlcController controller;

    private PlcDeviceEntity dev(String code, String protocol) {
        PlcDeviceEntity d = new PlcDeviceEntity();
        d.setDeviceCode(code);
        d.setDeviceName(code + "-name");
        d.setProtocol(protocol);
        return d;
    }

    @BeforeEach
    void setUp() {
        deviceService = mock(PlcDeviceService.class);
        variableService = mock(PlcVariableService.class);
        variableExcelService = mock(PlcVariableExcelService.class);
        statsService = mock(PlcDeviceStatsService.class);
        connectionManager = mock(S7ConnectionManager.class);
        modbusConnectionManager = mock(ModbusConnectionManager.class);
        rfidConnectionManager = mock(ModbusRfidConnectionManager.class);
        ioRouter = mock(PlcIoRouter.class);
        ioModuleDriver = mock(IoModuleDriver.class);
        ioPollEngine = mock(IoPollEngine.class);
        controller = new PlcController(deviceService, variableService, variableExcelService,
                statsService, connectionManager, modbusConnectionManager, rfidConnectionManager,
                ioRouter, ioModuleDriver, ioPollEngine);
        when(connectionManager.isConnected(any())).thenReturn(false);
        when(modbusConnectionManager.isConnected(any())).thenReturn(false);
        when(rfidConnectionManager.isConnected(any())).thenReturn(false);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object o) {
        return (Map<String, Object>) o;
    }

    @Test
    @DisplayName("保存设备：返回映射且含 deviceCode")
    void saveDevice_ok() {
        PlcDeviceEntity d = dev("DEV1", "S7");
        when(deviceService.save(any())).thenReturn(d);
        when(deviceService.getByDeviceCode("DEV1")).thenReturn(d);

        Map<String, Object> r = asMap(controller.saveDevice(d));
        assertThat(r.get("success")).isEqualTo(true);
        assertThat(asMap(r.get("data")).get("deviceCode")).isEqualTo("DEV1");
    }

    @Test
    @DisplayName("设备列表：映射全部且带 connected 字段")
    void listDevice_mapsAll() {
        when(deviceService.listAll()).thenReturn(Arrays.asList(dev("DEV1", "S7"), dev("DEV2", "MODBUS_IO")));
        when(deviceService.getByDeviceCode(any())).thenReturn(dev("X", "S7"));

        Map<String, Object> r = asMap(controller.listDevice());
        assertThat(r.get("success")).isEqualTo(true);
        assertThat((List<?>) r.get("data")).hasSize(2);
    }

    @Test
    @DisplayName("删除 MODBUS 设备走 modbusConnectionManager.disconnect")
    void deleteDevice_modbus() {
        when(deviceService.getByDeviceCode("DEV1")).thenReturn(dev("DEV1", "MODBUS_IO"));
        when(deviceService.delete("DEV1")).thenReturn(true);

        Map<String, Object> r = asMap(controller.deleteDevice("DEV1"));
        assertThat(r.get("success")).isEqualTo(true);
        verify(modbusConnectionManager).disconnect("DEV1");
        verify(connectionManager, never()).disconnect(any());
    }

    @Test
    @DisplayName("删除 S7 设备走 connectionManager.disconnect")
    void deleteDevice_s7() {
        when(deviceService.getByDeviceCode("DEV1")).thenReturn(dev("DEV1", "S7"));
        when(deviceService.delete("DEV1")).thenReturn(true);

        controller.deleteDevice("DEV1");
        verify(connectionManager).disconnect("DEV1");
    }

    @Test
    @DisplayName("连接 MODBUS 设备：connect + ioPollEngine.resume")
    void connect_modbus() {
        when(deviceService.getByDeviceCode("DEV1")).thenReturn(dev("DEV1", "MODBUS_IO"));
        Map<String, Object> r = asMap(controller.connect("DEV1"));
        assertThat(r.get("success")).isEqualTo(true);
        verify(modbusConnectionManager).connect("DEV1");
        verify(ioPollEngine).resume("DEV1");
    }

    @Test
    @DisplayName("断开 S7 设备走 connectionManager.disconnect")
    void disconnect_s7() {
        when(deviceService.getByDeviceCode("DEV1")).thenReturn(dev("DEV1", "S7"));
        controller.disconnect("DEV1");
        verify(connectionManager).disconnect("DEV1");
    }

    @Test
    @DisplayName("断开 MODBUS_IO 设备：同时清理 ioModuleDriver 与暂停轮询")
    void disconnect_modbusIo() {
        when(deviceService.getByDeviceCode("DEV1")).thenReturn(dev("DEV1", "MODBUS_IO"));
        controller.disconnect("DEV1");
        verify(modbusConnectionManager).disconnect("DEV1");
        verify(ioModuleDriver).disconnect("DEV1");
        verify(ioPollEngine).pause("DEV1");
    }

    @Test
    @DisplayName("变量列表：按 deviceCode 过滤")
    void listVariable_filter() {
        PlcVariableEntity v1 = new PlcVariableEntity();
        v1.setDeviceCode("DEV1");
        v1.setVarName("a");
        PlcVariableEntity v2 = new PlcVariableEntity();
        v2.setDeviceCode("DEV2");
        v2.setVarName("b");
        when(variableService.listAll()).thenReturn(Arrays.asList(v1, v2));

        Map<String, Object> r = asMap(controller.listVariable("DEV1"));
        assertThat((List<?>) r.get("data")).hasSize(1);
    }

    @Test
    @DisplayName("切换轮询：透传至 variableService.togglePoll")
    void togglePoll_delegates() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", 1L);
        body.put("pollEnable", true);
        PlcVariableEntity v = new PlcVariableEntity();
        v.setId(1L);
        when(variableService.togglePoll(1L, true)).thenReturn(v);

        Map<String, Object> r = asMap(controller.togglePoll(body));
        assertThat(r.get("success")).isEqualTo(true);
        verify(variableService).togglePoll(1L, true);
    }

    @Test
    @DisplayName("删除变量：返回结果")
    void deleteVariable_ok() {
        when(variableService.delete(5L)).thenReturn(true);
        Map<String, Object> r = asMap(controller.deleteVariable(5L));
        assertThat(r.get("success")).isEqualTo(true);
    }

    @Test
    @DisplayName("手动读地址：委托 ioRouter 并返回值")
    void read_delegates() throws Exception {
        when(ioRouter.read(eq("DEV1"), eq("DB1.DBD0"), any(), isNull())).thenReturn(123);
        Map<String, Object> r = asMap(controller.read("DEV1", "DB1.DBD0", "INT", null));
        assertThat(r.get("success")).isEqualTo(true);
        assertThat(r.get("data")).isEqualTo(123);
    }

    @Test
    @DisplayName("手动读地址异常：包装为 success=false")
    void read_exception_fail() throws Exception {
        when(ioRouter.read(any(), any(), any(), any())).thenThrow(new RuntimeException("连不上"));
        Map<String, Object> r = asMap(controller.read("DEV1", "DB1.DBD0", "INT", null));
        assertThat(r.get("success")).isEqualTo(false);
        assertThat((String) r.get("message")).contains("连不上");
    }

    @Test
    @DisplayName("手动写地址：委托 ioRouter")
    void write_delegates() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("deviceCode", "DEV1");
        body.put("address", "DB1.DBD0");
        body.put("type", "INT");
        body.put("value", 10);

        Map<String, Object> r = asMap(controller.write(body));
        assertThat(r.get("success")).isEqualTo(true);
        verify(ioRouter).write(eq("DEV1"), eq("DB1.DBD0"), any(), eq(10));
    }

    @Test
    @DisplayName("按变量名读写：委托 ioRouter.readVar/writeVar")
    void readVar_writeVar_delegates() {
        when(ioRouter.readVar("DEV1", "v1")).thenReturn(true);
        Map<String, Object> r = asMap(controller.readVar("DEV1", "v1"));
        assertThat(r.get("data")).isEqualTo(true);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("deviceCode", "DEV1");
        body.put("varName", "v1");
        body.put("value", 1);
        controller.writeVar(body);
        verify(ioRouter).writeVar("DEV1", "v1", 1);
    }
}
