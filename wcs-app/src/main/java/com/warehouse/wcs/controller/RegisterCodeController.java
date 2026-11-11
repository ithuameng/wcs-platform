package com.warehouse.wcs.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.auth.RegisterCodeService;
import com.warehouse.wcs.context.UserContext;
import com.warehouse.wcs.entity.RegisterCodeEntity;
import com.warehouse.wcs.entity.SysUserEntity;
import com.warehouse.wcs.mapper.SysUserMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 注册码管理（仅 admin）。
 *
 * 鉴权走实时查库而不是 JWT 声明：admin 被禁用后立即失效，不受 token 2 小时有效期影响。
 */
@RestController
@RequestMapping("/api/auth/register-codes")
public class RegisterCodeController {

    /** 唯一可管理注册码的账号 */
    private static final String ADMIN_USERNAME = "admin";
    /** 默认有效期：24 小时 */
    private static final int DEFAULT_TTL_MINUTES = 24 * 60;
    /** 有效期上限：7 天 */
    private static final int MAX_TTL_MINUTES = 7 * 24 * 60;

    private final SysUserMapper userMapper;
    private final RegisterCodeService registerCodeService;

    public RegisterCodeController(SysUserMapper userMapper, RegisterCodeService registerCodeService) {
        this.userMapper = userMapper;
        this.registerCodeService = registerCodeService;
    }

    /** 生成注册码 */
    @PostMapping
    public Map<String, Object> create(@RequestBody(required = false) Map<String, Integer> body) {
        String denied = requireAdmin();
        if (denied != null) {
            return fail(denied);
        }
        Integer raw = body == null ? null : body.get("ttlMinutes");
        int ttl = raw == null ? DEFAULT_TTL_MINUTES : raw;
        if (ttl < 5 || ttl > MAX_TTL_MINUTES) {
            return fail("有效期需在 5 ~ " + MAX_TTL_MINUTES + " 分钟之间");
        }
        RegisterCodeEntity entity = registerCodeService.generate(ttl);
        return success(view(entity));
    }

    /** 最近生成的注册码列表 */
    @GetMapping
    public Map<String, Object> list(@RequestParam(value = "limit", defaultValue = "20") int limit) {
        String denied = requireAdmin();
        if (denied != null) {
            return fail(denied);
        }
        int safeLimit = Math.max(1, Math.min(limit, 100));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (RegisterCodeEntity entity : registerCodeService.listRecent(safeLimit)) {
            rows.add(view(entity));
        }
        return success(rows);
    }

    /** 当前操作者必须是启用状态的 admin */
    private String requireAdmin() {
        String username = UserContext.get();
        SysUserEntity user = username == null ? null : userMapper.selectOne(
                new LambdaQueryWrapper<SysUserEntity>().eq(SysUserEntity::getUsername, username));
        if (user == null || Boolean.FALSE.equals(user.getEnabled())) {
            return "当前账号不可用，请重新登录";
        }
        if (!ADMIN_USERNAME.equalsIgnoreCase(user.getUsername())) {
            return "仅 admin 账号可管理注册码";
        }
        return null;
    }

    private Map<String, Object> view(RegisterCodeEntity entity) {
        LocalDateTime now = LocalDateTime.now();
        String status = entity.getUsedAt() != null ? "USED"
                : (entity.getExpireAt() != null && entity.getExpireAt().isBefore(now) ? "EXPIRED" : "UNUSED");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", entity.getCode());
        m.put("status", status);
        m.put("expireAt", entity.getExpireAt());
        m.put("usedBy", entity.getUsedBy());
        m.put("usedAt", entity.getUsedAt());
        m.put("createBy", entity.getCreateBy());
        m.put("createTime", entity.getCreateTime());
        return m;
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
