package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.enums.PlcDataType;
import com.warehouse.wcs.plc.modbus.ModbusConnectionManager;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 写后回读校验单测（P4-1）。
 *
 * <p>现场问题复现前提：PLC 写命令返回成功只代表报文发出，值需下一个扫描周期才落地，
 * 所以写完<b>立刻</b>回读必然读到旧值 —— 旧实现因此稳定误报"回读校验失败"。
 * 本测试锁死修复后的三段语义：延迟回读 / 不一致重写一次 / 仍不一致报 PLC_WRITE_FAIL。
 */
class PlcIoRouterWriteVerifyTest {

    private static final String DEV = "plc-01";
    private static final String VAR = "agvArrived";
    private static final String ADDR = "4x100";

    private DriverRegistry driverRegistry;
    private PlcVariableService variableService;
    private ModbusConnectionManager connectionManager;
    private PlcDriver driver;
    private PlcVariableEntity variable;

    @BeforeEach
    void setUp() {
        driverRegistry = mock(DriverRegistry.class);
        variableService = mock(PlcVariableService.class);
        connectionManager = mock(ModbusConnectionManager.class);
        driver = mock(PlcDriver.class);

        when(driverRegistry.getDriverByDevice(DEV)).thenReturn(driver);

        variable = new PlcVariableEntity();
        variable.setDeviceCode(DEV);
        variable.setVarName(VAR);
        variable.setVarAddress(ADDR);
        variable.setDataType("INT");
        variable.setReadWrite("READ_WRITE");
        variable.setWriteVerify(true);
        when(variableService.getByVarName(DEV, VAR)).thenReturn(variable);
    }

    /** delay=0 让单测不真的等 200ms；重试次数按用例指定 */
    private PlcIoRouter router(int maxAttempts) {
        return new PlcIoRouter(driverRegistry, variableService, connectionManager,
                new PlcReliabilityConfig(0, maxAttempts, 200, 1000, 10_000));
    }

    @Test
    @DisplayName("回读与写入一致：只写一次、只读一次，不重试")
    void verifyPassesOnFirstRead() {
        when(driver.read(anyString(), anyString(), any(), any())).thenReturn(5);

        router(2).writeVar(DEV, VAR, 5);

        verify(driver, times(1)).write(eq(DEV), eq(ADDR), eq(PlcDataType.INT), eq(5));
        verify(driver, times(1)).read(anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("首次回读到旧值（扫描周期未到）：重写一次后读到新值即通过")
    void rewriteOnceWhenFirstReadStale() {
        when(driver.read(anyString(), anyString(), any(), any()))
                .thenReturn(0)   // 第 1 次：旧值
                .thenReturn(5);  // 第 2 次：重写后落地

        router(2).writeVar(DEV, VAR, 5);

        verify(driver, times(2)).write(eq(DEV), eq(ADDR), eq(PlcDataType.INT), eq(5));
        verify(driver, times(2)).read(anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("重写后仍不一致：抛 PLC_WRITE_FAIL 并带上写入值与回读值")
    void throwsPlcWriteFailWhenStillMismatch() {
        when(driver.read(anyString(), anyString(), any(), any())).thenReturn(0);

        assertThatThrownBy(() -> router(2).writeVar(DEV, VAR, 5))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PLC_WRITE_FAIL")
                .hasMessageContaining(DEV)
                .hasMessageContaining(VAR)
                .hasMessageContaining("写入=5")
                .hasMessageContaining("回读=0");

        verify(driver, times(2)).write(eq(DEV), eq(ADDR), eq(PlcDataType.INT), eq(5));
        verify(driver, times(2)).read(anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("未开启 writeVerify：保持旧行为，写一次即返回，不回读不重试")
    void noVerifyMeansSingleWrite() {
        variable.setWriteVerify(false);

        router(2).writeVar(DEV, VAR, 5);

        verify(driver, times(1)).write(eq(DEV), eq(ADDR), eq(PlcDataType.INT), eq(5));
        verify(driver, never()).read(anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("尝试次数配为 1：不重写，直接报 PLC_WRITE_FAIL")
    void maxAttemptsOneNeverRewrites() {
        when(driver.read(anyString(), anyString(), any(), any())).thenReturn(0);

        assertThatThrownBy(() -> router(1).writeVar(DEV, VAR, 5))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PLC_WRITE_FAIL");

        verify(driver, times(1)).write(eq(DEV), eq(ADDR), eq(PlcDataType.INT), eq(5));
    }

    @Test
    @DisplayName("只读变量拒绝写入：任何驱动交互都不发生（防误写现场只读点位）")
    void readOnlyVariableIsRejected() {
        variable.setReadWrite("READ");

        assertThatThrownBy(() -> router(2).writeVar(DEV, VAR, 5))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("禁止写入只读变量");

        verify(driver, never()).write(anyString(), anyString(), any(), any());
        verify(driver, never()).read(anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("变量不存在：拒绝写入并提示变量坐标")
    void unknownVariableIsRejected() {
        assertThatThrownBy(() -> router(2).writeVar(DEV, "notExist", 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("notExist");
    }

    @Test
    @DisplayName("BOOL 回读按布尔语义比较，不受 1/true 表示差异影响")
    void boolComparedSemantically() {
        variable.setDataType("BOOL");
        variable.setVarAddress("0x10");
        when(driver.read(anyString(), anyString(), any(), any())).thenReturn(Boolean.TRUE);

        router(2).writeVar(DEV, VAR, 1);

        verify(driver, times(1)).read(anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("字符串回读去空白后比较")
    void stringComparedAfterTrim() {
        variable.setDataType("STRING");
        variable.setVarAddress("4x200");
        variable.setStrLength(16);
        when(driver.read(anyString(), anyString(), any(), any())).thenReturn("OK   ");

        router(2).writeVar(DEV, VAR, "OK");

        verify(driver, times(1)).read(anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("配置写入尝试次数为 0 时按 1 次处理，不会跳过写入")
    void zeroAttemptsTreatedAsOne() {
        when(driver.read(anyString(), anyString(), any(), any())).thenReturn(5);

        assertThat(router(0).getClass()).isNotNull();
        router(0).writeVar(DEV, VAR, 5);

        verify(driver, times(1)).write(eq(DEV), eq(ADDR), eq(PlcDataType.INT), eq(5));
    }
}
