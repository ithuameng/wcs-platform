package com.warehouse.wcs.service.orchestration.graph;

import com.warehouse.wcs.model.AisleDockConfig;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.config.spi.AisleDockProvider;
import com.warehouse.wcs.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 编排期资源搜索 —— {@code TARGET_SEARCH} 节点在策略 {@code build()} 阶段的落地实现。
 *
 * <p>语义与手写 Java 策略完全一致：在编排期（而不是步骤执行期）调用
 * {@link PositionService} 的 {@code findAndLock*} 找到中间库位（接驳位 / 缓存位 / 空架位）
 * 并原子锁定，随后把位置编码回填成 {@code $变量}，供后续步骤的 from/to 引用。</p>
 *
 * <p>因此资源搜索<b>不产出步骤</b>：它只是把「还没定下来的位置」变成「已定下来的位置」。</p>
 *
 * <p>规则链（多级降级）：{@code rules} 按顺序依次尝试，首个命中即停止，全部未命中则整条策略失败，
 * 由编排器让位给链上的下一条策略。</p>
 *
 * @see PlanGraphCompiler
 */
public final class PositionSearch {

    private static final Logger log = LoggerFactory.getLogger(PositionSearch.class);

    // ==================== 搜索算法（与 PositionService 的 findAndLock* 一一对应） ====================

    /** 首个可用（不限巷道 / 不限排） */
    public static final String ANY = "ANY";
    /** 同巷道不限排 */
    public static final String SAME_AISLE = "SAME_AISLE";
    /** 同巷道同排优先，找不到再跨排 */
    public static final String SAME_ROW = "SAME_ROW";
    /** 仅同巷道同排，不跨排降级 */
    public static final String EXACT_ROW = "EXACT_ROW";
    /** 从目标巷道向两侧扩散找最近巷道 */
    public static final String NEAREST_AISLE = "NEAREST_AISLE";
    /** 编码升序（缓存区等无巷道约束场景） */
    public static final String CODE_ASC = "CODE_ASC";
    /** 巷道降序 + 编码降序（补空架：优先取最远巷道的空架） */
    public static final String CODE_DESC = "CODE_DESC";
    /** 只在指定编码列表中按顺序查找 */
    public static final String DESIGNATED = "DESIGNATED";
    /**
     * 接驳位配置驱动搜索：按巷道接驳位配置自动选择搜索方式（与手写策略的三级模式完全一致）。
     *
     * <ul>
     *   <li>排级模式（该方向配了 {@code *DockCodesByRow}）：该排有指定编码 → 指定编码查找；
     *       该排未配 → 仅同巷道同排查找（不跨排）</li>
     *   <li>巷道级模式（该方向 {@code is*Active()}）：在该方向的巷道级指定编码中查找</li>
     *   <li>无任何配置：仅同巷道同排查找（不跨排）</li>
     * </ul>
     *
     * <p>{@code role} 指定方向角色（INBOUND / OUTBOUND），缺省时取运行期变量 {@code $direction}。
     * 巷道与排号取编排上下文的存储巷道/排号，不需要在规则里填写。</p>
     */
    public static final String AISLE_DOCK_CONFIG = "AISLE_DOCK_CONFIG";

    /** 方向角色：入库 */
    public static final String ROLE_INBOUND = "INBOUND";
    /** 方向角色：出库 */
    public static final String ROLE_OUTBOUND = "OUTBOUND";

    /** 一条搜索规则 = 一次 findAndLock 尝试（规则级 zone/state 可覆盖节点级，用于跨库区降级） */
    public static final class Rule {

        public final String algo;
        public final String aisle;
        public final Integer rowNo;
        public final Set<String> codes;
        /** 方向角色（{@link #AISLE_DOCK_CONFIG} 专用）：INBOUND / OUTBOUND */
        public final String role;
        /** 规则级库区覆盖（null = 用节点级 zoneType） */
        public final ZoneType zone;
        /** 规则级状态覆盖（null = 用节点级 expectState） */
        public final PositionState state;

        public Rule(String algo, String aisle, Integer rowNo, Set<String> codes) {
            this(algo, aisle, rowNo, null, codes);
        }

        public Rule(String algo, String aisle, Integer rowNo, String role, Set<String> codes) {
            this(algo, aisle, rowNo, role, null, null, codes);
        }

