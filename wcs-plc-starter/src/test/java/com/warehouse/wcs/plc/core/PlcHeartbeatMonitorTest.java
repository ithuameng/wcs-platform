package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.modbus.ModbusConnectionManager;
import com.warehouse.wcs.plc.s7.S7ConnectionManager;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 应用层心跳单测（P4-1）。
 *
 * <p>补的是轮询的空缺：没有 pollEnable 变量的设备，离线判定永远不触发。
 * 心跳只探"无人轮询 + 静默超时"的设备，避免和 PlcPollEngine 重复劳动。
 */
class PlcHeartbeatMonitorTest {

    private static final String DEV = "gw-01";

    private PlcDeviceService deviceService;
    private PlcVariableService variableService;
    private PlcIoRouter ioRouter;
    private DeviceOfflineDetector detector;
    private ModbusConnectionManager modbus;
    private S7ConnectionManager s7;
    private com.warehouse.wcs.plc.opcua.OpcUaConnectionManager opcUa;

    @BeforeEach
    void setUp() {
        deviceService = mock(PlcDeviceService.class);
        variableService = mock(PlcVariableService.class);
        ioRouter = mock(PlcIoRouter.class);
        detector = mock(DeviceOfflineDetector.class);
        modbus = mock(ModbusConnectionManager.class);
        s7 = mock(S7ConnectionManager.class);
        opcUa = mock(com.warehouse.wcs.plc.opcua.OpcUaConnectionManager.class);

        when(deviceService.listAll()).thenReturn(Collections.singletonList(device(DEV, true, "MODBUS_TCP")));
        when(variableService.listPollEnabled()).thenReturn(Collections.emptyList());
        when(variableService.getByDeviceCode(anyString())).thenReturn(Collections.emptyList());
    }

    private PlcDeviceEntity device(String code, boolean enabled, String protocol) {
        PlcDeviceEntity d = new PlcDeviceEntity();
        d.setDeviceCode(code);
        d.setEnabled(enabled);
        d.setProtocol(protocol);
        return d;
    }

    private PlcVariableEntity var(String code, String name, String readWrite, String dataType) {
        PlcVariableEntity v = new PlcVariableEntity();
        v.setDeviceCode(code);
        v.setVarName(name);
        v.setVarAddress("4x100");
        v.setReadWrite(readWrite);
        v.setDataType(dataType);
        return v;
    }

    private PlcHeartbeatMonitor monitor(boolean enabled) {
        return new PlcHeartbeatMonitor(deviceService, variableService, ioRouter, detector,
                modbus, s7, opcUa, PlcReliabilityConfig.defaults(), enabled);
    }

    @Test
    @DisplayName("全局开关关闭：不探测任何设备")
    void disabledMonitorDoesNothing() {
        monitor(false).probe();

        verify(ioRouter, never()).read(anyString(), anyString(), any(), any());
        verify(detector, never()).onHeartbeat(anyString(), anyBoolean(), nullable(String.class));
    }

    @Test
    @DisplayName("已被轮询覆盖的设备跳过：由 PlcPollEngine 负责在线判定")
    void skipsPolledDevice() {
        when(variableService.listPollEnabled()).thenReturn(Collections.singletonList(
                var(DEV, "polled", "READ", "INT")));

        monitor(true).probe();

        verify(ioRouter, never()).read(anyString(), anyString(), any(), any());
        verify(detector, never()).onHeartbeat(anyString(), anyBoolean(), nullable(String.class));
    }

