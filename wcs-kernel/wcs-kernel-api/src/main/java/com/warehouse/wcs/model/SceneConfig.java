package com.warehouse.wcs.model;

import com.warehouse.wcs.service.config.SceneSeedLoader;
import lombok.Builder;
import lombok.Value;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 仓库场景模型 — 运行时场景配置快照（不可变对象）
 *
 * 从 t_scene_config 表加载，在内存中作为不可变快照使用。
 * 切换场景时重新加载新快照。
 *
 * 线程安全：所有字段均为 final，通过 AtomicReference 保证引用替换原子性。
 * 只读使用，禁止通过 setter 修改已获取的快照实例。
 */
@Value
@Builder(toBuilder = true)
public class SceneConfig {

    /** 场景编码 */
    String sceneCode;

    /** 场景名称 */
    String sceneName;

    /** 场景描述 */
    String description;

    // ==================== AGV 能力 ====================

    /** 是否启用潜伏AGV */
    boolean latentEnabled;

    /** 是否启用搬运AGV */
    boolean carryEnabled;

    // ==================== 任务类型开关 ====================

    boolean inboundEnabled;
    boolean outboundEnabled;
    boolean moveEnabled;
    boolean replenishEnabled;

    // ==================== 策略链 ====================

    /** 入库策略链（按优先级从高到低） */
    @Builder.Default
    List<String> inboundStrategyChain = new ArrayList<>();

    /** 出库策略链 */
    @Builder.Default
    List<String> outboundStrategyChain = new ArrayList<>();

    /** 补空架策略链 */
    @Builder.Default
    List<String> replenishStrategyChain = new ArrayList<>();

    /** 移库策略链 */
    @Builder.Default
    List<String> moveStrategyChain = new ArrayList<>();

    // ==================== 方向可配置化（新数据源，旧四列仅兼容） ====================

    /** 当前场景启用的方向编码 */
    @Builder.Default
    List<String> enabledDirections = new ArrayList<>();

    /** 方向编码 → 策略链名称列表 */
    @Builder.Default
    Map<String, List<String>> strategyChains = new LinkedHashMap<>();

    // ==================== 直运配置 ====================

    /** 直运巷道配置原始字符串，如 "(04),(03,1)" */
    @Builder.Default
    String directAisles = "";

    /** 是否全域直运 */
    boolean globalDirect;

    // ==================== 接驳位策略 ====================

    /** 接驳位策略枚举 */
    @Builder.Default
    DockStrategy dockStrategy = DockStrategy.NORMAL;

    /**
     * 是否无移动空架（固定支架模式）
     * <p>与 dockStrategy 正交：dockStrategy 描述接驳位机制（NORMAL/SKIP/NO_DOCK），
     * 本字段描述仓库是否存在"可移动空架"。固定支架仓库（接驳区支架常驻不动）为 true，
     * 绑定托盘时无需先绑定空架（FREE 直接绑定为 HAS_RACK_GOODS）。
     */
    @Builder.Default
    boolean noRackMode = false;

    // ==================== 失败补偿 ====================

    /**
     * 失败补偿模式。
     *
     * <p>步骤失败且货物仍在车上时：NONE=维持历史行为（立即回传 WMS，货留车上等人工）；
     * AUTO=自动下发反向搬运；MANUAL=挂起等人工决策。</p>
     */
    @Builder.Default
    CompensationMode compensationMode = CompensationMode.NONE;

    /**
     * 补偿落点：ORIGIN=退回原货位；ABNORMAL_AREA=送异常区；HOLD=原地待人工。
     *
     * <p>MANUAL 模式下该值为人工面板的默认推荐项，不自动执行。</p>
     */
    @Builder.Default
    CompensationTarget compensationTarget = CompensationTarget.ORIGIN;

    // ==================== 自动补空架 ====================

    boolean replenishAutoStart;
    @Builder.Default
    int replenishThreshold = 3;
    @Builder.Default
    int replenishIntervalSec = 30;

    // ==================== 蓄单池 ====================

    boolean orderPoolEnabled;
    @Builder.Default
    int accumulationSeconds = 300;
    @Builder.Default
    int maxActiveChannels = 1;
    /** 单巷道最大等待时间（分钟），超时强制切换 */
    @Builder.Default
    int maxWaitMinutes = 30;
    /** 编排失败重试间隔（毫秒） */
    @Builder.Default
    long retryIntervalMs = 3000L;
    /** 超时检查间隔（毫秒） */
    @Builder.Default
    long timeoutCheckIntervalMs = 30000L;

    // ==================== 巷道优先调度 ====================

    boolean aislePriorityEnabled;
    @Builder.Default
    long aislePriorityMaxWaitMs = 600_000L;

    // ==================== 热力巷道（v3.2 新增） ====================

    /** 是否启用热力巷道优先调度 */
    boolean hotAisleEnabled;
    /** 热力巷道白名单，如 "A01,A02,A03" */
    @Builder.Default
    String highPriorityAisles = "";
    /** 热力巷道排单优先级倍率，默认 2（热力巷道订单优先出池） */
    @Builder.Default
    int hotAisleBoostFactor = 2;

    // ==================== 任务流向规则（v3.3 配置化） ====================

