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
 * <p><b>生效方式</b>：页面保存/删除写库成功后，由 {@code RcsConfigController} 立刻调用
 * {@link #reload()} 重建缓存<b>即时生效</b>（无需重启）；重载异常时仅告警，可再点
 * 「重载到内存」重试。</p>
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
    private static final int DEFAULT_TIMEOUT_MS = 3000;

    /**
     * 统一回调端点前缀（与 {@code RcsController} 的映射一致：{@code /rcs/callback/{instanceKey}}）。
     *
     * <p><b>注意不带 {@code /api}</b>：{@code /api} 只是前端与配置接口的前缀，RCS 是直连后端的
     * 外部系统，照抄带 {@code /api} 的地址会 404。</p>
     */
    public static final String CALLBACK_PREFIX = "/rcs/callback/";

    /** 存量 legacy 回调路径（独立端点，不经实例路由；default 实例可选保留以兼容老现场） */
    public static final String LEGACY_CALLBACK = "/rcsTaskResultBack";

    /**
     * 统一取卸货权限申请端点前缀（与 {@code RcsController} 的映射一致：
     * {@code /rcs/permission/{instanceKey}}，同样不带 {@code /api}）。
     */
    public static final String PERMISSION_PREFIX = "/rcs/permission/";

    /** 存量 legacy 权限申请路径（独立端点，不经实例路由；default 实例可选保留以兼容老现场） */
    public static final String LEGACY_PERMISSION = "/rcsLoadUnLoadPermission";

    /** 前端/配置接口前缀：入站路径里若误带会被规范化去掉 */
    private static final String API_PREFIX = "/api";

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

    /** 是否存在该实例 key（直查库，写校验用，不受缓存影响） */
    public boolean existsInDb(String instanceKey) {
        return StrUtil.isNotBlank(instanceKey) && findByKey(instanceKey.trim()) != null;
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
        String canonicalCallback = canonicalCallbackPath(key, form.getCallbackPath());
        if (canonicalCallback == null) {
            throw new IllegalArgumentException("回调路径不合法: " + form.getCallbackPath()
                    + "，本实例应为 " + defaultCallbackPath(key)
                    + (DEFAULT_KEY.equals(key) ? "（或兼容值 " + LEGACY_CALLBACK + "）" : ""));
        }
        form.setCallbackPath(canonicalCallback);
        String canonicalPermission = canonicalPermissionPath(key, form.getPermissionPath());
        if (canonicalPermission == null) {
            throw new IllegalArgumentException("权限申请路径不合法: " + form.getPermissionPath()
                    + "，本实例应为 " + defaultPermissionPath(key)
                    + (DEFAULT_KEY.equals(key) ? "（或兼容值 " + LEGACY_PERMISSION + "）" : ""));
        }
        form.setPermissionPath(canonicalPermission);
        if (form.getCallbackToken() != null) {
            form.setCallbackToken(StrUtil.trim(form.getCallbackToken()));
        }
        form.setExtraHeaders(StrUtil.trimToNull(form.getExtraHeaders()));
        validateExtraHeaders(form.getExtraHeaders());
        form.setContentType(StrUtil.trimToNull(form.getContentType()));
        form.setCallbackIpWhitelist(StrUtil.trimToNull(form.getCallbackIpWhitelist()));
        form.setCallbackResponseBody(StrUtil.trimToNull(form.getCallbackResponseBody()));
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
                .callbackPath(callbackPathOf(e))
                .permissionPath(permissionPathOf(e))
                .callbackToken(StrUtil.blankToDefault(e.getCallbackToken(), null))
                .resumeUrl(StrUtil.blankToDefault(e.getResumeUrl(), null))
                .pauseUrl(StrUtil.blankToDefault(e.getPauseUrl(), null))
                .extraHeaders(StrUtil.blankToDefault(e.getExtraHeaders(), null))
                .contentType(StrUtil.blankToDefault(e.getContentType(), null))
                .callbackIpWhitelist(StrUtil.blankToDefault(e.getCallbackIpWhitelist(), null))
                .callbackResponseBody(StrUtil.blankToDefault(e.getCallbackResponseBody(), null))
                .build();
    }

    // ────────────────────────── 入站路径（回调 / 权限申请，生产口径统一） ──────────────────────────

    /** 实例标准回调路径：{@code /rcs/callback/{instanceKey}}（与 RcsController 映射一致，不带 /api） */
    public static String defaultCallbackPath(String instanceKey) {
        return CALLBACK_PREFIX + instanceKey;
    }

    /** 实例标准权限申请路径：{@code /rcs/permission/{instanceKey}}（与 RcsController 映射一致，不带 /api） */
    public static String defaultPermissionPath(String instanceKey) {
        return PERMISSION_PREFIX + instanceKey;
    }

    /**
     * 把回调路径规范化到标准形式；非法返回 {@code null}。
     *
     * <p>合法形式：{@code /rcs/callback/{instanceKey}}（容错：可误带 {@code /api} 前缀与结尾斜杠）；
     * {@code default} 实例另允许存量 legacy 路径 {@link #LEGACY_CALLBACK}。</p>
     */
    private static String canonicalCallbackPath(String instanceKey, String raw) {
        return canonicalInboundPath(instanceKey, raw, defaultCallbackPath(instanceKey), LEGACY_CALLBACK);
    }

    /**
     * 把权限申请路径规范化到标准形式；非法返回 {@code null}。
     *
     * <p>合法形式：{@code /rcs/permission/{instanceKey}}（容错同上）；
     * {@code default} 实例另允许存量 legacy 路径 {@link #LEGACY_PERMISSION}。</p>
     */
    private static String canonicalPermissionPath(String instanceKey, String raw) {
        return canonicalInboundPath(instanceKey, raw, defaultPermissionPath(instanceKey), LEGACY_PERMISSION);
    }

    /**
     * 入站路径规范化（回调 / 权限申请共用）。
     *
     * <p>空值取标准路径 {@code standard}；容错误带的 {@code /api} 前缀与结尾斜杠；
     * 仅标准路径与（{@code default} 实例的）legacy 路径 {@code legacy} 合法，其余返回 {@code null}。</p>
     */
    private static String canonicalInboundPath(String instanceKey, String raw, String standard, String legacy) {
        String path = StrUtil.trim(raw);
        if (StrUtil.isBlank(path)) {
            return standard;
        }
        if (path.startsWith(API_PREFIX + "/")) {
            path = path.substring(API_PREFIX.length());
        }
        while (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        if (standard.equals(path)) {
            return path;
        }
        if (DEFAULT_KEY.equals(instanceKey) && legacy.equals(path)) {
            return path;
        }
        return null;
    }

    /**
     * 校验出站自定义请求头格式：每行一条 {@code key: value}。
     *
     * <p>允许空行与 {@code #} 注释行；非法行直接抛异常由页面提示，避免运行期静默丢失。</p>
     */
    private static void validateExtraHeaders(String raw) {
        if (StrUtil.isBlank(raw)) {
            return;
        }
        int lineNo = 0;
        for (String line : raw.split("\\r?\\n")) {
            lineNo++;
            String s = line.trim();
            if (s.isEmpty() || s.startsWith("#")) {
                continue;
            }
            int idx = s.indexOf(':');
            if (idx <= 0 || StrUtil.isBlank(s.substring(0, idx))) {
                throw new IllegalArgumentException("自定义请求头第 " + lineNo + " 行格式不合法（应为 key: value）: " + s);
            }
        }
    }

    /** 加载期取回调路径：非法不阻断启动，回落标准路径并告警（页面上仍可看到并修正） */
    private static String callbackPathOf(RcsInstanceEntity e) {
        return inboundPathOf(e.getInstanceKey(), e.getCallbackPath(), "回调路径",
                defaultCallbackPath(e.getInstanceKey()), LEGACY_CALLBACK);
    }

    /** 加载期取权限申请路径：非法不阻断启动，回落标准路径并告警（页面上仍可看到并修正） */
    private static String permissionPathOf(RcsInstanceEntity e) {
        return inboundPathOf(e.getInstanceKey(), e.getPermissionPath(), "权限申请路径",
                defaultPermissionPath(e.getInstanceKey()), LEGACY_PERMISSION);
    }

    /** 加载期取入站路径（回调 / 权限申请共用）：非法不阻断启动，回落标准路径并告警 */
    private static String inboundPathOf(String instanceKey, String raw, String label,
                                        String standard, String legacy) {
        String canonical = canonicalInboundPath(instanceKey, raw, standard, legacy);
        if (canonical != null) {
            return canonical;
        }
        log.warn("实例 {} 的{} {} 不合法，已回落 {}（请到「RCS 配置」页修正）",
                instanceKey, label, raw, standard);
        return standard;
    }
}
