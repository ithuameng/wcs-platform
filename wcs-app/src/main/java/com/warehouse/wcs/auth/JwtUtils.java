package com.warehouse.wcs.auth;

import cn.hutool.jwt.JWT;
import cn.hutool.jwt.JWTUtil;
import cn.hutool.jwt.JWTValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * JWT 工具（hutool 实现，HS256）
 *
 * 载荷：username / displayName / exp（秒级过期时间）。
 */
@Component
public class JwtUtils {

    private final byte[] secret;
    private final long expireHours;

    public JwtUtils(@Value("${wcs.auth.secret:wcs-jwt-default-secret-please-change}") String secret,
                    @Value("${wcs.auth.expire-hours:24}") long expireHours) {
        this.secret = secret.getBytes();
        this.expireHours = expireHours;
    }

    /** 签发 token */
    public String createToken(String username, String displayName) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("username", username);
        payload.put("displayName", displayName == null ? username : displayName);
        payload.put("exp", System.currentTimeMillis() / 1000 + expireHours * 3600);
        return JWTUtil.createToken(payload, secret);
    }

    /**
     * 校验 token（签名 + 未过期）
     *
     * @return 校验通过返回载荷 username，失败返回 null
     */
    public String validate(String token) {
        try {
            JWT jwt = JWTUtil.parseToken(token);
            if (!jwt.setKey(secret).verify()) {
                return null;
            }
            // 验证 exp（存在才校验）
            JWTValidator.of(token).validateDate(new Date());
            Object username = jwt.getPayload("username");
            return username != null ? username.toString() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** 从 token 提取显示名（校验通过后调用） */
    public String displayName(String token) {
        try {
            Object dn = JWTUtil.parseToken(token).getPayload("displayName");
            return dn != null ? dn.toString() : null;
        } catch (Exception e) {
            return null;
        }
    }
}