        public Rule(String algo, String aisle, Integer rowNo, String role,
                    ZoneType zone, PositionState state, Set<String> codes) {
            this.algo = algo == null || algo.trim().isEmpty() ? ANY : algo.trim().toUpperCase(Locale.ROOT);
            this.aisle = aisle;
            this.rowNo = rowNo;
            this.role = normalizeRole(role);
            this.zone = zone;
            this.state = state;
            this.codes = codes;
        }

        /** 是否入库方向角色；null 表示未指定 */
        public Boolean inbound() {
            if (ROLE_INBOUND.equals(role)) {
                return Boolean.TRUE;
            }
            if (ROLE_OUTBOUND.equals(role)) {
                return Boolean.FALSE;
            }
            return null;
        }

        /** 人话描述，用于日志与编排追踪 */
        public String describe() {
            StringBuilder sb = new StringBuilder(algo);
            if (role != null) {
                sb.append('(').append(role).append(')');
            }
            if (aisle != null) {
                sb.append(" 巷道=").append(aisle);
            }
            if (rowNo != null) {
                sb.append(" 排=").append(rowNo);
            }
            if (codes != null && !codes.isEmpty()) {
                sb.append(" 指定=").append(codes);
            }
            if (zone != null) {
                sb.append(" 库区=").append(zone.getCode());
            }
            if (state != null) {
                sb.append(" 状态=").append(state.name());
            }
            return sb.toString();
        }
    }

    /** 角色归一化：兼容 IN / OUT / 大小写差异 */
    public static String normalizeRole(String role) {
        String t = role == null ? null : role.trim().toUpperCase(Locale.ROOT);
        if (t == null || t.isEmpty()) {
            return null;
        }
        if (ROLE_INBOUND.equals(t) || "IN".equals(t)) {
            return ROLE_INBOUND;
        }
        if (ROLE_OUTBOUND.equals(t) || "OUT".equals(t)) {
            return ROLE_OUTBOUND;
        }
        return t;
    }

    // ==================== 实例 ====================

    private final PositionService ps;
    private final String taskNo;
    private final boolean execute;
    /** 接驳位配置提供者（AISLE_DOCK_CONFIG 规则使用，可为 null） */
    private final AisleDockProvider aisleDockProvider;
    /** 当前存储巷道（AISLE_DOCK_CONFIG 规则使用） */
    private final String aisleCode;
    /** 当前存储排号（AISLE_DOCK_CONFIG 规则使用，可为 null） */
    private final Integer rowNo;

    /** 已锁定位置（按锁定顺序，用于失败回滚） */
    private final List<String> lockedCodes = new ArrayList<>();
    private final List<PositionState> lockedPreStates = new ArrayList<>();

    private PositionSearch(PositionService ps, String taskNo, boolean execute,
                           AisleDockProvider aisleDockProvider, String aisleCode, Integer rowNo) {
        this.ps = ps;
        this.taskNo = taskNo;
        this.execute = execute && ps != null;
        this.aisleDockProvider = aisleDockProvider;
        this.aisleCode = aisleCode;
        this.rowNo = rowNo;
    }

    /**
     * 真实编排：会查库并锁定位置。
     *
     * @param ps     位置服务（null 时自动退化为预览，不查库不锁位）
     * @param taskNo 任务号（作为锁定 token，回滚时须一致）
     */
    public static PositionSearch of(PositionService ps, String taskNo) {
        return new PositionSearch(ps, taskNo, true, null, null, null);
    }

    /**
     * 真实编排（含接驳位配置上下文，支持 {@link #AISLE_DOCK_CONFIG} 规则）。
     *
     * @param aisleDockProvider 接驳位配置提供者，可为 null（此时 AISLE_DOCK_CONFIG 规则搜不到）
     * @param aisleCode         当前存储巷道
     * @param rowNo             当前存储排号，可为 null
     */
    public static PositionSearch of(PositionService ps, String taskNo, AisleDockProvider aisleDockProvider,
                                    String aisleCode, Integer rowNo) {
        return new PositionSearch(ps, taskNo, true, aisleDockProvider, aisleCode, rowNo);
    }

    /** 编译预览：只解析结构，不查库、不锁位（位置以占位值参与预演） */
    public static PositionSearch preview() {
        return new PositionSearch(null, null, false, null, null, null);
    }

    /** 是否真正执行搜索（false = 编译预览） */
    public boolean isExecute() {
        return execute;
    }

    /** 本次编排已锁定的位置数量 */
    public int lockedCount() {
        return lockedCodes.size();
    }

    /** 本次编排已锁定的位置编码（按锁定顺序） */
    public List<String> lockedCodes() {
        return new ArrayList<>(lockedCodes);
    }

