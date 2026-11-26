package com.warehouse.wcs.agv;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.warehouse.wcs.entity.RcsInstanceEntity;
import com.warehouse.wcs.mapper.RcsInstanceMapper;
import com.warehouse.wcs.spi.RcsInstance;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * RCS 实例配置服务（数据库权威 + 内存缓存）。
 *
 * <p>原 {@code application.yml} 的 {@code rcs.*} / {@code rcs.instances.*} 已整体迁移至
 * {@code t_rcs_instance}，本服务是运行期唯一数据源：启动时 {@link #init()} 全量加载到内存，
 * 运行期 {@link RcsInstanceRegistry} 只读缓存。</p>
 *
 * <p><b>生效方式</b>：页面保存/删除只写库，<b>不</b>自动刷新缓存（与"配置变更需重启/显式重载"
 * 的既定策略一致）。现场改完配置后，重启后端或在配置页点「重载到内存」即可生效。</p>
 *
 * <p><b>纯 DB 权威</b>：数据库无实例时，运行期就没有任何实例可路由（页面上会有空态提示）；
 * 这是刻意的取舍——避免 yml 与数据库双份配置产生歧义。</p>
 */
@Service
public class RcsConfigService {

    private static final Logger log = LoggerFactory.getLogger(RcsConfigService.class);

    /** 默认实例 key（改品类未指向任何实例时统一回落它） */
    public static final String DEFAULT_KEY = "default";

    private static final String DEFAULT_ADAPTER = "legacy";
    private static final String DEFAULT_CALLBACK = "/rcsTaskResultBack";
    private static final int DEFAULT_TIMEOUT_MS = 3000;

    private final RcsInstanceMapper instanceMapper;

    /** instanceKey → 实体，保持 DB 的 sort_no / id 顺序 */
    private final Map<String, RcsInstanceEntity> cache = new LinkedHashMap<>();

    public RcsConfigService(RcsInstanceMapper instanceMapper) {
        this.instanceMapper = instanceMapper;
    }

    @PostConstruct
    public void init() {
        reload();
    }

    // ────────────────────────── 缓存 ──────────────────────────

    /**
     * 从数据库全量重载实例缓存。加载失败时保留原缓存（宁可沿用旧配置，也不清空导致停摆）。
     */
    public synchronized void reload() {
        Map<String, RcsInstanceEntity> loaded = new LinkedHashMap<>();
        try {
            List<RcsInstanceEntity> list = instanceMapper.selectList(
                    new LambdaQueryWrapper<RcsInstanceEntity>()
                            .orderByAsc(RcsInstanceEntity::getSortNo)
                            .orderByAsc(RcsInstanceEntity::getId));
            if (list != null) {
                for (RcsInstanceEntity e : list) {
                    if (e == null || StrUtil.isBlank(e.getInstanceKey())) {
                        continue;
                    }
                    e.setInstanceKey(e.getInstanceKey().trim());
                    loaded.put(e.getInstanceKey(), e);
                }
            }
        } catch (Exception ex) {
            log.error("RCS 实例配置加载失败，保持原缓存（{} 条）: {}", cache.size(), ex.getMessage(), ex);
            return;
        }
        cache.clear();
        cache.putAll(loaded);
        if (loaded.isEmpty()) {
            log.warn("RCS 实例配置为空（t_rcs_instance 无数据）：运行期将没有实例可路由，请到「RCS 配置」页新增");
        }
        log.info("RCS 实例配置加载完成: {}", describe());
    }

    /** 缓存中的全部实例（页面列表用，按缓存顺序） */
    public synchronized List<RcsInstanceEntity> listAll() {
        return new ArrayList<>(cache.values());
    }

    /** 缓存中的实例实体；不存在返回 null */
    public synchronized RcsInstanceEntity get(String instanceKey) {
        return StrUtil.isBlank(instanceKey) ? null : cache.get(instanceKey.trim());
    }

    /** 缓存中的实例 key 集合（页面下拉、品类映射校验用，按缓存顺序） */
    public synchronized List<String> keys() {
        return new ArrayList<>(cache.keySet());
    }

    /** 是否存在该实例 key */
    public synchronized boolean keyExists(String instanceKey) {
        return get(instanceKey) != null;
    }

    /** 转为运行期只读描述符（供 {@link RcsInstanceRegistry} 构建路由表） */
    public synchronized List<RcsInstance> instances() {
        List<RcsInstance> list = new ArrayList<>(cache.size());
        for (RcsInstanceEntity e : cache.values()) {
            list.add(toInstance(e));
        }
        return list;
    }

    /** 缓存摘要（日志用） */
    public synchronized String describe() {
        StringBuilder sb = new StringBuilder();
        for (RcsInstanceEntity e : cache.values()) {
            sb.append(e.getInstanceKey())
              .append("(adapter=").append(StrUtil.blankToDefault(e.getAdapter(), DEFAULT_ADAPTER))
              .append(", enabled=").append(Boolean.TRUE.equals(e.getEnabled()))
              .append(", rcsAssign=").append(Boolean.TRUE.equals(e.getRcsAssign()))
              .append(", ").append(e.getIp()).append(':').append(e.getPort()).append(") ");
        }
        return sb.length() == 0 ? "<空>" : sb.toString();
    }

    // ────────────────────────── 写库（不刷新缓存） ──────────────────────────

    /**
     * 新增/更新实例（按 id 判定；新增时 instanceKey 唯一）。只写库，不刷新内存缓存。
     *
     * @return 落库后的实体（含自增 id）
     */
    @Transactional
    public RcsInstanceEntity save(RcsInstanceEntity form) {
        if (form == null) {
            throw new IllegalArgumentException("实例配置不能为空");
        }
        String key = form.getInstanceKey() == null ? "" : form.getInstanceKey().trim();
        if (key.isEmpty()) {
            throw new IllegalArgumentException("实例 key 不能为空");
        }
        if (!key.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new IllegalArgumentException("实例 key 仅支持字母/数字/下划线/短横线，长度 1~64");
        }
        form.setInstanceKey(key);
        if (StrUtil.isBlank(form.getAdapter())) {
            form.setAdapter(DEFAULT_ADAPTER);
        }
        if (StrUtil.isBlank(form.getCallbackPath())) {
            form.setCallbackPath(DEFAULT_CALLBACK);
        }
        if (form.getTimeoutMs() == null) {
            form.setTimeoutMs(DEFAULT_TIMEOUT_MS);
        }
        if (form.getEnabled() == null) {
            form.setEnabled(Boolean.FALSE);
        }
        if (form.getRcsAssign() == null) {
            form.setRcsAssign(Boolean.TRUE);
        }
        if (form.getSortNo() == null) {
            form.setSortNo(0);
        }

        if (form.getId() != null) {
            RcsInstanceEntity old = instanceMapper.selectById(form.getId());
            if (old == null) {
                throw new IllegalArgumentException("实例不存在或已被删除: id=" + form.getId());
            }
            RcsInstanceEntity byKey = findByKey(key);
            if (byKey != null && !byKey.getId().equals(form.getId())) {
                throw new IllegalArgumentException("实例 key 已存在: " + key);
            }
            instanceMapper.updateById(form);
        } else {
            if (findByKey(key) != null) {
                throw new IllegalArgumentException("实例 key 已存在: " + key);
            }
            form.setId(null);
            instanceMapper.insert(form);
        }
        log.info("RCS 实例配置已保存: key={}, enabled={}, {}:{}", key, form.getEnabled(),
                form.getIp(), form.getPort());
        return form;
    }

    /** 删除实例（只写库，不刷新缓存）。default 实例是路由兜底，禁止删除。 */
    @Transactional
    public void delete(String instanceKey) {
        String key = instanceKey == null ? "" : instanceKey.trim();
        if (key.isEmpty()) {
            throw new IllegalArgumentException("实例 key 不能为空");
        }
        if (DEFAULT_KEY.equals(key)) {
            throw new IllegalArgumentException("默认实例 default 是路由兜底，不允许删除（可将其停用）");
        }
        RcsInstanceEntity e = findByKey(key);
        if (e == null) {
            return;
        }
        instanceMapper.deleteById(e.getId());
        log.info("RCS 实例配置已删除: key={}", key);
    }

    // ────────────────────────── 内部 ──────────────────────────

    /** 直查库（写校验用，不受缓存影响） */
    private RcsInstanceEntity findByKey(String key) {
        List<RcsInstanceEntity> list = instanceMapper.selectList(
                new LambdaQueryWrapper<RcsInstanceEntity>().eq(RcsInstanceEntity::getInstanceKey, key));
        return list == null || list.isEmpty() ? null : list.get(0);
    }

    private RcsInstance toInstance(RcsInstanceEntity e) {
        return RcsInstance.builder()
                .key(e.getInstanceKey())
                .adapter(StrUtil.blankToDefault(e.getAdapter(), DEFAULT_ADAPTER))
                .ip(StrUtil.blankToDefault(e.getIp(), null))
                .port(e.getPort())
                .addOrderUrl(StrUtil.blankToDefault(e.getAddOrderUrl(), null))
                .cancelOrderUrl(StrUtil.blankToDefault(e.getCancelOrderUrl(), null))
                .timeOutMs(e.getTimeoutMs() != null ? e.getTimeoutMs() : DEFAULT_TIMEOUT_MS)
                .enabled(Boolean.TRUE.equals(e.getEnabled()))
                .rcsAssign(Boolean.TRUE.equals(e.getRcsAssign()))
                .callbackPath(StrUtil.blankToDefault(e.getCallbackPath(), DEFAULT_CALLBACK))
                .build();
    }
}
