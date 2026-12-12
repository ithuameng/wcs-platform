package com.warehouse.wcs.service.task;

import com.warehouse.wcs.service.orchestration.StepBuilder;

import com.warehouse.wcs.constant.DirectionAisleSource;
import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.constant.TaskDirection;
import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.exception.ServiceException;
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
import com.warehouse.wcs.service.orchestration.LifoChainPlanner;
import com.warehouse.wcs.service.orchestration.OrderPoolOrchestrator;
import com.warehouse.wcs.service.orchestration.SegmentSpec;
import com.warehouse.wcs.service.orchestration.TaskOrchestrator;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.pool.AccumulationTimer;
import com.warehouse.wcs.kernel.port.OrderPoolProvider;
import com.warehouse.wcs.spi.PositionPort;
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
 * <p>蓄单池三件套（OrderPoolProvider / AccumulationTimer / OrderPoolOrchestrator）为可选依赖，
 * 未注入时任务走即时编排路径。</p>
 */
@Service
public class TaskCommandService {
    @Autowired
    private DirectionRegistry directionRegistry;

    @Autowired
    private StepBuilder stepBuilder = StepBuilder.defaults();


    private static final Logger log = LoggerFactory.getLogger(TaskCommandService.class);

    /** 默认优先级（数值越小越优先）：未指定 priority 的订单使用该值 */
    public static final int DEFAULT_PRIORITY = 99;

    /** 腾位任务号自增计数器 */
    private static final AtomicLong VACATE_SEQ = new AtomicLong(System.currentTimeMillis());

    private final PositionPort positionService;
    private final TaskOrchestrator taskOrchestrator;
    private final TaskPlanStorePort taskPlanStore;
    private final AgvTaskQueue agvTaskQueue;
    private final StepExecutor stepExecutor;

    // 场景配置提供者（SPI，可选 —— 无实现时跳过任务流向校验）
    private SceneConfigProvider sceneConfigProvider;

    // 状态通知（SPI，可选 —— 无实现时静默跳过）
    private TaskStatusNotifier taskStatusNotifier;

