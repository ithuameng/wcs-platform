package com.warehouse.simulator.model;

import lombok.Builder;
import lombok.Value;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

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

    // ==================== 直运配置 ====================

    /** 直运巷道配置原始字符串，如 "(A04),(A03,1)" */
    @Builder.Default
    String directAisles = "";

    /** 是否全域直运 */
    boolean globalDirect;

    // ==================== 接驳位策略 ====================

    /** 接驳位策略枚举 */
    @Builder.Default
    DockStrategy dockStrategy = DockStrategy.NORMAL;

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

    // ==================== 默认常量 ====================

    /** 6种内置场景共享的默认任务流向规则 */
    public static final String DEFAULT_TASK_FLOW_RULES = "{" +
            "\"INBOUND\":{\"sourceZones\":[\"INBOUND_BUFFER\",\"OUTBOUND_BUFFER\",\"OUTBOUND_RACK_BUFFER\"],\"targetZone\":\"STORAGE\"," +
            "\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\"," +
            "\"taskLabels\":{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}}," +
            "\"OUTBOUND\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"OUTBOUND_BUFFER\"," +
            "\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\"," +
            "\"taskLabels\":{\"STORAGE\":\"出库\"}}," +
            "\"REPLENISH\":{\"sourceZones\":[\"DOCK\",\"OUTBOUND_BUFFER\"],\"targetZone\":\"INBOUND_BUFFER\"," +
            "\"sourceExpect\":\"HAS_RACK\",\"targetExpect\":\"FREE\"," +
            "\"taskLabels\":{\"DOCK\":\"跨区补空架\",\"OUTBOUND_BUFFER\":\"跨区补空架\"}}," +
            "\"MOVE\":{\"sourceZones\":[\"STORAGE\"],\"targetZone\":\"STORAGE\"," +
            "\"sourceExpect\":\"HAS_RACK_GOODS\",\"targetExpect\":\"FREE\"," +
            "\"taskLabels\":{\"STORAGE\":\"移库\"}}}";

    /** 6种内置场景共享的默认入库任务标签映射 */
    public static final String DEFAULT_INBOUND_TASK_LABELS = "{\"INBOUND_BUFFER\":\"入库\",\"OUTBOUND_BUFFER\":\"余料回库\",\"OUTBOUND_RACK_BUFFER\":\"余料回库\"}";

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

    /**
     * 创建"标准仓库"场景的默认配置
     */
    public static SceneConfig createStandard() {
        return SceneConfig.builder()
                .sceneCode("STANDARD")
                .sceneName("标准仓库")
                .description("标准AGV仓库：潜伏AGV+搬运AGV协作，接驳位两段式调度")
                .latentEnabled(true)
                .carryEnabled(true)
                .inboundEnabled(true)
                .outboundEnabled(true)
                .moveEnabled(true)
                .replenishEnabled(true)
                .inboundStrategyChain(Arrays.asList("NormalInboundStrategy", "InboundWithClearStrategy"))
                .outboundStrategyChain(Arrays.asList("NormalOutboundStrategy", "OutboundWithReplenishStrategy"))
                .replenishStrategyChain(Arrays.asList("CrossAreaReplenishStrategy"))
                .moveStrategyChain(Arrays.asList("NormalMoveStrategy"))
                .directAisles("(A04)")
                .globalDirect(false)
                .dockStrategy(DockStrategy.NORMAL)
                .replenishAutoStart(false)
                .replenishThreshold(3)
                .replenishIntervalSec(30)
                .orderPoolEnabled(false)
                .accumulationSeconds(300)
                .maxActiveChannels(1)
                .aislePriorityEnabled(false)
                .aislePriorityMaxWaitMs(600000L)
                .taskFlowRules(DEFAULT_TASK_FLOW_RULES)
                .inboundTaskLabels(DEFAULT_INBOUND_TASK_LABELS)
                .build();
    }

    /**
     * 创建"纯潜伏仓库"场景
     */
    public static SceneConfig createLatentOnly() {
        return SceneConfig.builder()
                .sceneCode("LATENT_ONLY")
                .sceneName("纯潜伏仓库")
                .description("仅使用潜伏AGV顶升搬运，无搬运AGV，适合小型仓库")
                .latentEnabled(true)
                .carryEnabled(false)
                .inboundEnabled(true)
                .outboundEnabled(true)
                .moveEnabled(false)
                .replenishEnabled(true)
                .inboundStrategyChain(Arrays.asList("LatentOnlyInboundStrategy"))
                .outboundStrategyChain(Arrays.asList("LatentOnlyOutboundStrategy"))
                .replenishStrategyChain(Arrays.asList("CrossAreaReplenishStrategy"))
                .moveStrategyChain(Collections.emptyList())
                .directAisles("")
                .globalDirect(false)
                .dockStrategy(DockStrategy.NORMAL)
                .replenishAutoStart(false)
                .replenishThreshold(3)
                .replenishIntervalSec(30)
                .orderPoolEnabled(false)
                .accumulationSeconds(300)
                .maxActiveChannels(1)
                .aislePriorityEnabled(false)
                .aislePriorityMaxWaitMs(600000L)
                .taskFlowRules(DEFAULT_TASK_FLOW_RULES)
                .inboundTaskLabels(DEFAULT_INBOUND_TASK_LABELS)
                .build();
    }

    /**
     * 创建"纯入库仓库"场景
     */
    public static SceneConfig createInboundOnly() {
        return SceneConfig.builder()
                .sceneCode("INBOUND_ONLY")
                .sceneName("纯入库仓库")
                .description("仅支持入库操作，出库和移库被禁用，适合进货旺季")
                .latentEnabled(true)
                .carryEnabled(true)
                .inboundEnabled(true)
                .outboundEnabled(false)
                .moveEnabled(false)
                .replenishEnabled(true)
                .inboundStrategyChain(Arrays.asList("NormalInboundStrategy", "InboundWithClearStrategy"))
                .outboundStrategyChain(Collections.emptyList())
                .replenishStrategyChain(Arrays.asList("CrossAreaReplenishStrategy"))
                .moveStrategyChain(Collections.emptyList())
                .directAisles("(A04)")
                .globalDirect(false)
                .dockStrategy(DockStrategy.NORMAL)
                .replenishAutoStart(true)
                .replenishThreshold(5)
                .replenishIntervalSec(15)
                .orderPoolEnabled(false)
                .accumulationSeconds(120)
                .maxActiveChannels(2)
                .aislePriorityEnabled(false)
                .aislePriorityMaxWaitMs(300000L)
                .taskFlowRules(DEFAULT_TASK_FLOW_RULES)
                .inboundTaskLabels(DEFAULT_INBOUND_TASK_LABELS)
                .build();
    }

    /**
     * 创建"直接搬运仓库（无空架）"场景
     *
     * 仓库无空架概念（无 HAS_RACK），只有 FREE / HAS_RACK_GOODS / LOCKED 三种状态。
     * 搬运AGV直接从源点 HAS_RACK_GOODS 搬到目标点 FREE，源位不留空架。
     */
    public static SceneConfig createDirectCarryNoRack() {
        return SceneConfig.builder()
                .sceneCode("DIRECT_CARRY_NO_RACK")
                .sceneName("直接搬运仓库（无空架）")
                .description("无空架仓库：搬运AGV直达，源位搬走后不留空架，只有FREE/HAS_RACK_GOODS/LOCKED三种状态")
                .latentEnabled(false)
                .carryEnabled(true)
                .inboundEnabled(true)
                .outboundEnabled(true)
                .moveEnabled(true)
                .replenishEnabled(false)
                .inboundStrategyChain(Arrays.asList("DirectCarryNoRackStrategy"))
                .outboundStrategyChain(Arrays.asList("DirectCarryNoRackStrategy"))
                .replenishStrategyChain(Collections.emptyList())
                .moveStrategyChain(Arrays.asList("NormalMoveStrategy"))
                .directAisles("")
                .globalDirect(true)
                .dockStrategy(DockStrategy.SKIP)
                .replenishAutoStart(false)
                .replenishThreshold(0)
                .replenishIntervalSec(30)
                .orderPoolEnabled(false)
                .accumulationSeconds(300)
                .maxActiveChannels(1)
                .aislePriorityEnabled(false)
                .aislePriorityMaxWaitMs(600000L)
                .taskFlowRules(DEFAULT_TASK_FLOW_RULES)
                .inboundTaskLabels(DEFAULT_INBOUND_TASK_LABELS)
                .build();
    }

    /**
     * 创建"全域直运仓库"场景
     */
    public static SceneConfig createGlobalDirect() {
        return SceneConfig.builder()
                .sceneCode("GLOBAL_DIRECT")
                .sceneName("全域直运仓库")
                .description("所有巷道均为直运模式，搬运AGV直达，无需潜伏AGV和接驳位")
                .latentEnabled(false)
                .carryEnabled(true)
                .inboundEnabled(true)
                .outboundEnabled(true)
                .moveEnabled(true)
                .replenishEnabled(false)
                .inboundStrategyChain(Arrays.asList("DirectCarryStrategy"))
                .outboundStrategyChain(Arrays.asList("DirectCarryStrategy"))
                .replenishStrategyChain(Collections.emptyList())
                .moveStrategyChain(Arrays.asList("NormalMoveStrategy"))
                .directAisles("")
                .globalDirect(true)
                .dockStrategy(DockStrategy.SKIP)
                .replenishAutoStart(false)
                .replenishThreshold(0)
                .replenishIntervalSec(30)
                .orderPoolEnabled(false)
                .accumulationSeconds(300)
                .maxActiveChannels(1)
                .aislePriorityEnabled(false)
                .aislePriorityMaxWaitMs(600000L)
                .taskFlowRules(DEFAULT_TASK_FLOW_RULES)
                .inboundTaskLabels(DEFAULT_INBOUND_TASK_LABELS)
                .build();
    }

    /**
     * 创建"纯出库仓库"场景（v3.2 新增）
     *
     * 仅支持出库操作，入库和移库被禁用，适合发货旺季、退货仓等场景。
     * 使用标准出库策略链（含降级策略），补空架保持启用以确保接驳位有货架可出。
     */
    public static SceneConfig createOutboundOnly() {
        return SceneConfig.builder()
                .sceneCode("OUTBOUND_ONLY")
                .sceneName("纯出库仓库")
                .description("仅支持出库操作，入库和移库被禁用，适合发货旺季、退货仓")
                .latentEnabled(true)
                .carryEnabled(true)
                .inboundEnabled(false)
                .outboundEnabled(true)
                .moveEnabled(false)
                .replenishEnabled(true)
                .inboundStrategyChain(Collections.emptyList())
                .outboundStrategyChain(Arrays.asList("NormalOutboundStrategy", "OutboundWithReplenishStrategy"))
                .replenishStrategyChain(Arrays.asList("CrossAreaReplenishStrategy"))
                .moveStrategyChain(Collections.emptyList())
                .directAisles("(A04)")
                .globalDirect(false)
                .dockStrategy(DockStrategy.NORMAL)
                .replenishAutoStart(true)
                .replenishThreshold(5)
                .replenishIntervalSec(15)
                .orderPoolEnabled(false)
                .accumulationSeconds(120)
                .maxActiveChannels(2)
                .aislePriorityEnabled(false)
                .aislePriorityMaxWaitMs(300000L)
                .taskFlowRules(DEFAULT_TASK_FLOW_RULES)
                .inboundTaskLabels(DEFAULT_INBOUND_TASK_LABELS)
                .build();
    }

}