    @Test
    @DisplayName("近期通信成功过（静默未超时）：不探测，省报文")
    void skipsRecentlyCommunicatedDevice() {
        when(detector.getLastSuccessAt(DEV)).thenReturn(System.currentTimeMillis());

        monitor(true).probe();

        verify(ioRouter, never()).read(anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("静默超时且无可读变量：退化为连接状态判定，已连接即视为在线")
    void fallsBackToConnectionState() {
        when(detector.getLastSuccessAt(DEV)).thenReturn(null);
        when(modbus.isConnected(DEV)).thenReturn(true);

        monitor(true).probe();

        verify(detector).onHeartbeat(DEV, true, null);
    }

    @Test
    @DisplayName("静默超时且无可读变量、连接未建立：判失败并说明原因")
    void failsWhenNotConnected() {
        when(detector.getLastSuccessAt(DEV)).thenReturn(null);
        when(modbus.isConnected(DEV)).thenReturn(false);

        monitor(true).probe();

        verify(detector).onHeartbeat(eq(DEV), eq(false),
                org.mockito.ArgumentMatchers.contains("无可用心跳变量"));
    }

    @Test
    @DisplayName("可读变量探测成功：走真实协议栈读取，判在线")
    void probesReadableVariable() {
        when(detector.getLastSuccessAt(DEV)).thenReturn(null);
        when(variableService.getByDeviceCode(DEV)).thenReturn(
                Collections.singletonList(var(DEV, "alive", "READ", "INT")));

        monitor(true).probe();

        verify(ioRouter).read(eq(DEV), eq("4x100"), any(), any());
        verify(detector).onHeartbeat(DEV, true, null);
    }

    @Test
    @DisplayName("可读变量读取抛异常：判失败，原因带变量名便于定位")
    void reportsReadFailureWithVarName() {
        when(detector.getLastSuccessAt(DEV)).thenReturn(null);
        when(variableService.getByDeviceCode(DEV)).thenReturn(
                Collections.singletonList(var(DEV, "alive", "READ", "INT")));
        when(ioRouter.read(anyString(), anyString(), any(), any()))
                .thenThrow(new RuntimeException("PLC 连接退避中"));

        monitor(true).probe();

        verify(detector).onHeartbeat(eq(DEV), eq(false),
                org.mockito.ArgumentMatchers.contains("alive"));
    }

    @Test
    @DisplayName("只有写变量（不可读）时跳过读取，走连接状态判定")
    void skipsWriteOnlyVariable() {
        when(detector.getLastSuccessAt(DEV)).thenReturn(null);
        when(variableService.getByDeviceCode(DEV)).thenReturn(
                Collections.singletonList(var(DEV, "cmd", "WRITE", "INT")));
        when(modbus.isConnected(DEV)).thenReturn(true);

        monitor(true).probe();

        verify(ioRouter, never()).read(anyString(), anyString(), any(), any());
        verify(detector).onHeartbeat(DEV, true, null);
    }

    @Test
    @DisplayName("禁用设备不探测")
    void skipsDisabledDevice() {
        when(deviceService.listAll()).thenReturn(Collections.singletonList(device(DEV, false, "MODBUS_TCP")));

        monitor(true).probe();

        verify(detector, never()).onHeartbeat(anyString(), anyBoolean(), nullable(String.class));
    }

    @Test
    @DisplayName("多设备混合：只探轮询未覆盖且静默超时的那些")
    void probesOnlySilentUnpolledDevices() {
        PlcDeviceEntity d1 = device("plc-a", true, "MODBUS_TCP");
        PlcDeviceEntity d2 = device("plc-b", true, "S7");
        List<PlcDeviceEntity> devices = Arrays.asList(d1, d2);
        when(deviceService.listAll()).thenReturn(devices);
        // plc-a 被轮询覆盖
        when(variableService.listPollEnabled()).thenReturn(
                Collections.singletonList(var("plc-a", "p", "READ", "INT")));
        when(detector.getLastSuccessAt("plc-b")).thenReturn(System.currentTimeMillis());

        monitor(true).probe();

        verify(detector, never()).onHeartbeat(eq("plc-a"), anyBoolean(), nullable(String.class));
        verify(detector, never()).onHeartbeat(eq("plc-b"), anyBoolean(), nullable(String.class));
    }

    @Test
    @DisplayName("空设备列表不报错")
    void emptyDeviceListIsSafe() {
        when(deviceService.listAll()).thenReturn(Collections.emptyList());

        monitor(true).probe();

        verify(detector, never()).onHeartbeat(anyString(), anyBoolean(), nullable(String.class));
    }
}