    // 蓄单池相关（未启用时为 null）
    private OrderPoolProvider orderPoolService;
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
    public void setOrderPoolProvider(OrderPoolProvider orderPoolService) {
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

    /** LIFO 倒库链规划器（可选依赖：无地堆库位的部署可不装配，LIFO 方向不可用） */
    @Autowired(required = false)
    private LifoChainPlanner lifoChainPlanner;

    public TaskCommandService(PositionPort positionService,
                              TaskOrchestrator taskOrchestrator,
                              TaskPlanStorePort taskPlanStore,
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
        TaskDirection direction = directionRegistry.require(directionCode);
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

        // 目标位在入池阶段只做存在性检查：区域/状态校验与预锁一律推迟到出池编排
        // （编排失败订单回池重试），避免 WMS 指定目标位时因瞬时被占/状态不符被直接拒单。
        // 源位校验仍即时执行（源位不参与排队，不存在"晚点就好了"的场景）。
        if (StringUtils.isNotBlank(toCode) && positionService.getPosition(toCode) == null) {
            throw new RuntimeException(direction.getDisplayName() + "目标位置不存在: " + toCode);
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
            plan.setMaxHeightOnLastStep(maxHeight, stepBuilder);
        }
        if (!taskPlanStore.savePlan(plan)) {
            // 持久化失败（如步骤列约束冲突）：任务单整体回滚，同步释放编排期预锁，
            // 避免任务号不存在而库位仍被其锁定（孤儿锁）
            positionService.rollbackPositionsByTaskNo(taskNo);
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
        // 业务目标位（TARGET_MOVE 的 to），不能取最后一步——遮挡链最后一步是回迁落点，
        // 会对调用方造成"出到了栈内"的误导
        result.put("toCode", plan.getToCode());
        return result;
    }

    // ================= LIFO 倒库链任务（P2） =================

    /**
     * LIFO 倒库链任务建单：WMS 只传最终动作（出库/移库/入库），
     * WCS 调 LifoChainPlanner 自动拆解 REHANDLE_OUT → TARGET_MOVE → REHANDLE_BACK 链。
     *
     * <p>与 {@link #directionDirect} 的区别：不走通用编排器/蓄单池，规划成功即保存并投递 AGV；
     * plan.taskType 固化为方向码（LIFO_OUTBOUND / LIFO_MOVE / LIFO_INBOUND），
     * chainNo = taskNo（单任务单链）。</p>
     *
     * @param directionCode LIFO_OUTBOUND / LIFO_MOVE / LIFO_INBOUND
     * @param fromCode      源位置（出库=目标库位，移库=源库位，入库=来源位）
     * @param toCode        出库=发货位/目标位；移库/入库=目标栈编码
     */
    public Map<String, Object> processLifoChain(String directionCode, String taskNo,
                                                String fromCode, String toCode, TaskSource source) {
        checkDirectionAllowedByScene(directionCode);
        if (lifoChainPlanner == null) {
            throw new RuntimeException("LIFO 规划器未装配（当前部署未启用地堆库区能力）: " + directionCode);
        }
        if (taskPlanStore.exists(taskNo)) {
            throw new RuntimeException("任务号重复，已存在执行中/待执行的任务: " + taskNo);
        }
        // 移库/入库的目标参数按栈编码解释：调用方（网格视图点选）传库位码时自动换算为其所属栈；
        // 直接传栈编码时 getPosition 查不到，原样使用
        if (!DirectionRegistry.LIFO_OUTBOUND.equals(directionCode) && toCode != null) {
            Position toPos = positionService.getPosition(toCode);
            if (toPos != null && toPos.getStackCode() != null) {
                toCode = toPos.getStackCode();
            }
        }
        TaskPlan plan = lifoChainPlanner.planByDirection(directionCode, taskNo, fromCode, toCode);
        if (plan == null) {
            // 带结构化码抛出：资源被其他在途任务锁定时 code=40901（RESOURCE_LOCKED），
            // 上层（WMS）可据码判定"暂时不可用、稍后自动重试"，非锁定类失败 code 为 null
            throw new ServiceException("LIFO任务编排失败: " + lifoChainPlanner.getLastFailureSummary(),
                lifoChainPlanner.getLastFailureCode());
        }
        plan.setSource(source);
        plan.setTaskType(directionCode);

        if (!taskPlanStore.savePlan(plan)) {
            // 持久化失败：任务单整体回滚，同步释放编排期预锁，避免孤儿锁
            positionService.rollbackPositionsByTaskNo(taskNo, true);
            throw new RuntimeException("LIFO任务持久化失败: " + taskNo);
        }
        submitFirstStep(plan, "LIFO", taskNo);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "LIFO任务已下发: " + taskNo);
        result.put("taskNo", taskNo);
        result.put("directionCode", directionCode);
        result.put("chainNo", plan.getChainNo());
        result.put("taskType", plan.getTaskType());
        result.put("totalSteps", plan.getTotalSteps());
        // 遮挡链的末步是 REHANDLE_BACK 回迁落点，不是业务目标；toCode 必须取计划目标
        if (plan.getToCode() != null) {
            result.put("toCode", plan.getToCode());
        }
        return result;
    }

    /**
     * 批量 LIFO 倒库链任务建单：同源栈多个源位合并为<b>一条</b>任务链，只做一轮解阻。
     *
     * <p>对比逐支架建单：每个支架各自建链时，同栈的遮挡支架会被每个支架各倒出/回迁一次
     * （N 个目标位合计 2N 次遮挡搬动）；本方法一次倒出、依次搬运、一次回迁（2 次）。
     * chainNo = taskNo（单任务单链），与单源位版本语义一致，便于 WES 侧复用回调落位逻辑。</p>
     *
     * @param directionCode LIFO_OUTBOUND / LIFO_INBOUND
     * @param fromCodes     同源栈的源位列表（≥1；出库=存储区目标位，入库=收货来源位）
     * @param toCodes       目标：出库取首个（发货位/目标栈编码）并被全部源位共用；
     *                      入库为目标栈编码，长度 1 广播，否则与 fromCodes 一一对应
     */
    public Map<String, Object> processLifoChainBatch(String directionCode, String taskNo,
                                                     List<String> fromCodes, List<String> toCodes,
                                                     TaskSource source) {
        if (lifoChainPlanner == null) {
            throw new RuntimeException("LIFO 规划器未装配（当前部署未启用地堆库区能力）: " + directionCode);
        }
        if (taskPlanStore.exists(taskNo)) {
            throw new RuntimeException("任务号重复，已存在执行中/待执行的任务: " + taskNo);
        }
        TaskPlan plan = lifoChainPlanner.planBatchByDirection(directionCode, taskNo, fromCodes, toCodes);
        if (plan == null) {
            throw new ServiceException("LIFO批量任务编排失败: " + lifoChainPlanner.getLastFailureSummary(),
                lifoChainPlanner.getLastFailureCode());
        }
        plan.setSource(source);
        plan.setTaskType(directionCode);

        if (!taskPlanStore.savePlan(plan)) {
            positionService.rollbackPositionsByTaskNo(taskNo, true);
            throw new RuntimeException("LIFO批量任务持久化失败: " + taskNo);
        }
        submitFirstStep(plan, "LIFO", taskNo);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "LIFO批量任务已下发: " + taskNo);
        result.put("taskNo", taskNo);
        result.put("directionCode", directionCode);
        result.put("chainNo", plan.getChainNo());
        result.put("taskType", plan.getTaskType());
        result.put("totalSteps", plan.getTotalSteps());
        result.put("sourceCount", fromCodes == null ? 0 : fromCodes.size());
        if (plan.getToCode() != null) {
            result.put("toCode", plan.getToCode());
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

        if (!taskPlanStore.savePlan(plan)) {
            // 持久化失败：任务单整体回滚，同步释放全部点位预锁，避免孤儿锁
            positionService.rollbackPositionsByTaskNo(taskNo);
            throw new RuntimeException("多点任务持久化失败: " + taskNo);
        }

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
        if (!taskPlanStore.savePlan(plan)) {
            // 持久化失败：任务单整体回滚，同步释放全部点位预锁，避免孤儿锁
            positionService.rollbackPositionsByTaskNo(taskNo);
            throw new RuntimeException("多点任务持久化失败: " + taskNo);
        }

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

        // 5. 回滚已锁定的仓位（LIFO 链允许 STORAGE 恢复到 HAS_RACK）
        int rolledBack = positionService.rollbackPositionsByTaskNo(
                taskNo, plan.getChainNo() != null);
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

        // LIFO 链允许中途取消：已倒出的支架由 cancelPlan 按已 DONE 的 REHANDLE_OUT
        // 生成反向回迁补偿，不能沿用普通任务「取货后不可取消」的守卫
        if (plan.getChainNo() != null) {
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

    /**
     * 场景「任务开关」校验：当前激活场景明确禁用了该方向时抛 IllegalStateException。
     *
     * <p>方向开关的常规校验点在 {@code StrategyChainPlanner.buildPlanByDirection}
     * （调 SceneRouter.checkDirectionAllowed），但 LIFO 倒库链等直连入口
     * 不走通用编排器，不会经过该处，必须在入口显式校验，否则场景配置里
     * 关掉该方向后仍能建单。</p>
     *
     * <p>与 SceneRouter.checkDirectionAllowed 的差异：仅当场景的 enabledDirections
     * <b>非空且不含该方向</b>时才拒绝。空列表/NULL 视为"未配置方向开关"（老场景、
     * 未经过新前端保存的场景），此时保持原有可用性——否则 LIFO 这类不在旧四列兜底
     * 枚举内的方向会被整体误禁。无激活场景或宿主未实现 SceneConfigProvider 时同样不拦截。</p>
     */
    private void checkDirectionAllowedByScene(String directionCode) {
        if (sceneConfigProvider == null || StringUtils.isBlank(directionCode)) {
            return;
        }
        SceneConfig activeScene = sceneConfigProvider.getActiveScene();
        if (activeScene == null) {
            return;
        }
        List<String> enabled = activeScene.getEnabledDirections();
        if (enabled == null || enabled.isEmpty()) {
            return;
        }
        if (!activeScene.isDirectionEnabled(directionCode)) {
            throw new IllegalStateException("当前场景 '" + activeScene.getSceneName()
                    + "' 不允许任务方向 " + directionCode);
        }
    }

    private void submitFirstStep(TaskPlan plan, String taskType, String taskNo) {
        try {
            // 并行汇聚感知：计划首步处于并行组时，需同时下发各分支头步；串行计划等价于仅下发首步
            for (TaskStep step : plan.getReadySteps()) {
                agvTaskQueue.submit(step.getVehicleClass(), step);
            }
        } catch (Exception e) {
            log.error("[WMS-{}] 提交AGV队列失败，回滚任务: {}", taskType, taskNo, e);
            taskPlanStore.cancelPlan(taskNo);
            positionService.rollbackPositionsByTaskNo(taskNo, plan.getChainNo() != null);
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
        // OrderPoolProvider.cancelOrder 内部已处理出库订单的预占位置回滚，无需重复调用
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
