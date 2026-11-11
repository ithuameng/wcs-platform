package com.warehouse.wcs.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.warehouse.wcs.entity.RegisterCodeEntity;
import com.warehouse.wcs.entity.SysUserEntity;
import com.warehouse.wcs.mapper.RegisterCodeMapper;
import com.warehouse.wcs.mapper.SysUserMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 注册码：一次性 + 限时。
 *
 * - 仅 admin 通过接口生成（鉴权在 Controller，本类不判断角色）；
 * - 注册时"抢占式消费"：条件 UPDATE 命中一条才算有效，天然防并发重复使用；
 * - 注册码状态不落库，由 usedAt / expireAt 推导。
 */
@Service
public class RegisterCodeService {

    /** 去掉 I/L/O/0/1，避免口头传递与手抄混淆 */
    private static final char[] ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int CODE_LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RegisterCodeMapper codeMapper;
    private final SysUserMapper userMapper;

    public RegisterCodeService(RegisterCodeMapper codeMapper, SysUserMapper userMapper) {
        this.codeMapper = codeMapper;
        this.userMapper = userMapper;
    }

    /** 生成一个 ttlMinutes 分钟内有效的注册码 */
    public RegisterCodeEntity generate(int ttlMinutes) {
        for (int i = 0; i < 5; i++) {
            RegisterCodeEntity entity = new RegisterCodeEntity();
            entity.setCode(randomCode());
            entity.setExpireAt(LocalDateTime.now().plusMinutes(ttlMinutes));
            try {
                codeMapper.insert(entity);
                return entity;
            } catch (DuplicateKeyException ignore) {
                // 唯一索引冲突（概率极低）：换一个码重试
            }
        }
        throw new IllegalStateException("注册码生成失败，请重试");
    }

    /** 最近生成的注册码（按创建时间倒序） */
    public List<RegisterCodeEntity> listRecent(int limit) {
        return codeMapper.selectList(new LambdaQueryWrapper<RegisterCodeEntity>()
                .orderByDesc(RegisterCodeEntity::getId)
                .last("limit " + limit));
    }

    /**
     * 消费注册码并创建用户（同一事务）。
     *
     * 用户名唯一冲突会抛出 DuplicateKeyException 并回滚 → 注册码恢复未使用，用户不白丢一个码。
     */
    @Transactional(rollbackFor = Exception.class)
    public void register(String code, SysUserEntity user) {
        RegisterCodeEntity rc = codeMapper.selectOne(new LambdaQueryWrapper<RegisterCodeEntity>()
                .eq(RegisterCodeEntity::getCode, code));
        if (rc == null) {
            throw new IllegalStateException("注册码无效");
        }
        if (rc.getUsedAt() != null) {
            throw new IllegalStateException("注册码已被使用");
        }
        if (rc.getExpireAt() == null || rc.getExpireAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException("注册码已过期");
        }

        // 条件更新抢占：并发下只有一个请求能命中（usedAt 为空 + 未过期）
        int rows = codeMapper.update(null, new LambdaUpdateWrapper<RegisterCodeEntity>()
                .eq(RegisterCodeEntity::getId, rc.getId())
                .isNull(RegisterCodeEntity::getUsedAt)
                .gt(RegisterCodeEntity::getExpireAt, LocalDateTime.now())
                .set(RegisterCodeEntity::getUsedBy, user.getUsername())
                .set(RegisterCodeEntity::getUsedAt, LocalDateTime.now()));
        if (rows == 0) {
            throw new IllegalStateException("注册码已被使用");
        }

        userMapper.insert(user);
    }

    /** 每天凌晨清理过期 7 天以上的记录 */
    @Scheduled(cron = "0 30 3 * * ?")
    public void cleanupExpired() {
        int deleted = codeMapper.delete(new LambdaQueryWrapper<RegisterCodeEntity>()
                .lt(RegisterCodeEntity::getExpireAt, LocalDateTime.now().minusDays(7)));
        if (deleted > 0) {
            org.slf4j.LoggerFactory.getLogger(RegisterCodeService.class)
                    .info("[注册码] 清理过期记录 {} 条", deleted);
        }
    }

    private String randomCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
        }
        return sb.toString();
    }
}
