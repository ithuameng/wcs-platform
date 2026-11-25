package com.warehouse.wcs.service.task;

import com.warehouse.wcs.constant.DirectionAisleSource;
import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.constant.TaskDirection;
import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.model.PooledOrder;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskFlowRules;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.config.spi.SceneConfigProvider;
import com.warehouse.wcs.service.orchestration.OrderPoolOrchestrator;
import com.warehouse.wcs.service.orchestration.SegmentSpec;
import com.warehouse.wcs.service.orchestration.TaskOrchestrator;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.pool.AccumulationTimer;
import com.warehouse.wcs.service.pool.OrderPoolService;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.spi.TaskStatusNotifier;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 任务命令服务 —— WMS 任务编排与取消的公共逻辑（框架侧）。
 *
 * <p>职责（从 wcs-app 的 WmsTaskService 下沉）：</p>
 * <ul>
 *   <li>入库/出库/移库 的蓄单池入池 + 即时编排</li>
 *   <li>任务取消（含可行性校验）</li>
 *   <li>取消可行性判定</li>
 *   <li>出库缓存区无 FREE 时的腾位（VACATE）兜底</li>
 * </ul>
 *
 * <p>框架扩展点（SPI，宿主实现后自动生效）：</p>
 * <ul>
 *   <li>{@link SceneConfigProvider}：获取当前激活场景（任务流向规则、蓄单池开关），无实现时跳过规则校验</li>
 *   <li>{@link TaskStatusNotifier}：蓄单池订单取消等无任务计划场景的状态通知，无实现时静默跳过</li>
 * </ul>
 *
 * <p>蓄单池三件套（OrderPoolService / AccumulationTimer / OrderPoolOrchestrator）为可选依赖，
 * 未注入时任务走即时编排路径。</p>
 */
@Service
public class TaskCommandService {

    private static final Logger log = LoggerFactory.getLogger(TaskCommandService.class);

    /** 默认优先级（数值越小越优先）：未指定 priority 的订单使用该值 */
    public static final int DEFAULT_PRIORITY = 99;

    /** 腾位任务号自增计数器 */
    private static final AtomicLong VACATE_SEQ = new AtomicLong(System.currentTimeMillis());

    private final PositionService positionService;
    private final TaskOrchestrator taskOrchestrator;
    private final TaskPlanStore taskPlanStore;
    private final AgvTaskQueue agvTaskQueue;
    private final StepExecutor stepExecutor;

    // 场景配置提供者（SPI，可选 —— 无实现时跳过任务流向校验）
    private SceneConfigProvider sceneConfigProvider;

    // 状态通知（SPI，可选 —— 无实现时静默跳过）
    private TaskStatusNotifier taskStatusNotifier;

    // 蓄单池相关（未启用时为 null）
    private OrderPoolService orderPoolService;
    private AccumulationTimer accumulationTimer;
    private OrderPoolOrchestrator orderPoolOrchestrator;

    @Autowired(required = false)
    public void setSceneConfigProvider(SceneConfigProvider sceneConfigProvider) {
        this.sceneConfigProvider = sceneConfigProvider;
    }

    @Autowired(required = false)
    public void setTaskStatusNotifier(TaskStatusNotifier taskStatusNotifier) {
        this.taskStatusNotifier = taskStatusNotifier;
    }

    @Autowired(required = false)
    public void setOrderPoolService(OrderPoolService orderPoolService) {
        this.orderPoolService = orderPoolService;
    }

    @Autowired(required = false)
    public void setAccumulationTimer(AccumulationTimer accumulationTimer) {
        this.accumulationTimer = accumulationTimer;
    }

    @Autowired(required = false)
    public void setOrderPoolOrchestrator(OrderPoolOrchestrator orderPoolOrchestrator) {
        this.orderPoolOrchestrator = orderPoolOrchestrator;
    }

    public TaskCommandService(PositionService positionService,
                              TaskOrchestrator taskOrchestrator,
                              TaskPlanStore taskPlanStore,
                              AgvTaskQueue agvTaskQueue,
                              StepExecutor stepExecutor) {
        this.positionService = positionService;
        this.taskOrchestrator = taskOrchestrator;
        this.taskPlanStore = taskPlanStore;
        this.agvTaskQueue = agvTaskQueue;
        this.stepExecutor = stepExecutor;
    }

    // ================= 任务接收 =================

