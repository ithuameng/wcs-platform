package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.modbus.ModbusConnectionManager;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link PlcIoRouter} 单测：按变量路由到驱动、未知变量抛异常、写后回读校验
 * （一致通过 / 不一致抛异常 / MODBUS_IO 跳过校验）。
 */
class PlcIoRouterTest {

    private PlcVariableEntity varOf(String addr, String type, String rw, boolean verify) {
        PlcVariableEntity v = new PlcVariableEntity();
        v.setVarAddress(addr);
        v.setDataType(type);
        v.setReadWrite(rw);
        v.setWriteVerify(verify);
        return v;
    }

    @Test
    void readVar_routesToDriver() {
        PlcDriver driver = mock(PlcDriver.class);
        PlcVariableService vs = mock(PlcVariableService.class);
        when(vs.getByVarName("D1", "v1")).thenReturn(varOf("DB1.DBX0.0", "BOOL", "READ", false));
        when(driver.read(eq("D1"), eq("DB1.DBX0.0"), eq(PlcDataType.BOOL), any())).thenReturn(true);
        DriverRegistry reg = mock(DriverRegistry.class);
        when(reg.getDriverByDevice("D1")).thenReturn(driver);

        PlcIoRouter router = new PlcIoRouter(reg, vs, mock(ModbusConnectionManager.class));
        assertThat(router.readVar("D1", "v1")).isEqualTo(true);
    }

    @Test
    void writeVar_unknownVariable_throws() {
        PlcVariableService vs = mock(PlcVariableService.class);
        when(vs.getByVarName("D1", "x")).thenReturn(null);
        DriverRegistry reg = mock(DriverRegistry.class);
        PlcIoRouter router = new PlcIoRouter(reg, vs, mock(ModbusConnectionManager.class));

        assertThatThrownBy(() -> router.writeVar("D1", "x", true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void writeVar_withVerify_confirmsWhenMatch() {
        PlcDriver driver = mock(PlcDriver.class);
        PlcVariableService vs = mock(PlcVariableService.class);
        when(vs.getByVarName("D1", "v1")).thenReturn(varOf("DB1.DBX0.0", "BOOL", "WRITE", true));
        when(driver.read(eq("D1"), eq("DB1.DBX0.0"), eq(PlcDataType.BOOL), any())).thenReturn(true);
        DriverRegistry reg = mock(DriverRegistry.class);
        when(reg.getDriverByDevice("D1")).thenReturn(driver);

        PlcIoRouter router = new PlcIoRouter(reg, vs, mock(ModbusConnectionManager.class));
        router.writeVar("D1", "v1", true); // 回读一致，不抛
        verify(driver).write(eq("D1"), eq("DB1.DBX0.0"), eq(PlcDataType.BOOL), eq(true));
    }

    @Test
    void writeVar_withVerify_throwsWhenMismatch() {
        PlcDriver driver = mock(PlcDriver.class);
        PlcVariableService vs = mock(PlcVariableService.class);
        when(vs.getByVarName("D1", "v1")).thenReturn(varOf("DB1.DBX0.0", "BOOL", "WRITE", true));
        when(driver.read(any(), any(), any(), any())).thenReturn(false);
        DriverRegistry reg = mock(DriverRegistry.class);
        when(reg.getDriverByDevice("D1")).thenReturn(driver);

        PlcIoRouter router = new PlcIoRouter(reg, vs, mock(ModbusConnectionManager.class));
        assertThatThrownBy(() -> router.writeVar("D1", "v1", true))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void writeVar_modbusIoSkipsVerify() {
        PlcDriver driver = mock(PlcDriver.class);
        when(driver.getProtocol()).thenReturn("MODBUS_IO");
        PlcVariableService vs = mock(PlcVariableService.class);
        when(vs.getByVarName("D1", "v1")).thenReturn(varOf("0.0", "BOOL", "WRITE", true));
        // 即便回读不一致，MODBUS_IO 也应跳过校验，不应抛异常
        when(driver.read(any(), any(), any(), any())).thenReturn(false);
        DriverRegistry reg = mock(DriverRegistry.class);
        when(reg.getDriverByDevice("D1")).thenReturn(driver);

        PlcIoRouter router = new PlcIoRouter(reg, vs, mock(ModbusConnectionManager.class));
        router.writeVar("D1", "v1", true);
        verify(driver).write(any(), any(), any(), any());
    }
}
