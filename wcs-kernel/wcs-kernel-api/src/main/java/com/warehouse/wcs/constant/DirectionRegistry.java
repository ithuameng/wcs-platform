package com.warehouse.wcs.constant;

import com.warehouse.wcs.spi.DirectionDefinition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 任务方向注册表 — 方向分发的唯一分发依据（Spring 单例）。
 *
 * <p>启动早期以内置方向兜底；DB 字典加载后由 {@link #loadFromDatabase(List)} 整体替换快照。
 * 查询方法返回不可变快照，避免调用方修改运行期字典。</p>
 *
 * <p>本类不扫描注册：默认实例由内核装配层提供（{@code @ConditionalOnMissingBean}），
 * 宿主可自行提供同名 Bean 替换方向字典来源。</p>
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

    private final Map<String, TaskDirection> directions = new ConcurrentHashMap<>();

    public DirectionRegistry() {
        register(new TaskDirection(INBOUND, "入库", true, true, true, false, 10));
        register(new TaskDirection(OUTBOUND, "出库", true, true, false, true, 20));
        register(new TaskDirection(REPLENISH, "补空架", false, false, false, false, 30));
        register(new TaskDirection(MOVE, "移库", true, true, true, false, 40));
        register(new TaskDirection(LIFO_OUTBOUND, "地堆出库", true, true, false,
                false, false, DirectionAisleSource.NONE, false, 50, true,
                "地堆出库：遮挡链拆解"));
        register(new TaskDirection(LIFO_MOVE, "地堆移库", true, true, false,
                true, false, DirectionAisleSource.NONE, false, 60, true,
                "地堆移库：遮挡链拆解"));
        register(new TaskDirection(LIFO_INBOUND, "地堆入库", true, true, false,
                true, false, DirectionAisleSource.NONE, false, 70, true,
                "地堆入库：遮挡链拆解"));
    }

    /** 由 DB 全量字典整体替换内存快照；空字典时保留内置兜底。 */
    public synchronized void loadFromDatabase(List<? extends DirectionDefinition> definitions) {
        if (definitions == null || definitions.isEmpty()) {
            log.warn("[方向注册表] 方向字典为空，保留内置方向兜底");
            return;
        }
        directions.clear();
        for (DirectionDefinition e : definitions) {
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
        log.info("[方向注册表] 已从方向字典加载 {} 个启用方向", directions.size());
    }

    public synchronized void register(TaskDirection direction) {
        if (direction == null) {
            throw new IllegalArgumentException("direction 不能为 null");
        }
        directions.put(direction.getCode(), direction);
    }

    public TaskDirection get(String code) {
        if (code == null) {
            return null;
        }
        return directions.get(code.trim().toUpperCase(Locale.ROOT));
    }

    public TaskDirection require(String code) {
        TaskDirection d = get(code);
        if (d == null || !d.isEnabled()) {
            throw new IllegalArgumentException("未知或已禁用的任务方向: " + code);
        }
        return d;
    }

    public boolean exists(String code) {
        return get(code) != null;
    }

    public synchronized List<TaskDirection> all() {
        List<TaskDirection> list = new ArrayList<>(directions.values());
        list.sort(Comparator.comparingInt(TaskDirection::getResolveOrder));
        return List.copyOf(list);
    }

    /** 参与区域自动判定的方向（按 resolveOrder 升序） */
    public List<TaskDirection> wmsResolvable() {
        List<TaskDirection> list = new ArrayList<>();
        for (TaskDirection d : all()) {
            if (d.isAutoResolvable() && d.isEnabled()) {
                list.add(d);
            }
        }
        return List.copyOf(list);
    }

    /** 允许通过开放接口建单的方向 */
    public List<TaskDirection> apiCreatable() {
        List<TaskDirection> list = new ArrayList<>();
        for (TaskDirection d : all()) {
            if (d.isApiCreatable() && d.isEnabled()) {
                list.add(d);
            }
        }
        return List.copyOf(list);
    }

    public List<String> supportedCodes() {
        List<String> codes = new ArrayList<>();
        for (TaskDirection d : all()) {
            codes.add(d.getCode());
        }
        return List.copyOf(codes);
    }

    public String normalize(String value) {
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

    public boolean matchesCode(String value, String code) {
        if (value == null || value.trim().isEmpty()) {
            return false;
        }
        String normalized = normalize(value);
        return normalized != null && normalized.equals(get(code) != null
                ? get(code).getCode() : code);
    }
}
