package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 任务编排调度器（Spring Bean）— 对外统一门面。
 *
 * <p>内部按职责拆分为协作组件，本类只做委托，保持对外 API 与拆分前完全一致
 * （调用方：OrchestrationServiceImpl、AutoReplenishScheduler 等）：</p>
 *
 * <ul>
 *   <li>{@link StrategyChainPlanner} — 策略链编排（入库/出库/补空架/移库）+
 *       区间校验 + CAS 预锁 + 失败回滚 + 编排追踪</li>
 *   <li>{@link DirectTaskPlanner} — 指定车直连编排（点对点 P2P / 多点拆段）</li>
 *   <li>{@link OutboundTargetAllocator} — 出库目标位预分配 / WMS 指定目标位校验锁定</li>
 *   <li>{@link VacatePlanner} — 出库缓存区腾位任务编排</li>
 *   <li>{@link OrchestrationFailureContext} — 最近一次失败原因共享状态</li>
 *   <li>{@link FlowRuleSupport} — 场景流向规则解析（无状态）</li>
 * </ul>
 */
@Component
public class TaskOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(TaskOrchestrator.class);

    private final StrategyChainPlanner strategyChainPlanner;
    private final DirectTaskPlanner directTaskPlanner;
    private final OutboundTargetAllocator outboundTargetAllocator;
    private final VacatePlanner vacatePlanner;
    private final OrchestrationFailureContext failureContext;
    private final DirectionPlanBuilderRegistry directionPlanBuilderRegistry;
    private final MultiSegmentPlanBuilder multiSegmentPlanBuilder;

    @Autowired
    public TaskOrchestrator(StrategyChainPlanner strategyChainPlanner,
                            DirectTaskPlanner directTaskPlanner,
                            OutboundTargetAllocator outboundTargetAllocator,
                            VacatePlanner vacatePlanner,
                            OrchestrationFailureContext failureContext,
                            DirectionPlanBuilderRegistry directionPlanBuilderRegistry,
                            MultiSegmentPlanBuilder multiSegmentPlanBuilder) {
        this.strategyChainPlanner = strategyChainPlanner;
        this.directTaskPlanner = directTaskPlanner;
        this.outboundTargetAllocator = outboundTargetAllocator;
        this.vacatePlanner = vacatePlanner;
        this.failureContext = failureContext;
        this.directionPlanBuilderRegistry = directionPlanBuilderRegistry;
        this.multiSegmentPlanBuilder = multiSegmentPlanBuilder;
        log.info("TaskOrchestrator 初始化完成 (门面模式, 协作组件已注入)");
    }

    // ==================== 策略链编排（入库/出库/补空架/移库） ====================

    /** 构建入库任务计划 */
    public TaskPlan buildInboundPlan(String taskNo, String bufferCode, String storageCode) {
        return strategyChainPlanner.buildInboundPlan(taskNo, bufferCode, storageCode);
    }

    /** 构建出库任务计划 */
    public TaskPlan buildOutboundPlan(String taskNo, String storageCode, String targetBufferCode) {
        return strategyChainPlanner.buildOutboundPlan(taskNo, storageCode, targetBufferCode);
    }

    /** 构建跨区补空架任务计划 */
    public TaskPlan buildReplenishPlan(String taskNo, String fromCode, String toInboundBuffer) {
        return strategyChainPlanner.buildReplenishPlan(taskNo, fromCode, toInboundBuffer);
    }

    /** 构建移库任务计划 */
    public TaskPlan buildMovePlan(String taskNo, String fromStorageCode, String toStorageCode) {
        return strategyChainPlanner.buildMovePlan(taskNo, fromStorageCode, toStorageCode);
    }

    /**
     * 方向化统一编排入口 — 按方向编码分发到对应 {@link DirectionPlanBuilder}。
     *
     * <p>内置四方向（INBOUND/OUTBOUND/REPLENISH/MOVE）与旧版 buildXxxPlan 完全等价；
     * 自定义方向只需注册 {@link com.warehouse.wcs.constant.TaskDirection} + 实现构建器，
     * 即可走本入口，无需新增门面方法。</p>
     *
     * @param directionCode 方向编码（见 {@link com.warehouse.wcs.constant.DirectionRegistry}，忽略大小写）
     * @throws IllegalArgumentException 方向未注册编排构建器
     */
    public TaskPlan buildPlan(String directionCode, String taskNo, String fromCode, String toCode) {
        return directionPlanBuilderRegistry.build(directionCode,
                DirectionPlanRequest.of(taskNo, fromCode, toCode));
    }

    /** 当前已注册编排构建器的方向编码（供上层分发前校验） */
    public java.util.Set<String> supportedPlanDirections() {
        return directionPlanBuilderRegistry.getBuilders().keySet();
    }

    // ==================== 指定车直连编排（P2P / 多点） ====================

    /** 构建点对点指定车任务计划 */
    public TaskPlan buildP2PPlan(String taskNo, String fromCode, String toCode, String robotId) {
        return directTaskPlanner.buildP2PPlan(taskNo, fromCode, toCode, robotId);
    }

    /** 构建多点任务计划（S4 路线B） */
    public TaskPlan buildMultiPointPlan(String taskNo, List<String> waypoints,
                                        String vehicleClass, String robotId) {
        return directTaskPlanner.buildMultiPointPlan(taskNo, waypoints, vehicleClass, robotId);
    }

    /** 构建多点任务计划（P3-2：逐段车型，语义与旧签名一致） */
    public TaskPlan buildMultiPointPlan(String taskNo, List<String> waypoints,
                                        List<String> segmentVehicleClasses, String robotId) {
        return directTaskPlanner.buildMultiPointPlan(taskNo, waypoints, segmentVehicleClasses, robotId);
    }

    /** 构建原语任务计划（AGV 移动/取货/卸货，无 sourceCode，robotId 必填） */
    public TaskPlan buildPrimitivePlan(String taskNo, String rcsType, String targetCode,
                                       String robotId, String unloadState, String palletCode) {
        return directTaskPlanner.buildPrimitivePlan(taskNo, rcsType, targetCode, robotId, unloadState, palletCode);
    }

    // ==================== 多段编排（P3-1：逐段车型 / 承载态 / 非车辆步骤） ====================

    /**
     * 构建多段任务计划（P3-1 引擎直通）。
     *
     * <p>与点位式多点任务的差别：每段可独立指定 {@code vehicleClass} / {@code robotId} /
     * {@code stepKind} / 状态期望，且允许插入非车辆步骤（SIGNAL_WAIT）。
     * 段间推进仍由 {@code StepExecutor} 的 advance 链完成，不新增执行语义。</p>
     *
     * @param segments            段模板列表（≥1）
     * @param defaultVehicleClass 段未指定品类时的默认值（为空取 CARRY）
     * @param defaultRobotId      段未指定车辆时的默认车辆（为空则 RCS 自主选车）
     * @return 任务计划；失败返回 null（原因见 {@link #getLastFailureSummary()}）
     */
    public TaskPlan buildMultiSegmentPlan(String taskNo, List<SegmentSpec> segments,
                                          String defaultVehicleClass, String defaultRobotId) {
        return multiSegmentPlanBuilder.build(taskNo, segments, defaultVehicleClass, defaultRobotId);
    }

    /** 构建多段任务计划（自定义任务类型文案） */
    public TaskPlan buildMultiSegmentPlan(String taskNo, String taskType, List<SegmentSpec> segments,
                                          String defaultVehicleClass, String defaultRobotId) {
        return multiSegmentPlanBuilder.build(taskNo, taskType, segments, defaultVehicleClass, defaultRobotId);
    }

    // ==================== 出库目标位分配（蓄单池） ====================

    /** 为出库任务预分配目标缓存区位置 */
    public String preAllocateOutboundBuffer(String storageCode, String taskNo) {
        return outboundTargetAllocator.preAllocateOutboundBuffer(storageCode, taskNo);
    }

    /** 校验并锁定 WMS 指定的出库目标位置 */
    public String validateAndLockOutboundTarget(String targetCode, String storageCode, String taskNo) {
        return outboundTargetAllocator.validateAndLockOutboundTarget(targetCode, storageCode, taskNo);
    }

    // ==================== 腾位 ====================

    /** 生成出库缓存区腾位任务计划 */
    public TaskPlan tryVacateOutboundBuffer(String taskNo) {
        return vacatePlanner.tryVacateOutboundBuffer(taskNo);
    }

    // ==================== 失败原因查询 ====================

    /**
     * 获取最近一次编排的失败原因列表（供 WMS 接口查询）。
     * 每次调用编排方法后会更新此值。
     */
    public List<String> getLastFailureReasons() {
        return failureContext.getLastFailureReasons();
    }

    /**
     * 获取最近一次编排的失败原因摘要文本（适合直接展示）
     */
    public String getLastFailureSummary() {
        return failureContext.getLastFailureSummary();
    }

    /**
     * 最近一次出库编排是否因"自动分配出库缓存区/目标缓存区无位置可用"而失败。
     * <p>用于调用方判断是否需要触发腾位（VACATE）兜底，避免依赖失败文案字符串匹配。</p>
     */
    public boolean isLastOutboundTargetNoFree() {
        return failureContext.isLastOutboundTargetNoFree();
    }
}
