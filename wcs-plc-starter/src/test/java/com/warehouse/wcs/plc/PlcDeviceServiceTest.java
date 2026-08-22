package com.warehouse.wcs.plc;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.plc.entity.PlcDeviceEntity;
import com.warehouse.wcs.plc.entity.PlcProductVariableEntity;
import com.warehouse.wcs.plc.mapper.PlcDeviceMapper;
import com.warehouse.wcs.plc.service.PlcDeviceService;
import com.warehouse.wcs.plc.service.PlcProductVariableService;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class PlcDeviceServiceTest {

    private PlcDeviceMapper mapper;
    private PlcProductVariableService productVariableService;
    private PlcVariableService variableService;
    private PlcDeviceService service;

    @BeforeEach
    void setUp() {
        mapper = mock(PlcDeviceMapper.class);
        productVariableService = mock(PlcProductVariableService.class);
        variableService = mock(PlcVariableService.class);
        // productService 在测试用例里不依赖，用 null 构造（服务内仅在 protocol 为空时查产品）
        service = new PlcDeviceService(mapper, productVariableService, variableService, null);
    }

    private PlcDeviceEntity baseDevice() {
        PlcDeviceEntity d = new PlcDeviceEntity();
        d.setDeviceCode("DEV1");
        d.setDeviceName("测试设备");
        d.setIp("10.0.0.5");
        d.setPort(102);
        return d;
    }

    @Test
    @DisplayName("非 S7 协议设备保存时清空 plcType，避免 DB 默认值污染")
    void save_nonS7_clearsPlcType() {
        PlcDeviceEntity d = baseDevice();
        d.setProtocol("MODBUS_TCP");
        d.setPlcType("S7-1200"); // 试图残留，应被清空
        when(mapper.selectOne(any())).thenReturn(null); // 视为新建
        when(mapper.insert(any(PlcDeviceEntity.class))).thenReturn(1);

        PlcDeviceEntity saved = service.save(d);

        assertThat(saved.getPlcType()).isNull();
        verify(mapper).insert(any(PlcDeviceEntity.class));
        verify(variableService, never()).save(any()); // 无 productCode，不应克隆点表
    }

    @Test
    @DisplayName("S7 设备保存时保留 plcType")
    void save_s7_keepsPlcType() {
        PlcDeviceEntity d = baseDevice();
        d.setProtocol("S7");
        d.setPlcType("S7-1500");
        when(mapper.selectOne(any())).thenReturn(null);
        when(mapper.insert(any(PlcDeviceEntity.class))).thenReturn(1);

        PlcDeviceEntity saved = service.save(d);
        assertThat(saved.getPlcType()).isEqualTo("S7-1500");
    }

    @Test
    @DisplayName("已存在设备走 updateById 而非 insert")
    void save_existing_updates() {
        PlcDeviceEntity d = baseDevice();
        d.setProtocol("S7");
        PlcDeviceEntity existing = new PlcDeviceEntity();
        existing.setId(99L);
        when(mapper.selectOne(any())).thenReturn(existing);
        when(mapper.updateById(any(PlcDeviceEntity.class))).thenReturn(1);

        service.save(d);
        verify(mapper).updateById(argThat((PlcDeviceEntity e) -> 99L == e.getId()));
        verify(mapper, never()).insert(any(PlcDeviceEntity.class));
    }

    @Test
    @DisplayName("新建且带 productCode 时从产品物模型克隆点表")
    void save_clonesPointsFromProduct() {
        PlcDeviceEntity d = baseDevice();
        d.setProtocol("S7");
        d.setProductCode("PROD-A");
        when(mapper.selectOne(any())).thenReturn(null);
        when(mapper.insert(any(PlcDeviceEntity.class))).thenReturn(1);
        PlcProductVariableEntity t = new PlcProductVariableEntity();
        t.setVarName("v1");
        t.setVarAddress("DB1.DBX0.0");
        t.setDataType("BOOL");
        t.setReadWrite("READ");
        t.setPollEnable(false);
        t.setPollInterval(1000);
        when(productVariableService.listByProductCode("PROD-A")).thenReturn(Collections.singletonList(t));

        service.save(d);
        verify(variableService).save(argThat(v ->
                "DEV1".equals(v.getDeviceCode()) && "v1".equals(v.getVarName())));
    }

    @Test
    @DisplayName("删除设备：存在返回 true")
    void delete_existing() {
        when(mapper.delete(any())).thenReturn(1);
        assertThat(service.delete("DEV1")).isTrue();
    }

    @Test
    @DisplayName("删除设备：不存在返回 false")
    void delete_missing() {
        when(mapper.delete(any())).thenReturn(0);
        assertThat(service.delete("NOPE")).isFalse();
    }

    @Test
    @DisplayName("reloadCache 后缓存可读、listAll 正确")
    void cache_afterReload() {
        PlcDeviceEntity d = baseDevice();
        when(mapper.selectList(any())).thenReturn(Collections.singletonList(d));
        service.reloadCache();
        assertThat(service.getByDeviceCode("DEV1")).isNotNull();
        assertThat(service.listAll()).hasSize(1);
    }
}