    /**
     * 任务流向规则，JSON 格式，定义每种任务类型的源位/目标位区域映射。
     *
     * 示例：
     * {
     *   "INBOUND": {
     *     "sourceZones": ["INBOUND_BUFFER", "OUTBOUND_BUFFER"],
     *     "targetZone": "STORAGE",
     *     "sourceExpect": "HAS_RACK_GOODS",
     *     "targetExpect": "FREE",
     *     "taskLabels": {
     *       "INBOUND_BUFFER": "入库",
     *       "OUTBOUND_BUFFER": "余料回库"
     *     }
     *   },
     *   "OUTBOUND": {
     *     "sourceZone": "STORAGE",
     *     "targetZone": "OUTBOUND_BUFFER",
     *     "sourceExpect": "HAS_RACK_GOODS",
     *     "targetExpect": "FREE"
     *   },
     *   "REPLENISH": {
     *     "sourceZones": ["DOCK", "OUTBOUND_BUFFER"],
     *     "targetZone": "INBOUND_BUFFER",
     *     "sourceExpect": "HAS_RACK",
     *     "targetExpect": "FREE"
     *   },
     *   "MOVE": {
     *     "sourceZone": "STORAGE",
     *     "targetZone": "STORAGE",
     *     "sourceExpect": "HAS_RACK_GOODS",
     *     "targetExpect": "FREE"
     *   }
     * }
     */
    @Builder.Default
    String taskFlowRules = "{}";

    /**
     * 入库任务标签映射（根据源位 ZoneCode 决定标签），JSON 对象。
     * 如 {"INBOUND_BUFFER":"入库","OUTBOUND_BUFFER":"余料回库","LINE_SIDE_BUFFER":"线边入库"}
     */
    @Builder.Default
    String inboundTaskLabels = "{}";

    // ==================== 便捷判断方法（Lombok @Value 自动生成 isXxx()，这里仅提供复合判断） ====================

    /** 是否仅使用潜伏AGV */
    public boolean isLatentOnly() {
        return latentEnabled && !carryEnabled;
    }

    /** 是否仅使用搬运AGV */
    public boolean isCarryOnly() {
        return carryEnabled && !latentEnabled;
    }

    /** 是否跳过接驳位 */
    public boolean isSkipDock() {
        return dockStrategy.isSkipDock();
    }

    /** 是否无接驳位 */
    public boolean isNoDock() {
        return dockStrategy.isNoDock();
    }

    /** 是否正常使用接驳位 */
    public boolean isNormalDock() {
        return dockStrategy.isNormalDock();
    }

    /** 是否纯入库场景 */
    public boolean isInboundOnly() {
        return inboundEnabled && !outboundEnabled && !moveEnabled;
    }

    /** 是否纯出库场景 */
    public boolean isOutboundOnly() {
        return outboundEnabled && !inboundEnabled && !moveEnabled;
    }

    /** 场景是否允许指定方向（新列优先，旧四列兜底） */
    public boolean isDirectionEnabled(String directionCode) {
        if (directionCode == null || directionCode.trim().isEmpty()) {
            return false;
        }
        String code = directionCode.trim().toUpperCase(Locale.ROOT);
        if (enabledDirections != null && !enabledDirections.isEmpty()) {
            for (String enabled : enabledDirections) {
                if (code.equalsIgnoreCase(enabled)) {
                    return true;
                }
            }
            return false;
        }
        switch (code) {
            case "INBOUND": return inboundEnabled;
            case "OUTBOUND": return outboundEnabled;
            case "REPLENISH": return replenishEnabled;
            case "MOVE": return moveEnabled;
            default: return false;
        }
    }

    /** 指定方向的策略链（新 Map 优先，旧四链兜底） */
    public List<String> getStrategyChainFor(String directionCode) {
        String code = directionCode == null ? "" : directionCode.trim().toUpperCase(Locale.ROOT);
        if (strategyChains != null) {
            for (Map.Entry<String, List<String>> entry : strategyChains.entrySet()) {
                if (entry.getKey() != null && code.equalsIgnoreCase(entry.getKey().trim())) {
                    return entry.getValue() == null ? new ArrayList<>() : new ArrayList<>(entry.getValue());
                }
            }
        }
        switch (code) {
            case "INBOUND": return new ArrayList<>(inboundStrategyChain);
            case "OUTBOUND": return new ArrayList<>(outboundStrategyChain);
            case "REPLENISH": return new ArrayList<>(replenishStrategyChain);
            case "MOVE": return new ArrayList<>(moveStrategyChain);
            default: return new ArrayList<>();
        }
    }

    /**
     * 创建"待初始化"空白场景（产品框架化：无内置场景/策略，运行时降级用）
     *
     * 所有任务类型关闭、策略链为空，任何任务都会被拒绝，
     * 提示用户先在初始化向导中创建场景并上传策略。
     */
    public static SceneConfig empty() {
        return SceneConfig.builder()
                .sceneCode("PENDING_SETUP")
                .sceneName("待初始化")
                .description("系统尚未完成初始化：请在初始化向导中创建场景并上传策略")
                .latentEnabled(false)
                .carryEnabled(false)
                .inboundEnabled(false)
                .outboundEnabled(false)
                .moveEnabled(false)
                .replenishEnabled(false)
                .directAisles("")
                .globalDirect(false)
                .dockStrategy(DockStrategy.NORMAL)
                .noRackMode(false)
                .replenishAutoStart(false)
                .replenishThreshold(3)
                .replenishIntervalSec(30)
                .orderPoolEnabled(false)
                .accumulationSeconds(300)
                .maxActiveChannels(1)
                .maxWaitMinutes(30)
                .retryIntervalMs(3000L)
                .timeoutCheckIntervalMs(30000L)
                .aislePriorityEnabled(false)
                .aislePriorityMaxWaitMs(600000L)
                .hotAisleEnabled(false)
                .highPriorityAisles("")
                .hotAisleBoostFactor(2)
                .taskFlowRules(SceneSeedLoader.getDefaultTaskFlowRules())
                .inboundTaskLabels(SceneSeedLoader.getDefaultInboundTaskLabels())
                .build();
    }

}
