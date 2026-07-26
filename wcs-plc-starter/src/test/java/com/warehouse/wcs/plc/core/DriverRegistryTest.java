package com.warehouse.wcs.plc.core;

import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcProductEntity;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcProductService;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * {@link DriverRegistry} 单测：按协议注册（大小写无关）、按设备经 product→protocol 解析、
 * 未知协议 / 未知设备抛异常。
 */
class DriverRegistryTest {

    private PlcDriver driver(String protocol) {
        PlcDriver d = mock(PlcDriver.class);
        when(d.getProtocol()).thenReturn(protocol);
        return d;
    }

    @Test
    void registersDriversByProtocolCaseInsensitive() {
        PlcDriver s7 = driver("S7");
        PlcDriver modbus = driver("MODBUS");
        DriverRegistry reg = new DriverRegistry(mock(PlcDeviceService.class), mock(PlcProductService.class),
                Arrays.asList(s7, modbus));

        assertThat(reg.getRegisteredProtocols()).contains("S7", "MODBUS");
        assertThat(reg.getDriverByProtocol("s7")).isSameAs(s7);
    }

    @Test
    void getDriverByDevice_resolvesViaProductProtocol() {
        PlcDriver s7 = driver("S7");
        PlcDeviceService ds = mock(PlcDeviceService.class);
        PlcProductService ps = mock(PlcProductService.class);
        PlcDeviceEntity dev = new PlcDeviceEntity();
        dev.setProductCode("P1");
        when(ds.getByDeviceCode("D1")).thenReturn(dev);
        PlcProductEntity prod = new PlcProductEntity();
        prod.setProtocol("S7");
        when(ps.getByProductCode("P1")).thenReturn(prod);

        DriverRegistry reg = new DriverRegistry(ds, ps, Collections.singletonList(s7));
        assertThat(reg.getDriverByDevice("D1")).isSameAs(s7);
    }

    @Test
    void getDriverByDevice_fallsBackToDeviceProtocol() {
        PlcDriver s7 = driver("S7");
        PlcDeviceService ds = mock(PlcDeviceService.class);
        PlcProductService ps = mock(PlcProductService.class);
        PlcDeviceEntity dev = new PlcDeviceEntity();
        dev.setProtocol("S7"); // 无 productCode，走设备自身 protocol
        when(ds.getByDeviceCode("DX")).thenReturn(dev);

        DriverRegistry reg = new DriverRegistry(ds, ps, Collections.singletonList(s7));
        assertThat(reg.getDriverByDevice("DX")).isSameAs(s7);
    }

    @Test
    void getDriverByProtocol_unknown_throws() {
        DriverRegistry reg = new DriverRegistry(mock(PlcDeviceService.class), mock(PlcProductService.class),
                Collections.emptyList());
        assertThatThrownBy(() -> reg.getDriverByProtocol("NOPE"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void getDriverByDevice_missingDevice_throws() {
        PlcDeviceService ds = mock(PlcDeviceService.class);
        when(ds.getByDeviceCode("NODEV")).thenReturn(null);
        DriverRegistry reg = new DriverRegistry(ds, mock(PlcProductService.class), Collections.emptyList());
        assertThatThrownBy(() -> reg.getDriverByDevice("NODEV"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
