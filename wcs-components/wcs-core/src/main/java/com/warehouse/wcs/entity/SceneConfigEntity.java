package com.warehouse.wcs.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

/**
 * 仓库场景配置实体 — 映射 t_scene_config 表
 *
 * 每个"场景"定义了一组仓库运行规则，包括：
 *   - 支持的任务类型（入库/出库/移库/补空架）
 *   - 编排策略链（按优先级排列）
 *   - AGV 能力模型（是否启用潜伏/搬运）
 *   - 直运巷道/排配置
 *   - 接驳位策略等
 */
@Data
@TableName("t_scene_config")
public class SceneConfigEntity extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 场景编码，如 STANDARD / DIRECT_CARRY_NO_RACK / FIXED_DOCK */
    private String sceneCode;

    /** 场景名称（前端显示） */
    private String sceneName;

    /** 场景描述 */
    private String description;

    /** 是否为当前激活场景（同一时间只有一个场景激活） */
    private Boolean active;

    // ==================== AGV 能力配置 ====================

    /** 是否启用潜伏AGV（默认true） */
    private Boolean latentEnabled;

    /** 是否启用搬运AGV（默认true） */
    private Boolean carryEnabled;

    // ==================== 任务类型开关 ====================

    /** 是否允许入库任务 */
    private Boolean inboundEnabled;

    /** 是否允许出库任务 */
    private Boolean outboundEnabled;

    /** 是否允许移库任务 */
    private Boolean moveEnabled;

    /** 是否允许补空架任务 */
    private Boolean replenishEnabled;

    // ==================== 策略链配置（JSON数组） ====================

    /**
     * 入库策略链，JSON数组格式，策略名对应项目中直接开发的策略类，如：
     * ["MyInboundStrategy"]
     * 空数组表示不支持入库
     */
    private String inboundStrategyChain;

    /**
     * 出库策略链，JSON数组格式，策略名对应项目中直接开发的策略类
     */
    private String outboundStrategyChain;

    /**
     * 补空架策略链
     */
    private String replenishStrategyChain;

    /**
     * 移库策略链，JSON数组格式，策略名对应项目中直接开发的策略类
     */
    private String moveStrategyChain;

    // ==================== 方向可配置化 ====================

    /** 启用的任务方向编码 JSON 数组 */
    private String enabledDirections;

    /** 方向编码 → 策略链 JSON Map */
    private String strategyChains;

    // ==================== 直运配置 ====================

    /**
     * 直运巷道配置，格式如 "(04),(03,1),(02,2)"
     * 空字符串表示无直运巷道
     */
    private String directAisles;

    /** 是否全域直运（所有巷道均为直运，忽略 directAisles 配置） */
    private Boolean globalDirect;

    // ==================== 接驳位策略 ====================

    /**
     * 接驳位使用策略：
     *   NORMAL — 正常使用接驳位（潜伏+搬运两段式）
     *   SKIP   — 不使用接驳位（纯搬运直达）
     *   NO_DOCK — 无接驳位（仅潜伏AGV顶升搬运，或搬运AGV直接从缓存区到存储区）
     */
    private String dockStrategy;

    /**
     * 是否无移动空架（固定支架模式）
     * 与 dockStrategy 正交：描述仓库是否存在"可移动空架"。
     * 固定支架仓库为 true，绑定托盘时无需先绑定空架。
     */
    private Boolean noRackMode;

    // ==================== 失败补偿 ====================

    /**
     * 失败补偿模式：
     *   NONE   — 不补偿（默认，历史行为）
     *   AUTO   — 自动补偿（失败即下发反向搬运）
     *   MANUAL — 人工补偿（失败后等人工选择去向）
     */
    private String compensationMode;

    /**
     * 补偿落点：
     *   ORIGIN        — 退回原货位
     *   ABNORMAL_AREA — 送异常区
     *   HOLD          — 原地待人工
     */
    private String compensationTarget;

    // ==================== 自动补空架 ====================

    private Boolean replenishAutoStart;

    private Integer replenishThreshold;

    private Integer replenishIntervalSec;

    // ==================== 蓄单池 ====================

    private Boolean orderPoolEnabled;

    private Integer accumulationSeconds;

    private Integer maxActiveChannels;

    /** 单巷道最大等待时间（分钟），超时强制切换 */
    private Integer maxWaitMinutes;

    /** 编排失败重试间隔（毫秒） */
    private Long retryIntervalMs;

    /** 超时检查间隔（毫秒） */
    private Long timeoutCheckIntervalMs;

    // ==================== 巷道优先调度 ====================

    private Boolean aislePriorityEnabled;

    private Long aislePriorityMaxWaitMs;

    // ==================== 热力巷道（v3.2 新增） ====================

    /** 是否启用热力巷道优先调度 */
    private Boolean hotAisleEnabled;

    /** 热力巷道白名单，如 "A01,A02,A03" */
    private String highPriorityAisles;

    /** 热力巷道排单优先级倍率，默认 2 */
    private Integer hotAisleBoostFactor;

    // ==================== 任务流向规则（v3.3 配置化） ====================

    /** 任务流向规则 JSON */
    private String taskFlowRules;

    /** 入库任务标签映射 JSON */
    private String inboundTaskLabels;
}
