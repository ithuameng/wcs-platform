package com.warehouse.wcs.constant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 任务方向注册表 — 方向泛化的唯一分发依据。
 *
 * <p>替代散落各处的 switch/equals 硬编码（OpsTaskController、WmsTaskTypeResolver、
 * TaskFlowRules.getRule、OrderPoolOrchestrator、PooledOrder.isXxx 等），
 * 使新增任务方向从"改 6 处后端硬编码"降为"注册 1 条 + 提供 1 个编排实现"。</p>
 *
 * <p>内置方向在静态块注册；宿主项目可在启动早期通过 {@link #register} 追加自定义方向。
 * 所有查询方法返回不可变快照，注册表本身线程安全。</p>
 *
 * <p>注意：方向注册只解决"分发与元数据"；一个新方向要真正跑通，还需要：
 * ① taskFlowRules JSON 中添加对应方向的流向规则键；
 * ② 提供该方向的策略链存储与 {@code DirectionPlanBuilder} 编排实现；
 * ③ 如需 WMS 自动判定，置 {@code wmsResolvable=true} 并配置流向规则。</p>
 */
public final class DirectionRegistry {

    private static final Logger log = LoggerFactory.getLogger(DirectionRegistry.class);

    // ==================== 内置方向编码常量 ====================

    public static final String INBOUND = "INBOUND";
    public static final String OUTBOUND = "OUTBOUND";
    public static final String REPLENISH = "REPLENISH";
    public static final String MOVE = "MOVE";

    private static final Map<String, TaskDirection> DIRECTIONS = new ConcurrentHashMap<>();

    static {
        //                                   code        展示名      可手工建单  WMS判定  必填toCode 支持自动目标  判定优先级
        register(new TaskDirection(INBOUND,  "入库",     true,      true,    true,      false,       10));
        register(new TaskDirection(OUTBOUND, "出库",     true,      true,    false,     true,        20));
        register(new TaskDirection(REPLENISH,"补空架",   false,     false,   false,     false,       30));
        register(new TaskDirection(MOVE,     "移库",     true,      true,    true,      false,       40));
    }

    private DirectionRegistry() {
    }

    // ==================== 注册 ====================

    /**
     * 注册（或覆盖）一个任务方向。code 会统一转为大写。
     * 内置方向在类加载时注册，宿主项目可在启动早期追加自定义方向。
     */
    public static synchronized void register(TaskDirection direction) {
        if (direction == null) {
            throw new IllegalArgumentException("direction 不能为 null");
        }
        TaskDirection old = DIRECTIONS.put(direction.getCode(), direction);
        if (old != null) {
            log.warn("任务方向 {} 已被覆盖注册: {} → {}", direction.getCode(), old, direction);
        } else {
            log.info("注册任务方向: {}", direction);
        }
    }

    // ==================== 查询 ====================

    /** 按编码查找方向（忽略大小写），未注册返回 null */
    public static TaskDirection get(String code) {
        if (code == null) {
            return null;
        }
        return DIRECTIONS.get(code.trim().toUpperCase(Locale.ROOT));
    }

    /** 方向是否已注册 */
    public static boolean exists(String code) {
        return get(code) != null;
    }

    /** 全部已注册方向（按 resolveOrder 升序的不可变快照） */
    public static synchronized List<TaskDirection> all() {
        List<TaskDirection> list = new ArrayList<>(DIRECTIONS.values());
        list.sort(Comparator.comparingInt(TaskDirection::getResolveOrder));
        return list;
    }

    /** 参与 WMS 流向判定的方向（按 resolveOrder 升序） */
    public static List<TaskDirection> wmsResolvable() {
        List<TaskDirection> list = new ArrayList<>();
        for (TaskDirection d : all()) {
            if (d.isWmsResolvable()) {
                list.add(d);
            }
        }
        return list;
    }

    /** 已注册方向编码快照（按 resolveOrder 升序） */
    public static List<String> supportedCodes() {
        List<String> codes = new ArrayList<>();
        for (TaskDirection d : all()) {
            codes.add(d.getCode());
        }
        return codes;
    }

    // ==================== 兼容历史数据的匹配 ====================

    /**
     * 将任意历史取值（方向编码或展示名，如 "INBOUND"/"入库"/"跨区补空架"）
     * 归一化为注册表方向编码；无法识别返回 null。
     *
     * <p>编码精确匹配（忽略大小写）优先，其次按展示名包含匹配
     * （兼容 PooledOrder 旧版 {@code contains("入库")} 语义与 "跨区补空架" 这类前缀变体）。</p>
     */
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

    /**
     * 判断 value 是否指向指定方向（编码精确匹配或展示名包含匹配）。
     * 替代 {@code "INBOUND".equals(x) || x.contains("入库")} 形式的硬编码。
     */
    public static boolean matchesCode(String value, String code) {
        if (value == null || value.trim().isEmpty()) {
            return false;
        }
        String normalized = normalize(value);
        return normalized != null && normalized.equals(get(code) != null
                ? get(code).getCode() : code);
    }
}
