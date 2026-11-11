package com.warehouse.wcs.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.auth.JwtUtils;
import com.warehouse.wcs.auth.RegisterCodeService;
import com.warehouse.wcs.entity.SysUserEntity;
import com.warehouse.wcs.mapper.SysUserMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 登录认证接口（仅认证，无权限体系）
 *
 * JWT 无状态：logout 由前端丢弃 token 即可，服务端不维护会话。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final SysUserMapper userMapper;
    private final JwtUtils jwtUtils;
    private final RegisterCodeService registerCodeService;

    public AuthController(SysUserMapper userMapper, JwtUtils jwtUtils,
                          RegisterCodeService registerCodeService) {
        this.userMapper = userMapper;
        this.jwtUtils = jwtUtils;
        this.registerCodeService = registerCodeService;
    }

    /** 登录：校验用户名密码（BCrypt），签发 JWT */
    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");

        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            return fail("用户名和密码不能为空");
        }

        SysUserEntity user = userMapper.selectOne(new LambdaQueryWrapper<SysUserEntity>()
                .eq(SysUserEntity::getUsername, username.trim()));

        if (user == null || user.getPassword() == null
                || !cn.hutool.crypto.digest.BCrypt.checkpw(password, user.getPassword())) {
            return fail("用户名或密码错误");
        }
        // 密码正确后才提示禁用，避免未持有密码的人探测账号状态
        if (Boolean.FALSE.equals(user.getEnabled())) {
            return fail("账号已被禁用，请联系管理员");
        }

        String token = jwtUtils.createToken(user.getUsername(), user.getDisplayName());
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("username", user.getUsername());
        data.put("displayName", user.getDisplayName() != null ? user.getDisplayName() : user.getUsername());
        return success(data);
    }

    /** 注册：用户名唯一性 + 格式校验 → BCrypt 入库 → 直接签发 token（注册即登录） */
    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String displayName = body.get("displayName");
        String password = body.get("password");
        String confirmPassword = body.get("confirmPassword");

        // 注册码仅做非空校验，有效性（存在/未使用/未过期）在事务内校验，避免未持码者探测用户名
        String regCode = body.get("registerCode");
        if (regCode == null || regCode.isBlank()) {
            return fail("请输入注册码");
        }

        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            return fail("用户名和密码不能为空");
        }
        username = username.trim();
        if (username.length() < 3 || username.length() > 32
                || !username.matches("^[a-zA-Z0-9_]+$")) {
            return fail("用户名需为 3~32 位字母、数字或下划线");
        }
        if (password.length() < 6 || password.length() > 32) {
            return fail("密码长度需为 6~32 位");
        }
        if (confirmPassword != null && !password.equals(confirmPassword)) {
            return fail("两次输入的密码不一致");
        }
        if (displayName != null) {
            displayName = displayName.trim();
            if (displayName.length() > 32) {
                return fail("显示名不能超过 32 位");
            }
        }

        if (userMapper.selectCount(new LambdaQueryWrapper<SysUserEntity>()
                .eq(SysUserEntity::getUsername, username)) > 0) {
            return fail("用户名已被占用");
        }

        SysUserEntity user = new SysUserEntity();
        user.setUsername(username);
        user.setPassword(cn.hutool.crypto.digest.BCrypt.hashpw(password));
        user.setDisplayName(displayName == null || displayName.isBlank() ? username : displayName);
        user.setEnabled(true);
        try {
            // 消费注册码 + 创建用户在同一事务：注册码已被使用/过期在这里报错；用户重名时整体回滚，注册码不被浪费
            registerCodeService.register(regCode.trim(), user);
        } catch (IllegalStateException e) {
            return fail(e.getMessage());
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // 并发注册同名时由唯一索引 uk_username 兜底
            return fail("用户名已被占用");
        }

        Map<String, Object> data = new HashMap<>();
        data.put("token", jwtUtils.createToken(user.getUsername(), user.getDisplayName()));
        data.put("username", user.getUsername());
        data.put("displayName", user.getDisplayName());
        return success(data);
    }

    /** 当前登录用户信息（token 有效时 JwtInterceptor 已写入 UserContext） */
    @GetMapping("/me")
    public Map<String, Object> me(@RequestHeader(value = "Authorization", required = false) String authorization) {
        String displayName = null;
        if (authorization != null && authorization.startsWith("Bearer ")) {
            displayName = jwtUtils.displayName(authorization.substring(7).trim());
        }
        String username = com.warehouse.wcs.context.UserContext.get();
        Map<String, Object> data = new HashMap<>();
        data.put("username", username);
        data.put("displayName", displayName != null ? displayName : username);
        return success(data);
    }

    /** 登出（无状态，前端丢弃 token） */
    @PostMapping("/logout")
    public Map<String, Object> logout() {
        return success(null);
    }

    /**
     * 修改密码：校验旧密码 → BCrypt 更新 → 返回新 token（前端静默替换）。
     * 当前用户从 UserContext 取（JwtInterceptor 已校验），不接受前端传用户名。
     */
    @PutMapping("/password")
    public Map<String, Object> changePassword(@RequestBody Map<String, String> body) {
        String oldPassword = body.get("oldPassword");
        String newPassword = body.get("newPassword");
        if (oldPassword == null || oldPassword.isBlank() || newPassword == null || newPassword.isBlank()) {
            return fail("旧密码和新密码不能为空");
        }
        if (newPassword.length() < 6 || newPassword.length() > 32) {
            return fail("新密码长度需为 6~32 位");
        }
        if (newPassword.equals(oldPassword)) {
            return fail("新密码不能与旧密码相同");
        }

        String username = com.warehouse.wcs.context.UserContext.get();
        SysUserEntity user = userMapper.selectOne(new LambdaQueryWrapper<SysUserEntity>()
                .eq(SysUserEntity::getUsername, username));
        if (user == null) {
            return fail("用户不存在");
        }
        if (!cn.hutool.crypto.digest.BCrypt.checkpw(oldPassword, user.getPassword())) {
            return fail("旧密码错误");
        }

        user.setPassword(cn.hutool.crypto.digest.BCrypt.hashpw(newPassword));
        userMapper.updateById(user);

        // 签发新 token 前端静默替换；旧 token 在自然过期前仍有效（JWT 无状态无法主动作废）
        Map<String, Object> data = new HashMap<>();
        data.put("token", jwtUtils.createToken(user.getUsername(), user.getDisplayName()));
        return success(data);
    }

    private Map<String, Object> success(Object data) {
        Map<String, Object> r = new HashMap<>();
        r.put("success", true);
        r.put("data", data);
        return r;
    }

    private Map<String, Object> fail(String message) {
        Map<String, Object> r = new HashMap<>();
        r.put("success", false);
        r.put("message", message);
        return r;
    }
}
