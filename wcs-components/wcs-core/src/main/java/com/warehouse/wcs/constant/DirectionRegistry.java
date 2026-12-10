package com.warehouse.wcs.constant;

import com.warehouse.wcs.entity.DirectionEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 任务方向注册表 — 方向分发的唯一分发依据。
 *
 * <p>启动早期以内置四方向兜底；{@link #loadFromDatabase(List)} 被 DirectionBootstrap
 * 调用后，t_direction 表成为唯一来源。所有查询方法返回不可变快照。</p>
 */
public final class DirectionRegistry {

    private static final Logger log = LoggerFactory.getLogger(DirectionRegistry.class);

    public static final String INBOUND = "INBOUND";
    public static final String OUTBOUND = "OUTBOUND";
    public static final String REPLENISH = "REPLENISH";
    public static final String MOVE = "MOVE";
    /** LIFO 倒库链方向（P2）：WMS 只传最终动作，WCS 拆解倒库链 */
    public static final String LIFO_OUTBOUND = "LIFO_OUTBOUND";
    public static final String LIFO_MOVE = "LIFO_MOVE";
    public static final String LIFO_INBOUND = "LIFO_INBOUND";

    private static final Map<String, TaskDirection> DIRECTIONS = new ConcurrentHashMap<>();

    static {
        register(new TaskDirection(INBOUND,  "入库",     true,  true,  true,  false, 10));
        register(new TaskDirection(OUTBOUND, "出库",     true,  true,  false, true,  20));
        register(new TaskDirection(REPLENISH,"补空架",   false, false, false, false, 30));
        register(new TaskDirection(MOVE,     "移库",     true,  true,  true,  false, 40));
        // LIFO 倒库链方向：WMS 接口与运营页面均可建单，不参与区域自动判定，
        // 建单不走通用编排器（processLifoChain 直连 LifoChainPlanner）
        register(new TaskDirection(LIFO_OUTBOUND, "地堆出库", true, true, false,
                false, false, DirectionAisleSource.NONE, false, 50, true,
                "地堆出库：遮挡链拆解"));
        register(new TaskDirection(LIFO_MOVE,     "地堆移库", true, true, false,
                true,  false, DirectionAisleSource.NONE, false, 60, true,
                "地堆移库：遮挡链拆解"));
        register(new TaskDirection(LIFO_INBOUND,  "地堆入库", true, true, false,
                true,  false, DirectionAisleSource.NONE, false, 70, true,
                "地堆入库：遮挡链拆解"));
    }

    private DirectionRegistry() {
    }

    /**
     * 由 DB 全量字典整体替换内存快照。
     *
     * <p>仅当表内一条记录都没有（数据库未升级 / 表不存在）时才保留内置兜底，避免旧库不可用。
     * 注意：入参必须是「全量字典」——若传「已启用」子集，用户全部禁用时列表为空会被误判为空表，
     * 快照拒绝清空，禁用操作被静默回滚。</p>
     */
    public static synchronized void loadFromDatabase(List<DirectionEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            log.warn("[方向注册表] t_direction 为空，保留内置方向兜底");
            return;
        }
        DIRECTIONS.clear();
        for (DirectionEntity e : entities) {
            if (!Boolean.TRUE.equals(e.getEnabled())) {
                continue;
            }
            register(new TaskDirection(
                    e.getCode(), e.getDisplayName(),
                    Boolean.TRUE.equals(e.getUserCreatable()),
                    e.getApiCreatable() == null || Boolean.TRUE.equals(e.getApiCreatable()),
                    Boolean.TRUE.equals(e.getAutoResolvable())
                            || Boolean.TRUE.equals(e.getWmsResolvable()),
                    Boolean.TRUE.equals(e.getRequiresTargetCode()),
                    Boolean.TRUE.equals(e.getSupportsAutoTarget()),
                    DirectionAisleSource.fromOrDefault(e.getAisleSource()),
                    Boolean.TRUE.equals(e.getSupportsDirectAisle()),
                    e.getResolveOrder() == null ? 100 : e.getResolveOrder(),
                    true,
                    e.getDescription()));
        }
        log.info("[方向注册表] 已从数据库加载 {} 个启用方向", DIRECTIONS.size());
    }

    public static synchronized void register(TaskDirection direction) {
        if (direction == null) {
            throw new IllegalArgumentException("direction 不能为 null");
        }
        DIRECTIONS.put(direction.getCode(), direction);
    }

    public static TaskDirection get(String code) {
        if (code == null) {
            return null;
        }
        return DIRECTIONS.get(code.trim().toUpperCase(Locale.ROOT));
    }

    /** 按编码取方向，未注册或已禁用时抛异常 */
    public static TaskDirection require(String code) {
        TaskDirection d = get(code);
        if (d == null || !d.isEnabled()) {
            throw new IllegalArgumentException("未知或已禁用的任务方向: " + code);
        }
        return d;
    }

    public static boolean exists(String code) {
        return get(code) != null;
    }

    public static synchronized List<TaskDirection> all() {
        List<TaskDirection> list = new ArrayList<>(DIRECTIONS.values());
        list.sort(Comparator.comparingInt(TaskDirection::getResolveOrder));
        return list;
    }

    /** 参与区域自动判定的方向（按 resolveOrder 升序） */
    public static List<TaskDirection> wmsResolvable() {
        List<TaskDirection> list = new ArrayList<>();
        for (TaskDirection d : all()) {
            if (d.isAutoResolvable() && d.isEnabled()) {
                list.add(d);
            }
        }
        return list;
    }

    /** 允许通过开放接口建单的方向 */
    public static List<TaskDirection> apiCreatable() {
        List<TaskDirection> list = new ArrayList<>();
        for (TaskDirection d : all()) {
            if (d.isApiCreatable() && d.isEnabled()) {
                list.add(d);
            }
        }
        return list;
    }

    public static List<String> supportedCodes() {
        List<String> codes = new ArrayList<>();
        for (TaskDirection d : all()) {
            codes.add(d.getCode());
        }
        return codes;
    }

    public static String normalize(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String v = value.trim();
        TaskDirection exact = get(v);
        if (exact != null) {
            return exact.getCode();
        }
        for (TaskDirection d : all()) {
            if (d.getDisplayName() != null && !d.getDisplayName().isEmpty()
                    && v.contains(d.getDisplayName())) {
                return d.getCode();
            }
        }
        return null;
    }

    public static boolean matchesCode(String value, String code) {
        if (value == null || value.trim().isEmpty()) {
            return false;
        }
        String normalized = normalize(value);
        return normalized != null && normalized.equals(get(code) != null
                ? get(code).getCode() : code);
    }
}