    /**
     * 按规则链顺序搜索并锁定，首个命中即返回。
     *
     * @param zone     目标库区
     * @param state    候选状态
     * @param rules    搜索规则链（多级降级，不可为空）
     * @param excludes 排除的库位编码（每条规则都生效，可为 null）
     * @return 命中的库位；全部未命中或预览模式返回 null
     */
    public Position search(ZoneType zone, PositionState state, List<Rule> rules, Set<String> excludes) {
        if (!execute || zone == null || state == null || rules == null || rules.isEmpty()) {
            return null;
        }
        for (Rule rule : rules) {
            ZoneType ruleZone = rule.zone != null ? rule.zone : zone;
            PositionState ruleState = rule.state != null ? rule.state : state;
            Position hit = apply(ruleZone, ruleState, rule, excludes);
            if (hit != null) {
                // casLock 成功后 preLockState 必为锁定前的真实状态；兜底用期望状态（CAS 语义保证两者相等）
                PositionState pre = hit.getPreLockState() != null ? hit.getPreLockState() : ruleState;
                lockedCodes.add(hit.getPositionCode());
                lockedPreStates.add(pre);
                log.info("资源搜索命中: task={} {} {} → {} (规则:{})",
                        taskNo, ruleZone.getDesc(), ruleState.name(), hit.getPositionCode(), rule.describe());
                return hit;
            }
        }
        log.warn("资源搜索全部未命中: task={} {} {} 已尝试 {} 条规则 {}",
                taskNo, zone.getDesc(), state.name(), rules.size(), describe(rules));
        return null;
    }

    /**
     * 编排期预锁「步骤链上的固定编码位置」（from/to 直接写死的中间交接位，如接驳位）。
     *
     * <p>并行分叉（{@code PARALLEL_FORK}）接力场景下，生产侧步骤（如潜伏车送空架到接驳位）
     * 与消费侧步骤（如叉车从接驳位取货）会同批下发。若交接位未在编排期预锁，消费侧步骤
     * 执行期的期望状态校验会因交接位仍是 FREE 而直接判 FAILED（而非等待）。</p>
     *
     * <p>预锁后位置为 LOCKED + lockedByTask=taskNo，执行期校验走「本任务可重入」放行；
     * 真正的「货是否到位」由 RCS 权限申请接口按 preLockState 把关，实现两种车的接力同步。</p>
     *
     * <p>已由本任务锁定的位置（首尾位、资源搜索位）幂等跳过。</p>
     *
     * @param code        位置编码
     * @param expectState 期望的锁前状态；为 null 表示该位无需 CAS 锁定（如存储区），直接跳过
     * @return true=已锁定 / 本任务已持有 / 无需锁定；false=被其他任务占用或状态不符
     */
    public boolean lockFixed(String code, PositionState expectState) {
        if (!execute || code == null || code.trim().isEmpty() || expectState == null) {
            return true;
        }
        if (lockedCodes.contains(code)) {
            return true;
        }
        if (!ps.lockPosition(code, expectState, taskNo)) {
            return false;
        }
        Position p = ps.getPosition(code);
        PositionState pre = (p != null && p.getPreLockState() != null) ? p.getPreLockState() : expectState;
        lockedCodes.add(code);
        lockedPreStates.add(pre);
        log.info("并行分支交接位预锁: task={} {} → {} (期望分量 {})",
                taskNo, code, pre.name(), expectState.name());
        return true;
    }

    /**
     * 释放本次编排已锁定的全部位置（逆序回滚到加锁前状态）。
     *
     * <p>用于「编译失败」与「守卫不通过让位」两条路径，避免编排未产出计划却长期占位。</p>
     *
     * @return 实际释放成功的位置数
     */
    public int releaseAll() {
        int released = 0;
        for (int i = lockedCodes.size() - 1; i >= 0; i--) {
            PositionState pre = lockedPreStates.get(i);
            if (pre == null) {
                continue;
            }
            if (ps.unlockPosition(lockedCodes.get(i), pre, taskNo)) {
                released++;
            }
        }
        if (released > 0) {
            log.info("资源搜索回滚释放 {} 个位置: task={} {}", released, taskNo, lockedCodes);
        }
        lockedCodes.clear();
        lockedPreStates.clear();
        return released;
    }