    /**
     * 处理入库任务：蓄单池启用时入池，否则直接编排下发。
     */
    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode) {
        return processInbound(taskNo, fromCode, toCode, null);
    }

    /**
     * 处理入库任务（带最大堆高）：蓄单池启用时入池，否则直接编排下发。
     */
    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode, Integer maxHeight) {
        return processInbound(taskNo, fromCode, toCode, maxHeight, TaskSource.WMS);
    }

    /**
     * 处理入库任务（指定来源）。
     */
    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode, Integer maxHeight, TaskSource source) {
        return processInbound(taskNo, fromCode, toCode, maxHeight, DEFAULT_PRIORITY, source);
    }

    /**
     * 处理入库任务（指定来源与优先级）。
     *
     * @param priority 蓄单池编排优先级，数值越小越优先（默认 99）
     */
    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode, Integer maxHeight,
                                              int priority, TaskSource source) {
        return processByDirection(DirectionRegistry.INBOUND, taskNo, fromCode, toCode, maxHeight, priority, source);
    }

    /**
     * 处理出库任务：蓄单池启用时入池，否则直接编排下发（目标仓位由系统自动分配）。
     */
    public Map<String, Object> processOutbound(String taskNo, String fromCode) {
        return processOutbound(taskNo, fromCode, null, TaskSource.WMS);
    }

    /**
     * 处理出库任务（指定来源，目标位置可选）。
     *
     * @param toCode WMS 指定的目标位置，null/空则系统自动分配
     */
    public Map<String, Object> processOutbound(String taskNo, String fromCode, String toCode) {
        return processOutbound(taskNo, fromCode, toCode, TaskSource.WMS);
    }

    /**
     * 处理出库任务（指定来源）。
     */
    public Map<String, Object> processOutbound(String taskNo, String fromCode, TaskSource source) {
        return processOutbound(taskNo, fromCode, null, source);
    }

    /**
     * 处理出库任务（指定来源，目标位置可选）。
     */
    public Map<String, Object> processOutbound(String taskNo, String fromCode, String toCode, TaskSource source) {
        return processOutbound(taskNo, fromCode, toCode, DEFAULT_PRIORITY, source);
    }

    /**
     * 处理出库任务（指定优先级，目标位置可选）。
     *
     * @param priority 蓄单池编排优先级，数值越小越优先（默认 99）
     */
    public Map<String, Object> processOutbound(String taskNo, String fromCode, String toCode,
                                               int priority, TaskSource source) {
        return processByDirection(DirectionRegistry.OUTBOUND, taskNo, fromCode, toCode, null, priority, source);
    }

    /**
     * 处理移库任务：直接编排下发。
     *
     * @param maxHeight 移库最大堆高（可选，null 表示不限制）
     */
    public Map<String, Object> processMove(String taskNo, String fromCode, String toCode, Integer maxHeight) {
        return processMove(taskNo, fromCode, toCode, maxHeight, TaskSource.WMS);
    }

    /**
     * 处理移库任务（指定来源）。
     */
    public Map<String, Object> processMove(String taskNo, String fromCode, String toCode, Integer maxHeight, TaskSource source) {
        return processByDirection(DirectionRegistry.MOVE, taskNo, fromCode, toCode, maxHeight, DEFAULT_PRIORITY, source);
    }

    // ================= 方向可配置化：通用建单入口 =================

    /**
     * 按方向编码建单 — 所有上游/页面入口的唯一分发入口。
     *
     * @param directionCode t_direction 中启用的方向编码
     */
    public Map<String, Object> processByDirection(String directionCode, String taskNo, String fromCode,
                                                  String toCode, Integer maxHeight, int priority, TaskSource source) {
        TaskDirection direction = DirectionRegistry.require(directionCode);
        boolean blankTarget = StringUtils.isBlank(toCode);
        if (blankTarget && !direction.isSupportsAutoTarget()) {
            throw new IllegalArgumentException("方向 " + direction.getCode() + " 必须提供目标位置 toCode");
        }
        if (!blankTarget && direction.isRequiresTargetCode() && toCode.trim().isEmpty()) {
            throw new IllegalArgumentException("方向 " + direction.getCode() + " 必须提供目标位置 toCode");
        }
        if (isOrderPoolEnabled() && direction.getAisleSource() != DirectionAisleSource.NONE) {
            return directionToPool(direction, taskNo, fromCode, toCode, maxHeight, priority, source);
        }
        return directionDirect(direction, taskNo, fromCode, toCode, maxHeight, source);
    }

    private Map<String, Object> directionToPool(TaskDirection direction, String taskNo, String fromCode,
                                                String toCode, Integer maxHeight, int priority, TaskSource source) {
        if (taskPlanStore.exists(taskNo) || (orderPoolService != null && orderPoolService.contains(taskNo))) {
            throw new RuntimeException("任务号重复，已存在执行中/蓄单池中: " + taskNo);
        }
        Position fromPos = positionService.getPosition(fromCode);
        if (fromPos == null) {
            throw new RuntimeException(direction.getDisplayName() + "源位置不存在: " + fromCode);
        }
        TaskFlowRules.FlowRule rule = getFlowRule(direction.getCode());
        validatePoolPosition("源", fromPos, rule != null ? rule.getSourceZones() : null,
                rule != null ? rule.getSourceExpect() : null);

        Position toPos = StringUtils.isBlank(toCode) ? null : positionService.getPosition(toCode);
        if (StringUtils.isNotBlank(toCode) && toPos == null) {
            throw new RuntimeException(direction.getDisplayName() + "目标位置不存在: " + toCode);
        }
        if (toPos != null) {
            validatePoolPosition("目标", toPos, rule != null ? rule.getTargetZones() : null,
                    rule != null ? rule.getTargetExpect() : null);
        }

        String anchorCode = direction.getAisleSource() == DirectionAisleSource.FROM ? fromCode : toCode;
        if (StringUtils.isBlank(anchorCode)) {
            anchorCode = fromCode;
        }
        String aisleCode = positionService.getAisleCode(anchorCode);
        if (StringUtils.isBlank(aisleCode)) {
            log.warn("[蓄单池-{}] 无法推断巷道，改为直接编排: taskNo={}", direction.getCode(), taskNo);
            return directionDirect(direction, taskNo, fromCode, toCode, maxHeight, source);
        }
        if (direction.isSupportsDirectAisle() && toPos != null && StringUtils.isBlank(toCode)) {
            // 直接编排路径会统一处理出库目标位校验/预锁，避免入池与编排双份口径。
            return directionDirect(direction, taskNo, fromCode, toCode, maxHeight, source);
        }

        PooledOrder order = new PooledOrder(taskNo, direction.getCode(), fromCode, toCode,
                aisleCode, priority, source, maxHeight);
        if (!orderPoolService.addOrder(order)) {
            throw new RuntimeException("订单入池失败（可能任务号重复）: " + taskNo);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", direction.getDisplayName() + "订单已入蓄单池: " + taskNo);
        result.put("taskNo", taskNo);
        result.put("directionCode", direction.getCode());
        result.put("aisleCode", aisleCode);
        result.put("poolSize", orderPoolService.getCurrentSize());
        return result;
    }

    private void validatePoolPosition(String side, Position pos, List<String> allowedZones, String expectedState) {
        String zoneName = pos.getZoneType() != null ? pos.getZoneType().name() : null;
        String zoneCode = pos.getZoneCode();
        boolean zoneOk = allowedZones == null || allowedZones.isEmpty()
                || (zoneName != null && allowedZones.contains(zoneName))
                || (zoneCode != null && allowedZones.contains(zoneCode));
        if (!zoneOk) {
            throw new RuntimeException(String.format("%s位置区域错误: %s (区域=%s, 允许=%s)",
                    side, pos.getPositionCode(), zoneCode, String.join("/", allowedZones)));
        }
        if (!StringUtils.isBlank(expectedState) && pos.getState() != PositionState.valueOf(expectedState)) {
            throw new RuntimeException(String.format("%s位置状态不满足: %s (当前=%s, 期望=%s)",
                    side, pos.getPositionCode(), pos.getState().getDesc(), expectedState));
        }
    }

    private Map<String, Object> directionDirect(TaskDirection direction, String taskNo, String fromCode,
                                                String toCode, Integer maxHeight, TaskSource source) {
        if (taskPlanStore.exists(taskNo)) {
            throw new RuntimeException("任务号重复，已存在执行中/待执行的任务: " + taskNo);
        }
        String code = direction.getCode();
        TaskPlan plan = taskOrchestrator.buildPlan(code, taskNo, fromCode, toCode);
        if (plan == null) {
            String detail = taskOrchestrator.getLastFailureSummary();
            if (StringUtils.isBlank(toCode) && direction.isSupportsAutoTarget()
                    && isOutboundVacateEnabled() && taskOrchestrator.isLastOutboundTargetNoFree()) {
                Map<String, Object> vacateResult = tryVacateAndSubmit(taskNo);
                if (vacateResult != null) {
                    return vacateResult;
                }
            }
            throw new RuntimeException(direction.getDisplayName() + "任务编排失败: " + detail);
        }
        plan.setSource(source);
        if (maxHeight != null) {
            plan.setMaxHeightOnLastStep(maxHeight);
        }
        if (!taskPlanStore.savePlan(plan)) {
            throw new RuntimeException(direction.getDisplayName() + "任务持久化失败: " + taskNo);
        }
        submitFirstStep(plan, direction.getDisplayName(), taskNo);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", direction.getDisplayName() + "任务已下发: " + taskNo);
        result.put("taskNo", taskNo);
        result.put("directionCode", code);
        result.put("taskType", plan.getTaskType());
        result.put("totalSteps", plan.getTotalSteps());
        if (!plan.getAllSteps().isEmpty()) {
            result.put("toCode", plan.getAllSteps().get(plan.getTotalSteps() - 1).getToPosition());
        }
        return result;
    }

    // ================= 点对点指定车任务 =================

    /**
     * 处理点对点指定车任务（任意区域 A → B，指定车辆，即时下发）。
     *
     * <p>不入蓄单池，即到即发；指定车辆不存在/类型不匹配时回滚任务并抛异常。</p>
     *
     * @param taskNo   任务号
     * @param fromCode 起点 A
     * @param toCode   终点 B
     * @param robotId  指定执行车辆 ID（必填）
     */
    public Map<String, Object> processP2P(String taskNo, String fromCode, String toCode, String robotId) {
        return processP2P(taskNo, fromCode, toCode, robotId, TaskSource.SYSTEM);
    }

    /**
     * 处理点对点指定车任务（指定来源）。
     */
    public Map<String, Object> processP2P(String taskNo, String fromCode, String toCode, String robotId, TaskSource source) {
        if (taskPlanStore.exists(taskNo))
            throw new RuntimeException("任务号重复，已存在执行中/待执行的任务: " + taskNo);

        TaskPlan plan = taskOrchestrator.buildP2PPlan(taskNo, fromCode, toCode, robotId);
        if (plan == null) {
            String detail = taskOrchestrator.getLastFailureSummary();
            throw new RuntimeException("点对点任务编排失败: " + detail);
        }
        plan.setSource(source);

        if (!taskPlanStore.savePlan(plan))
            throw new RuntimeException("点对点任务持久化失败: " + taskNo);

        // 定向提交到指定车辆（失败回滚：取消计划 + 释放预锁）
        TaskStep firstStep = plan.getAllSteps().get(0);
        boolean submitted;
        try {
            submitted = agvTaskQueue.submitTo(robotId, firstStep);
        } catch (Exception e) {
            log.error("[P2P] 提交指定车辆失败: robotId={}, taskNo={}", robotId, taskNo, e);
            submitted = false;
        }
        if (!submitted) {
            taskPlanStore.cancelPlan(taskNo);
            positionService.rollbackPositionsByTaskNo(taskNo);
            throw new RuntimeException("点对点任务提交失败: 指定车辆不可用（不存在或类型不匹配）: " + robotId);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "点对点任务已下发: " + taskNo + " (车辆=" + robotId + ")");
        result.put("taskNo", taskNo);
        result.put("taskType", plan.getTaskType());
        result.put("robotId", robotId);
        result.put("totalSteps", plan.getTotalSteps());
        return result;
    }

    // ================= 原语任务（AGV 移动 / 取货 / 卸货） =================

    /**
     * 处理原语任务：单步下发 RCS 原语动作（MOVE 移动 / LOAD 取货 / UNLOAD 卸货）。
     *
     * <p>与 P2P 同流程（即时下发、不入蓄单池、失败回滚），区别仅在编排语义：
     * 无 sourceCode、robotId 必填，记账按原语类型见
     * {@link com.warehouse.wcs.service.orchestration.DirectTaskPlanner#buildPrimitivePlan}。</p>
     *
     * @param rcsType     RCS 原语类型（MOVE/LOAD/UNLOAD）
     * @param targetCode  目标点位（移动目的地 / 取货位 / 卸货位）
     * @param robotId     指定执行车辆 ID（必填）
     * @param unloadState 卸货落架状态（仅 UNLOAD：HAS_RACK/HAS_RACK_GOODS，可空默认 HAS_RACK_GOODS）
     * @param palletCode  卸货托盘码（仅 UNLOAD + HAS_RACK_GOODS，可选）
     */
    public Map<String, Object> processPrimitive(String taskNo, String rcsType, String targetCode,
                                                String robotId, String unloadState, String palletCode,
                                                TaskSource source) {
        if (taskPlanStore.exists(taskNo))
            throw new RuntimeException("任务号重复，已存在执行中/待执行的任务: " + taskNo);

        TaskPlan plan = taskOrchestrator.buildPrimitivePlan(taskNo, rcsType, targetCode,
                robotId, unloadState, palletCode);
        if (plan == null) {
            String detail = taskOrchestrator.getLastFailureSummary();
            throw new RuntimeException("原语任务编排失败: " + detail);
        }
        plan.setSource(source);

        if (!taskPlanStore.savePlan(plan)) {
            // 持久化失败（如步骤列约束冲突）：任务单整体回滚，同步释放预锁，
            // 避免任务号不存在而库位仍被其锁定（孤儿锁）
            positionService.rollbackPositionsByTaskNo(taskNo);
            throw new RuntimeException("原语任务持久化失败: " + taskNo);
        }

        // 定向提交到指定车辆（失败回滚：取消计划 + 释放预锁；MOVE 无预锁，回滚为空操作）
        TaskStep firstStep = plan.getAllSteps().get(0);
        boolean submitted;
        try {
            submitted = agvTaskQueue.submitTo(robotId, firstStep);
        } catch (Exception e) {
            log.error("[原语] 提交指定车辆失败: robotId={}, taskNo={}", robotId, taskNo, e);
            submitted = false;
        }
        if (!submitted) {
            taskPlanStore.cancelPlan(taskNo);
            positionService.rollbackPositionsByTaskNo(taskNo);
            throw new RuntimeException("原语任务提交失败: 指定车辆不可用（不存在或类型不匹配）: " + robotId);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "原语任务已下发: " + taskNo
                + " (类型=" + plan.getTaskType() + ", 车辆=" + robotId + ")");
        result.put("taskNo", taskNo);
        result.put("taskType", plan.getTaskType());
        result.put("robotId", robotId);
        result.put("totalSteps", plan.getTotalSteps());
        return result;
    }

    // ================= 多点任务（S4 路线B） =================

    /**
     * 处理多点任务（WCS 侧拆分下发）：
     * 点位序列拆分为连续 VEHICLE_MOVE 步骤，首段提交后由现有 advance 链自动推进。
     *
     * @param waypoints    点位序列（≥2 个，P0→P1→…→Pn）
     * @param vehicleClass 车辆品类（可空，默认 CARRY；指定 robotId 时以车队配置推导为准）
     * @param robotId      指定执行车辆（可空；非空时段间同车）
     */
    public Map<String, Object> processMultiPoint(String taskNo, java.util.List<String> waypoints,
                                                 String vehicleClass, String robotId, TaskSource source) {
        if (taskPlanStore.exists(taskNo))
            throw new RuntimeException("任务号重复，已存在执行中/待执行的任务: " + taskNo);

        TaskPlan plan = taskOrchestrator.buildMultiPointPlan(taskNo, waypoints, vehicleClass, robotId);
        if (plan == null) {
            String detail = taskOrchestrator.getLastFailureSummary();
            throw new RuntimeException("多点任务编排失败: " + detail);
        }
        plan.setSource(source);

        if (!taskPlanStore.savePlan(plan))
            throw new RuntimeException("多点任务持久化失败: " + taskNo);

        // 提交首段：指定车 → submitTo（失败回滚：取消计划 + 释放全部点位预锁）；
        // 自主模式 → 按品类 submit（队列/直通由 rcs-assign 开关决定，同业务任务）
        TaskStep firstStep = plan.getAllSteps().get(0);
        try {
            if (robotId != null && !robotId.isEmpty()) {
                boolean submitted = agvTaskQueue.submitTo(robotId, firstStep);
                if (!submitted) {
                    throw new RuntimeException("指定车辆不可用（不存在或类型不匹配）: " + robotId);
                }
            } else {
                agvTaskQueue.submit(firstStep.getVehicleClass(), firstStep);
            }
        } catch (Exception e) {
            log.error("[多点] 首段提交失败，回滚: taskNo={}", taskNo, e);
            taskPlanStore.cancelPlan(taskNo);
            positionService.rollbackPositionsByTaskNo(taskNo);
            throw new RuntimeException("多点任务提交失败: " + e.getMessage());
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "多点任务已下发: " + taskNo
                + " (" + String.join("→", waypoints) + ", " + plan.getTotalSteps() + " 段"
                + (robotId != null && !robotId.isEmpty() ? ", 车辆=" + robotId : "") + ")");
        result.put("taskNo", taskNo);
        result.put("taskType", plan.getTaskType());
        result.put("waypoints", waypoints);
        result.put("totalSteps", plan.getTotalSteps());
        return result;
    }

    /**
     * 处理多点任务（P3-2：逐段车型）——点位序列不变，只是每段可换车型，
     * 用于"潜伏段 + 叉车段"这类跨品类链路。其余语义与
     * {@link #processMultiPoint(String, List, String, String, TaskSource)} 完全一致。
     *
     * @param segmentVehicleClasses 逐段车型（空/1 个=统一，长度=点数-1=逐段）
     * @param robotId               指定执行车辆（可空，非空时全部段同车，品类以车队配置为准）
     */
    public Map<String, Object> processMultiPoint(String taskNo, List<String> waypoints,
                                                 List<String> segmentVehicleClasses,
                                                 String robotId, TaskSource source) {
        if (taskPlanStore.exists(taskNo))
            throw new RuntimeException("任务号重复，已存在执行中/待执行的任务: " + taskNo);

        TaskPlan plan = taskOrchestrator.buildMultiPointPlan(taskNo, waypoints, segmentVehicleClasses, robotId);
        if (plan == null) {
            throw new RuntimeException("多点任务编排失败: " + taskOrchestrator.getLastFailureSummary());
        }
        plan.setSource(source);
        if (!taskPlanStore.savePlan(plan))
            throw new RuntimeException("多点任务持久化失败: " + taskNo);

        submitFirstSegment(plan, robotId, "多点任务");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "多点任务已下发(逐段车型): " + taskNo
                + " (" + String.join("→", waypoints) + ", " + plan.getTotalSteps() + " 段)");
        result.put("taskNo", taskNo);
        result.put("taskType", plan.getTaskType());
        result.put("waypoints", waypoints);
        result.put("segmentVehicleClasses", segmentVehicleClasses);
        result.put("totalSteps", plan.getTotalSteps());
        return result;
    }

    // ================= 多段编排（P3-1：逐段车型 / 承载态 / 非车辆步骤） =================

    /**
     * 处理多段任务（P3-1）：由调用方给出段模板（每段可独立指定车型、指定车、步骤种类），
     * 编译为多段计划后提交首段，后续段由现有 advance 链推进。
     *
     * <p>与多点任务的差别只有"段模板表达力"：多点只认点位序列 + 单一品类，
     * 多段可以逐段换车、插入 SIGNAL_WAIT 等非车辆步骤。</p>
     *
     * @param segments            段模板列表（≥1，第一段必须为车辆步骤）
     * @param defaultVehicleClass 段未指定品类时的默认值（可空，取 CARRY）
     * @param defaultRobotId      段未指定车辆时的默认车辆（可空，则 RCS 按 robotTags 自主选车）
     * @param taskType            任务类型文案（可空，取"多段搬运"）
     */
    public Map<String, Object> processMultiSegment(String taskNo, List<SegmentSpec> segments,
                                                   String defaultVehicleClass, String defaultRobotId,
                                                   String taskType, TaskSource source) {
        if (taskPlanStore.exists(taskNo))
            throw new RuntimeException("任务号重复，已存在执行中/待执行的任务: " + taskNo);
        if (segments == null || segments.isEmpty())
            throw new RuntimeException("多段任务至少需要 1 个段模板");

        TaskPlan plan = taskOrchestrator.buildMultiSegmentPlan(taskNo, taskType, segments,
                defaultVehicleClass, defaultRobotId);
        if (plan == null) {
            throw new RuntimeException("多段任务编排失败: " + taskOrchestrator.getLastFailureSummary());
        }
        plan.setSource(source);
        if (!taskPlanStore.savePlan(plan))
            throw new RuntimeException("多段任务持久化失败: " + taskNo);

        // 首段可能自带段级指定车
        TaskStep firstStep = plan.getAllSteps().get(0);
        String firstRobot = firstStep.getAssignedAgvId() != null
                ? firstStep.getAssignedAgvId() : defaultRobotId;
        submitFirstSegment(plan, firstRobot, "多段任务");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "多段任务已下发: " + taskNo + " (" + plan.getTotalSteps() + " 段)");
        result.put("taskNo", taskNo);
        result.put("taskType", plan.getTaskType());
        result.put("totalSteps", plan.getTotalSteps());
        result.put("segments", segments.size());
        return result;
    }

    /**
     * 提交首段：指定车走定向提交，否则按品类提交；失败回滚计划 + 全部点位预锁。
     */
    private void submitFirstSegment(TaskPlan plan, String robotId, String actionLabel) {
        String taskNo = plan.getTaskNo();
        TaskStep firstStep = plan.getAllSteps().get(0);
        try {
            if (robotId != null && !robotId.isEmpty()) {
                if (!agvTaskQueue.submitTo(robotId, firstStep)) {
                    throw new RuntimeException("指定车辆不可用（不存在或类型不匹配）: " + robotId);
                }
            } else {
                agvTaskQueue.submit(firstStep.getVehicleClass(), firstStep);
            }
        } catch (Exception e) {
            log.error("[{}] 首段提交失败，回滚: taskNo={}", actionLabel, taskNo, e);
            taskPlanStore.cancelPlan(taskNo);
            positionService.rollbackPositionsByTaskNo(taskNo);
            throw new RuntimeException(actionLabel + "提交失败: " + e.getMessage());
        }
    }

    // ================= 任务取消 =================

    /**
     * 取消任务（WMS 接口 + GUI 共用）。
     *
     * @return result map，调用方直接返回给前端即可
     */
    public Map<String, Object> cancelTask(String taskNo) {
        log.info("[WMS-取消] taskNo={}", taskNo);

        // 1. 查找任务
        TaskPlan plan = taskPlanStore.getPlan(taskNo);
        if (plan == null) {
            return cancelPooledOrder(taskNo);
        }

        // 2. 校验取消可行性
        String cancelRejectReason = getCancelRejectReason(plan);
        if (cancelRejectReason != null) {
            log.warn("[WMS-取消] 拒绝取消: {}", cancelRejectReason);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", false);
            result.put("message", "不允许取消: " + cancelRejectReason);
            result.put("taskNo", taskNo);
            result.put("reason", "NOT_CANCELABLE");
            return result;
        }

        // 3. 取消 RCS 中正在执行的步骤
        String rcsResult = stepExecutor.cancelExecutingStep(taskNo);
        log.info("[WMS-取消] RCS取消结果: {}", rcsResult);
        if ("rejected".equals(rcsResult)) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", false);
            result.put("message", "RCS拒绝取消任务: " + taskNo);
            result.put("taskNo", taskNo);
            result.put("reason", "RCS_REJECTED");
            return result;
        }

        // 4. 移除 AGV 队列中待执行的步骤
        int removedSteps = agvTaskQueue.removeByTaskNo(taskNo);
        log.info("[WMS-取消] 从AGV队列移除 {} 个待执行步骤", removedSteps);

        // 5. 回滚已锁定的仓位
        int rolledBack = positionService.rollbackPositionsByTaskNo(taskNo);
        log.info("[WMS-取消] 回滚 {} 个已锁定仓位", rolledBack);

        // 6. 标记任务为已取消
        taskPlanStore.cancelPlan(taskNo);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "任务已取消: " + taskNo);
        result.put("taskNo", taskNo);
        result.put("rcsResult", rcsResult);
        result.put("removedSteps", removedSteps);
        result.put("rolledBackPositions", rolledBack);
        return result;
    }

    /**
     * 判断任务是否允许取消（公用 — Controller 和 GUI 均调用此方法）。
     *
     * 规则：步骤1未取货 → 允许；所有步骤均 PENDING → 允许；
     *       步骤1已取货 且已有步骤下发 → 拒绝。
     *
     * @return 拒绝原因（null = 允许取消）
     */
    public String getCancelRejectReason(TaskPlan plan) {
        if (plan == null || plan.getAllSteps().isEmpty()) {
            return null;
        }
        List<TaskStep> steps = plan.getAllSteps();
        TaskStep step1 = steps.get(0);

        // 全部未下发 → 允许
        boolean allPending = steps.stream()
                .allMatch(s -> s.getStatus().isPending());
        if (allPending) {
            return null;
        }

        // 步骤1 是否已完成取货？
        // 注意：步骤1完成后 fromReleasedSteps 会被清理，所以需同时判断状态是否为 DONE
        boolean step1Picked = step1.getStatus().isDone()
                || stepExecutor.isPickupCompleted(step1.getStepId());
        if (!step1Picked) {
            return null; // 步骤1未取货，允许取消
        }
        return "步骤1已完成取货且任务已下发，无法取消";
    }

    // ================= 私有方法 =================

    private boolean isOrderPoolEnabled() {
        if (orderPoolService == null
                || accumulationTimer == null
                || orderPoolOrchestrator == null
                || !orderPoolOrchestrator.isEnabled()) {
            return false;
        }
        // 双重保险：还需检查当前场景配置的 orderPoolEnabled
        SceneConfig activeScene = sceneConfigProvider != null ? sceneConfigProvider.getActiveScene() : null;
        return activeScene != null && activeScene.isOrderPoolEnabled();
    }

    /**
     * 是否允许出库缓存区腾位（VACATE）兜底。
     * <p>腾位兜底是"移动空架仓库"场景独享能力：出库缓存区无 FREE 位置时，将缓存区内的
     * 可移动空架（HAS_RACK）搬到其它区域腾出位置。无空架模式下（无接驳位 NO_DOCK /
     * 固定支架 noRackMode=true）仓库不存在可搬走的空架，腾位无意义，不应触发。</p>
     */
    private boolean isOutboundVacateEnabled() {
        SceneConfig activeScene = sceneConfigProvider != null ? sceneConfigProvider.getActiveScene() : null;
        if (activeScene == null) {
            // 无场景配置时保持旧行为（允许腾位兜底）
            return true;
        }
        // 与 SceneRouter.isNoRackMode() 语义一致：isNoDock() || isNoRackMode() → 无空架 → 禁止腾位
        return !activeScene.isNoDock() && !activeScene.isNoRackMode();
    }

    // ── 蓄单池入池逻辑 ──

    private Map<String, Object> inboundToPool(String taskNo, String fromCode, String toCode, Integer maxHeight,
                                              int priority, TaskSource source) {
        if (taskPlanStore.exists(taskNo) || (orderPoolService != null && orderPoolService.contains(taskNo))) {
            throw new RuntimeException("任务号重复，已存在执行中/蓄单池中: " + taskNo);
        }

        Position fromPos = positionService.getPosition(fromCode);
        if (fromPos == null) throw new RuntimeException("入库源位置不存在: " + fromCode);

        // 从任务流向规则获取入库校验参数
        TaskFlowRules.FlowRule inboundRule = getFlowRule("INBOUND");

        // 源位区域校验
        List<String> allowedSourceZones = inboundRule != null ? inboundRule.getSourceZones() : null;
        if (allowedSourceZones != null && !allowedSourceZones.isEmpty()
                && !allowedSourceZones.contains(fromPos.getZoneType().name())) {
            throw new RuntimeException(String.format("入库源位置区域错误: %s (所属区域=%s, 允许=%s)",
                    fromCode, fromPos.getZoneCode(), String.join("/", allowedSourceZones)));
        }
        // 源位状态校验（空字符串跳过）
        String srcExpect = inboundRule != null ? inboundRule.getSourceExpect() : null;
        if (srcExpect != null && !srcExpect.isEmpty()
                && fromPos.getState() != PositionState.valueOf(srcExpect)) {
            throw new RuntimeException(String.format("入库源位置状态不满足: %s (当前=%s, 期望=%s)",
                    fromCode, fromPos.getState().getDesc(), srcExpect));
        }

        Position toPos = positionService.getPosition(toCode);
        if (toPos == null) throw new RuntimeException("入库目标位置不存在: " + toCode);
        // 目标位区域校验
        List<String> allowedTargetZones = inboundRule != null ? inboundRule.getTargetZones() : null;
        if (allowedTargetZones != null && !allowedTargetZones.isEmpty()
                && !allowedTargetZones.contains(toPos.getZoneType().name())) {
            throw new RuntimeException(String.format("入库目标位置区域错误: %s (所属区域=%s, 允许=%s)",
                    toCode, toPos.getZoneCode(), String.join("/", allowedTargetZones)));
        }
        // 目标位状态校验（空字符串跳过）
        String tgtExpect = inboundRule != null ? inboundRule.getTargetExpect() : null;
        if (tgtExpect != null && !tgtExpect.isEmpty()
                && toPos.getState() != PositionState.valueOf(tgtExpect)) {
            throw new RuntimeException(String.format("入库目标位置状态不满足: %s (当前=%s, 期望=%s)",
                    toCode, toPos.getState().getDesc(), tgtExpect));
        }

        String aisleCode = positionService.getAisleCode(toCode);
        if (aisleCode == null) {
            log.warn("[蓄单池-入库] 无法推断巷道，改为直接编排: taskNo={}, toCode={}", taskNo, toCode);
            return inboundDirect(taskNo, fromCode, toCode, maxHeight, source);
        }

        PooledOrder order = new PooledOrder(taskNo, "INBOUND", fromCode, toCode, aisleCode, priority, source, maxHeight);
        if (!orderPoolService.addOrder(order))
            throw new RuntimeException("订单入池失败（可能任务号重复）: " + taskNo);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "入库订单已入蓄单池: " + taskNo);
        result.put("taskNo", taskNo);
        result.put("aisleCode", aisleCode);
        result.put("poolSize", orderPoolService.getCurrentSize());
        return result;
    }

    private Map<String, Object> outboundToPool(String taskNo, String fromCode, String toCode,
                                               int priority, TaskSource source) {
        if (taskPlanStore.exists(taskNo) || (orderPoolService != null && orderPoolService.contains(taskNo))) {
            throw new RuntimeException("任务号重复，已存在执行中/蓄单池中: " + taskNo);
        }

        Position fromPos = positionService.getPosition(fromCode);
        if (fromPos == null) throw new RuntimeException("出库源位置不存在: " + fromCode);

        // 从任务流向规则获取出库校验参数
        TaskFlowRules.FlowRule outboundRule = getFlowRule("OUTBOUND");

        // 源位区域校验
        List<String> allowedSourceZones = outboundRule != null ? outboundRule.getSourceZones() : null;
        if (allowedSourceZones != null && !allowedSourceZones.isEmpty()
                && !allowedSourceZones.contains(fromPos.getZoneType().name())) {
            throw new RuntimeException(String.format("出库源位置区域错误: %s (所属区域=%s, 允许=%s)",
                    fromCode, fromPos.getZoneCode(), String.join("/", allowedSourceZones)));
        }
        // 源位状态校验（空字符串跳过）
        String srcExpect = outboundRule != null ? outboundRule.getSourceExpect() : null;
        if (srcExpect != null && !srcExpect.isEmpty()
                && fromPos.getState() != PositionState.valueOf(srcExpect)) {
            throw new RuntimeException(String.format("出库源位置状态不满足: %s (当前=%s, 期望=%s)",
                    fromCode, fromPos.getState().getDesc(), srcExpect));
        }

        String aisleCode = positionService.getAisleCode(fromCode);
        if (aisleCode == null) {
            log.warn("[蓄单池-出库] 无法推断巷道编码，回退到直接编排: taskNo={}, fromCode={}", taskNo, fromCode);
            return outboundDirect(taskNo, fromCode, toCode, source);
        }

        // 目标位置：WMS 指定 toCode 时校验区域/状态并锁定（状态不符合直接报错）；
        // 未指定则系统自动分配
        String targetCode;
        if (toCode != null && !toCode.trim().isEmpty()) {
            targetCode = taskOrchestrator.validateAndLockOutboundTarget(toCode, fromCode, taskNo);
            if (targetCode == null) {
                throw new RuntimeException("出库任务目标位置校验失败: " + taskOrchestrator.getLastFailureSummary());
            }
        }

        // 入池不再预分配目标位（也不再生成腾位任务）：目标位统一由出池编排时自动分配
        // WMS 接收时不回传 toCode，任务进入 CREATED 状态时通过回调携带最终目标位。
        PooledOrder order = new PooledOrder(taskNo, "OUTBOUND", fromCode, toCode, aisleCode, priority, source);
        if (!orderPoolService.addOrder(order)) {
            throw new RuntimeException("订单入池失败（可能任务号重复）: " + taskNo);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "出库订单已入蓄单池: " + taskNo);
        result.put("taskNo", taskNo);
        result.put("aisleCode", aisleCode);
        result.put("poolSize", orderPoolService.getCurrentSize());
        return result;
    }

    // ── 即时编排逻辑 ──

    private Map<String, Object> inboundDirect(String taskNo, String fromCode, String toCode, Integer maxHeight, TaskSource source) {
        if (taskPlanStore.exists(taskNo))
            throw new RuntimeException("任务号重复，已存在执行中/待执行的任务: " + taskNo);

        TaskPlan plan = taskOrchestrator.buildInboundPlan(taskNo, fromCode, toCode);
        if (plan == null) {
            String detail = taskOrchestrator.getLastFailureSummary();
            throw new RuntimeException("入库任务编排失败: " + detail);
        }
        plan.setSource(source);
        plan.setMaxHeightOnLastStep(maxHeight);  // 最大堆高写入最后一步（CARRY）

        if (!taskPlanStore.savePlan(plan))
            throw new RuntimeException("入库任务持久化失败: " + taskNo);

        submitFirstStep(plan, "入库", taskNo);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "入库任务已下发: " + taskNo);
        result.put("taskNo", taskNo);
        result.put("taskType", plan.getTaskType());
        result.put("totalSteps", plan.getTotalSteps());
        return result;
    }

    private Map<String, Object> outboundDirect(String taskNo, String fromCode, String toCode, TaskSource source) {
        if (taskPlanStore.exists(taskNo))
            throw new RuntimeException("任务号重复，已存在执行中/待执行的任务: " + taskNo);

        TaskPlan plan = taskOrchestrator.buildOutboundPlan(taskNo, fromCode, toCode);
        if (plan == null) {
            String detail = taskOrchestrator.getLastFailureSummary();
            // 腾位兜底：仅当自动分配出库缓存区无可用位置且当前场景支持腾位（移动空架仓库）时才生成腾位任务。
            // WMS 指定 toCode 时校验失败（区域/状态不符）不属于无位置，直接报错不触发腾位。
            if (StringUtils.isBlank(toCode)
                    && isOutboundVacateEnabled()
                    && taskOrchestrator.isLastOutboundTargetNoFree()) {
                Map<String, Object> vacateResult = tryVacateAndSubmit(taskNo);
                if (vacateResult != null) {
                    return vacateResult;
                }
            }
            throw new RuntimeException("出库任务编排失败: " + detail);
        }
        plan.setSource(source);

        if (!taskPlanStore.savePlan(plan))
            throw new RuntimeException("出库任务持久化失败（可能任务号重复）: " + taskNo);

        submitFirstStep(plan, "出库", taskNo);

        TaskStep lastStep = plan.getAllSteps().get(plan.getTotalSteps() - 1);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "出库任务已下发: " + taskNo);
        result.put("taskNo", taskNo);
        result.put("taskType", plan.getTaskType());
        result.put("totalSteps", plan.getTotalSteps());
        result.put("toCode", lastStep.getToPosition());
        return result;
    }

    private Map<String, Object> moveDirect(String taskNo, String fromCode, String toCode, Integer maxHeight, TaskSource source) {
        if (taskPlanStore.exists(taskNo))
            throw new RuntimeException("任务号重复，已存在执行中/待执行的任务: " + taskNo);

        TaskPlan plan = taskOrchestrator.buildMovePlan(taskNo, fromCode, toCode);
        if (plan == null) {
            String detail = taskOrchestrator.getLastFailureSummary();
            throw new RuntimeException("移库任务编排失败: " + detail);
        }
        plan.setSource(source);

        // 移库最大堆高（可选）写入最后一步（CARRY 搬运到存储位）
        if (maxHeight != null) {
            plan.setMaxHeightOnLastStep(maxHeight);
        }

        if (!taskPlanStore.savePlan(plan))
            throw new RuntimeException("移库任务持久化失败: " + taskNo);

        submitFirstStep(plan, "移库", taskNo);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "移库任务已下发: " + taskNo);
        result.put("taskNo", taskNo);
        result.put("taskType", plan.getTaskType());
        result.put("totalSteps", plan.getTotalSteps());
        return result;
    }

    private void submitFirstStep(TaskPlan plan, String taskType, String taskNo) {
        try {
            TaskStep firstStep = plan.getAllSteps().get(0);
            agvTaskQueue.submit(firstStep.getVehicleClass(), firstStep);
        } catch (Exception e) {
            log.error("[WMS-{}] 提交AGV队列失败，回滚任务: {}", taskType, taskNo, e);
            taskPlanStore.cancelPlan(taskNo);
            positionService.rollbackPositionsByTaskNo(taskNo);
            throw new RuntimeException(taskType + "任务提交AGV队列失败: " + taskNo, e);
        }
    }

    // ── 腾位兜底 ──

    /**
     * 出库缓存区无 FREE 时的腾位兜底：
     * 生成独立的 MOVE 腾位任务，将 OUTBOUND_BUFFER 的 HAS_RACK 搬去 DOCK FREE。
     * WMS 下次重试出库时 OUTBOUND_BUFFER 已有 FREE 位置。
     *
     * @param originalTaskNo 原出库任务号
     * @return 成功返回结果 map；失败返回 null（让调用方走原有错误路径）
     */
    private Map<String, Object> tryVacateAndSubmit(String originalTaskNo) {
        String vacateTaskNo = "VACATE-" + VACATE_SEQ.incrementAndGet();

        if (taskPlanStore.exists(vacateTaskNo)) {
            log.warn("[腾位] 任务号冲突，跳过: {}", vacateTaskNo);
            return null;
        }

        TaskPlan plan = taskOrchestrator.tryVacateOutboundBuffer(vacateTaskNo);
        if (plan == null) {
            log.warn("[腾位] 腾位任务生成失败，原出库任务={}", originalTaskNo);
            return null;
        }
        plan.setSource(TaskSource.SYSTEM);

        if (!taskPlanStore.savePlan(plan)) {
            log.warn("[腾位] 腾位任务持久化失败: {}", vacateTaskNo);
            return null;
        }

        submitFirstStep(plan, "腾位", vacateTaskNo);

        log.info("[腾位] 已下发腾位任务: {}, 原出库任务={}", vacateTaskNo, originalTaskNo);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", false);
        result.put("message", "出库缓存区已满，已生成腾位任务(" + vacateTaskNo
                + ")，WMS 可稍后重试出库任务(" + originalTaskNo + ")");
        result.put("taskNo", vacateTaskNo);
        result.put("originalTaskNo", originalTaskNo);
        result.put("taskType", "MOVE");
        result.put("reason", "OUTBOUND_BUFFER_FULL");
        return result;
    }

    // ── 蓄单池取消 ──

    private Map<String, Object> cancelPooledOrder(String taskNo) {
        // OrderPoolService.cancelOrder 内部已处理出库订单的预占位置回滚，无需重复调用
        if (orderPoolService != null && orderPoolService.cancelOrder(taskNo)) {
            // 池内（含暂存区）已全部取消：立即复位编排器，与"清空蓄单池"表现一致。
            // 否则重试节奏/活跃巷道残留，取消响应返回后界面仍是"重试中"倒计时，
            // 要等编排线程退出或下一次轮询才回到待命。
            if (orderPoolService.getCurrentSize() == 0
                    && orderPoolService.getOrchestratingSize() == 0
                    && orderPoolOrchestrator != null) {
                orderPoolOrchestrator.resetForPoolClear();
            }
            // 回调 WMS：蓄单池订单已取消（通过 TaskStatusNotifier SPI，宿主实现）
            PooledOrder cancelledOrder = orderPoolService.getCancelledOrder(taskNo);
            if (cancelledOrder != null && taskStatusNotifier != null) {
                taskStatusNotifier.notifyPooledOrderStatus(
                        taskNo, "CANCELLED", cancelledOrder.getSource(),
                        cancelledOrder.getTaskType(), cancelledOrder.getFromCode(), cancelledOrder.getToCode());
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("message", "蓄单池订单已取消: " + taskNo);
            result.put("taskNo", taskNo);
            result.put("source", "ORDER_POOL");
            return result;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", false);
        result.put("message", "任务不存在: " + taskNo);
        result.put("taskNo", taskNo);
        return result;
    }

    // ================= 任务流向规则辅助 =================

    /**
     * 从当前激活场景配置中获取指定任务类型的流向规则
     */
    private TaskFlowRules.FlowRule getFlowRule(String taskType) {
        SceneConfig scene = sceneConfigProvider != null ? sceneConfigProvider.getActiveScene() : null;
        TaskFlowRules rules = TaskFlowRules.parse(scene != null ? scene.getTaskFlowRules() : null);
        return rules.getRule(taskType);
    }
}
