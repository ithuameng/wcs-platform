package com.warehouse.wcs.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.config.RcsApiConfig;
import com.warehouse.wcs.entity.SysConfigEntity;
import com.warehouse.wcs.mapper.SysConfigMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 运行期全局配置服务（数据库权威 + 内存热切换）。
 *
 * <p>把原本只能改 {@code application.yml} 后重启的全局开关，落库到 {@code t_sys_config}
 * 并支持运行期热切换：写库成功后立即刷新对应的内存配置 Bean，无需重启。</p>
 *
 * <p>当前承载 RCS 全局总闸 {@code rcs.global.enabled}（= 原 {@code rcs.enabled}）；
 * 后续同类运行时开关可直接复用本服务。</p>
 */
@Service
public class RuntimeConfigService {

    private static final Logger log = LoggerFactory.getLogger(RuntimeConfigService.class);

    /** RCS 全局总闸配置键 */
    public static final String KEY_RCS_GLOBAL_ENABLED = "rcs.global.enabled";

    private final SysConfigMapper sysConfigMapper;
    private final RcsApiConfig rcsApiConfig;

    public RuntimeConfigService(SysConfigMapper sysConfigMapper, RcsApiConfig rcsApiConfig) {
        this.sysConfigMapper = sysConfigMapper;
        this.rcsApiConfig = rcsApiConfig;
    }

    @PostConstruct
    public void init() {
        applyPersisted();
    }

    /**
     * 启动时用库中持久化值覆盖 yml 默认值。
     *
     * <p>表缺失或读取失败仅告警，沿用 yml 的 {@code rcs.enabled}，不阻断启动。</p>
     */
    public synchronized void applyPersisted() {
        try {
            SysConfigEntity cfg = find(KEY_RCS_GLOBAL_ENABLED);
            if (cfg != null && StrUtil.isNotBlank(cfg.getConfigValue())) {
                boolean enabled = Boolean.parseBoolean(StrUtil.trim(cfg.getConfigValue()));
                rcsApiConfig.setEnabled(enabled);
                log.info("RCS 全局开关已按库中配置恢复: enabled={}", enabled);
            }
        } catch (Exception e) {
            log.warn("读取 t_sys_config 失败（沿用 yml 默认 rcs.enabled）: {}", e.getMessage());
        }
    }

    /** 当前 RCS 全局总闸状态 */
    public boolean isGlobalRcsEnabled() {
        return rcsApiConfig != null && Boolean.TRUE.equals(rcsApiConfig.getEnabled());
    }

    /** 热切换并持久化 RCS 全局总闸（写库成功后立即刷新内存，无需重启） */
    public synchronized boolean setGlobalRcsEnabled(boolean enabled) {
        upsert(KEY_RCS_GLOBAL_ENABLED, String.valueOf(enabled),
                "RCS 全局总闸（false=所有实例均不真发 HTTP）");
        rcsApiConfig.setEnabled(enabled);
        log.info("RCS 全局开关已热切换: enabled={}", enabled);
        return enabled;
    }

    private SysConfigEntity find(String key) {
        List<SysConfigEntity> list = sysConfigMapper.selectList(
                new LambdaQueryWrapper<SysConfigEntity>().eq(SysConfigEntity::getConfigKey, key));
        return list == null || list.isEmpty() ? null : list.get(0);
    }

    private void upsert(String key, String value, String remark) {
        SysConfigEntity existing = find(key);
        if (existing == null) {
            SysConfigEntity entity = new SysConfigEntity();
            entity.setConfigKey(key);
            entity.setConfigValue(value);
            entity.setRemark(remark);
            sysConfigMapper.insert(entity);
        } else {
            existing.setConfigValue(value);
            if (StrUtil.isBlank(existing.getRemark())) {
                existing.setRemark(remark);
            }
            sysConfigMapper.updateById(existing);
        }
    }
}
