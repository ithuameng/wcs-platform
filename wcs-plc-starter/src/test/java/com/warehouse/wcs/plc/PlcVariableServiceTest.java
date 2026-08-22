package com.warehouse.wcs.plc;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.plc.entity.PlcVariableEntity;
import com.warehouse.wcs.plc.mapper.PlcVariableMapper;
import com.warehouse.wcs.plc.service.PlcVariableService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class PlcVariableServiceTest {

    private PlcVariableMapper mapper;
    private PlcVariableService service;

    @BeforeEach
    void setUp() {
        mapper = mock(PlcVariableMapper.class);
        service = new PlcVariableService(mapper);
    }

    private PlcVariableEntity var(String deviceCode, String name) {
        PlcVariableEntity v = new PlcVariableEntity();
        v.setDeviceCode(deviceCode);
        v.setVarName(name);
        v.setVarAddress("DB1.DBX0.0");
        v.setDataType("BOOL");
        v.setReadWrite("READ");
        return v;
    }

    @Test
    @DisplayName("togglePoll 变量不存在时抛异常")
    void togglePoll_missing_throws() {
        when(mapper.selectById(1L)).thenReturn(null);
        // 直接构造一个不存在 id 的调用
        assertThatThrownBy(() -> service.togglePoll(999L, true))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("变量不存在");
    }

    @Test
    @DisplayName("togglePoll 更新 pollEnable 并返回")
    void togglePoll_updates() {
        PlcVariableEntity v = var("DEV1", "v1");
        v.setId(1L);
        when(mapper.selectById(1L)).thenReturn(v);
        when(mapper.updateById(any(PlcVariableEntity.class))).thenReturn(1);

        PlcVariableEntity r = service.togglePoll(1L, true);
        assertThat(r.getPollEnable()).isTrue();
        verify(mapper).updateById(argThat((PlcVariableEntity e) -> Boolean.TRUE.equals(e.getPollEnable())));
    }

    @Test
    @DisplayName("save 已存在则 updateById，否则 insert")
    void save_upsert() {
        PlcVariableEntity v = var("DEV1", "v1");
        when(mapper.selectOne(any())).thenReturn(null);
        when(mapper.insert(any(PlcVariableEntity.class))).thenReturn(1);
        service.save(v);
        verify(mapper).insert(any(PlcVariableEntity.class));

        PlcVariableEntity existing = var("DEV1", "v1");
        existing.setId(7L);
        when(mapper.selectOne(any())).thenReturn(existing);
        service.save(v);
        verify(mapper).updateById(argThat((PlcVariableEntity e) -> 7L == e.getId()));
    }

    @Test
    @DisplayName("reloadCache 后 listAll / getByDeviceCode 正确")
    void cache_afterReload() {
        when(mapper.selectList(any())).thenReturn(Arrays.asList(
                var("DEV1", "a"), var("DEV2", "b"), var("DEV1", "c")));
        service.reloadCache();
        assertThat(service.listAll()).hasSize(3);
        assertThat(service.getByDeviceCode("DEV1")).hasSize(2);
    }

    @Test
    @DisplayName("delete 删除成功返回 true")
    void delete_ok() {
        when(mapper.deleteById(1L)).thenReturn(1);
        assertThat(service.delete(1L)).isTrue();
    }

    @Test
    @DisplayName("listPollEnabled 只返回开启轮询的变量")
    void listPollEnabled_filters() {
        PlcVariableEntity on = var("DEV1", "a");
        on.setPollEnable(true);
        PlcVariableEntity off = var("DEV1", "b");
        off.setPollEnable(false);
        when(mapper.selectList(any())).thenReturn(Arrays.asList(on, off));
        service.reloadCache();
        List<PlcVariableEntity> poll = service.listPollEnabled();
        assertThat(poll).hasSize(1);
        assertThat(poll.get(0).getVarName()).isEqualTo("a");
    }
}
