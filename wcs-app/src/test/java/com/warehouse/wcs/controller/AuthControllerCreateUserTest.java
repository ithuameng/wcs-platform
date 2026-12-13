package com.warehouse.wcs.controller;

import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.context.UserContext;
import com.warehouse.wcs.entity.SysUserEntity;
import com.warehouse.wcs.mapper.SysUserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthControllerCreateUserTest {

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final AuthController controller = new AuthController(userMapper, null);

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    void adminCreatesUserWithDefaultPassword() {
        UserContext.set("admin");
        when(userMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(user("admin", "系统管理员"));
        when(userMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);

        Map<String, String> body = new HashMap<>();
        body.put("username", "  worker_01  ");
        body.put("displayName", "  张三  ");

        Map<String, Object> result = controller.createUser(body);

        assertTrue((Boolean) result.get("success"));
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) result.get("data");
        assertEquals("worker_01", data.get("username"));
        assertEquals("张三", data.get("displayName"));
        assertEquals("123123", data.get("defaultPassword"));

        ArgumentCaptor<SysUserEntity> captor = ArgumentCaptor.forClass(SysUserEntity.class);
        verify(userMapper).insert(captor.capture());
        SysUserEntity created = captor.getValue();
        assertTrue(BCrypt.checkpw("123123", created.getPassword()));
        assertEquals("worker_01", created.getUsername());
        assertEquals("张三", created.getDisplayName());
        assertEquals(Boolean.TRUE, created.getEnabled());
    }

    @Test
    void blankDisplayNameFallsBackToUsername() {
        UserContext.set("admin");
        when(userMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(user("admin", "系统管理员"));
        when(userMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);

        Map<String, String> body = new HashMap<>();
        body.put("username", "worker02");
        body.put("displayName", "   ");

        Map<String, Object> result = controller.createUser(body);

        assertTrue((Boolean) result.get("success"));
        ArgumentCaptor<SysUserEntity> captor = ArgumentCaptor.forClass(SysUserEntity.class);
        verify(userMapper).insert(captor.capture());
        assertEquals("worker02", captor.getValue().getDisplayName());
    }

    @Test
    void nonAdminCannotCreateUser() {
        UserContext.set("worker");
        when(userMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(user("worker", "普通用户"));

        Map<String, String> body = new HashMap<>();
        body.put("username", "worker03");

        Map<String, Object> result = controller.createUser(body);

        assertFalse((Boolean) result.get("success"));
        assertEquals("仅 admin 账号可创建账号", result.get("message"));
        verify(userMapper, never()).insert(any(SysUserEntity.class));
    }

    @Test
    void duplicateUsernameRejected() {
        UserContext.set("admin");
        when(userMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(user("admin", "系统管理员"));
        when(userMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);

        Map<String, String> body = new HashMap<>();
        body.put("username", "worker04");

        Map<String, Object> result = controller.createUser(body);

        assertFalse((Boolean) result.get("success"));
        assertEquals("用户名已被占用", result.get("message"));
        verify(userMapper, never()).insert(any(SysUserEntity.class));
    }

    private SysUserEntity user(String username, String displayName) {
        SysUserEntity user = new SysUserEntity();
        user.setUsername(username);
        user.setDisplayName(displayName);
        user.setEnabled(true);
        return user;
    }
}