    private Position apply(ZoneType zone, PositionState state, Rule rule, Set<String> excludes) {
        switch (rule.algo) {
            case CODE_ASC:
                return ps.findAndLockByCodeAscending(zone, state, taskNo, excludes);
            case CODE_DESC:
                return ps.findAndLockByCodeDescending(zone, state, taskNo, excludes);
            case DESIGNATED:
                return ps.findAndLockInDesignatedCodes(zone, state, taskNo, rule.codes);
            case NEAREST_AISLE:
                return ps.findAndLockInNearestAisle(zone, state, rule.aisle, taskNo, excludes);
            case SAME_ROW:
                return ps.findAndLockByAisleAndRow(zone, state, taskNo, rule.aisle, rule.rowNo, excludes);
            case EXACT_ROW:
                return ps.findAndLockExactRow(zone, state, taskNo, rule.aisle, rule.rowNo, excludes);
            case SAME_AISLE:
                return ps.findAndLockExcluding(zone, state, taskNo, excludes, rule.aisle);
            case AISLE_DOCK_CONFIG:
                return applyAisleDockConfig(zone, state, rule, excludes);
            case ANY:
            default:
                return ps.findAndLockExcluding(zone, state, taskNo, excludes, rule.aisle);
        }
    }

    /**
     * 接驳位配置驱动搜索：与手写策略的三级模式保持一致。
     *
     * <ol>
     *   <li>该方向配了排级接驳位：本排有指定编码 → 指定编码查找；本排未配 → 同巷道同排查找（不跨排）</li>
     *   <li>该方向巷道级接驳位有效 → 在巷道级指定编码中查找</li>
     *   <li>无配置 → 同巷道同排查找（不跨排，找不到由蓄单池重试兜底）</li>
     * </ol>
     */
    private Position applyAisleDockConfig(ZoneType zone, PositionState state, Rule rule, Set<String> excludes) {
        Boolean inbound = rule.inbound();
        if (inbound == null) {
            log.warn("接驳位配置搜索未指定方向角色(role): task={} {}", taskNo, rule.describe());
            return null;
        }
        if (aisleDockProvider == null) {
            log.warn("接驳位配置搜索需要 AisleDockProvider，当前编排未注入: task={} {}", taskNo, rule.describe());
            return null;
        }
        AisleDockConfig cfg = aisleDockProvider.getByAisle(aisleCode);
        boolean rowLevel = cfg != null
                && (inbound ? cfg.hasInboundRowLevelConfig() : cfg.hasOutboundRowLevelConfig());
        if (rowLevel) {
            Set<String> codes = inbound ? cfg.getInboundDockCodesForRow(rowNo) : cfg.getOutboundDockCodesForRow(rowNo);
            if (codes != null && !codes.isEmpty()) {
                log.info("接驳位排级指定查找: task={} 方向={} 巷道={} 排={} 指定={}",
                        taskNo, rule.role, aisleCode, rowNo, codes);
                return ps.findAndLockInDesignatedCodes(zone, state, taskNo, codes);
            }
            log.info("接驳位排级模式(本排未配指定)，同排查找: task={} 巷道={} 排={}", taskNo, aisleCode, rowNo);
            return ps.findAndLockExactRow(zone, state, taskNo, aisleCode, rowNo, excludes);
        }
        boolean active = cfg != null && (inbound ? cfg.isInboundActive() : cfg.isOutboundActive());
        if (active) {
            Set<String> codes = inbound ? cfg.getInboundDockCodes() : cfg.getOutboundDockCodes();
            if (codes != null && !codes.isEmpty()) {
                log.info("接驳位巷道级指定查找: task={} 方向={} 巷道={} 指定={}",
                        taskNo, rule.role, aisleCode, codes);
                return ps.findAndLockInDesignatedCodes(zone, state, taskNo, codes);
            }
        }
        log.info("接驳位无配置，同排查找: task={} 巷道={} 排={}", taskNo, aisleCode, rowNo);
        return ps.findAndLockExactRow(zone, state, taskNo, aisleCode, rowNo, excludes);
    }

    private static String describe(List<Rule> rules) {
        List<String> parts = new ArrayList<>();
        for (Rule r : rules) {
            parts.add(r.describe());
        }
        return parts.toString();
    }

    /** 解析规则链占位：未知算法原样保留，由 {@link Rule} 兜底为 ANY */
    public static Set<String> newCodeSet(String... codes) {
        Set<String> set = new LinkedHashSet<>();
        if (codes != null) {
            for (String c : codes) {
                if (c != null && !c.trim().isEmpty()) {
                    set.add(c.trim());
                }
            }
        }
        return set;
    }
}
