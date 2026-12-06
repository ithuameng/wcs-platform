package com.warehouse.wcs.service.task;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.exception.ExceptionService;
import com.warehouse.wcs.service.task.gate.DispatchGate;
import com.warehouse.wcs.service.task.retry.StepRetryScheduler;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.task.step.DispatchHandler;
import com.warehouse.wcs.service.task.step.LockHandler;
import com.warehouse.wcs.service.task.step.StepCompletionGateway;
import com.warehouse.wcs.service.task.step.StepContext;
import com.warehouse.wcs.service.task.step.StepHandler;
import com.warehouse.wcs.service.task.step.StepKindDescriptor;
import com.warehouse.wcs.service.task.step.StepKindRegistry;
import com.warehouse.wcs.service.task.step.StepRuntime;
import com.warehouse.wcs.service.task.step.ValidateHandler;
import com.warehouse.wcs.service.task.step.signal.SignalWaitManager;
import com.warehouse.wcs.spi.AgvDriver;
import com.warehouse.wcs.spi.RcsInstance;
import com.warehouse.wcs.spi.RcsRouter;
import com.warehouse.wcs.utils.SnowflakeIdGenerator;
import org.springframework.beans.factory.ObjectProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

/**
 * 步骤执行器——薄编排层。
 *
 * <p>Phase 1-3（同步责任链）已拆分为独立 Handler：
 * {@link ValidateHandler} → {@link LockHandler} → {@link DispatchHandler}</p>
 *
 * <p>Phase 4-5（异步回调处理）保留在本类：
 * RCS 回调 → 取货完成 → AGV 完成 → 下一步投递</p>
 *
 * <p>S2 步骤执行框架：本类瘦身为按 kind 分发的外壳（实现 {@link StepCompletionGateway}），
 * 运输启动逻辑平移至 {@code VehicleMoveRuntime}。双路径开关
 * {@code feature.step-runtime.enabled}（默认 false 走老路径），老路径保留一个版本周期。</p>
 */
@Component
public class StepExecutor implements AgvTaskQueue.StepExecutorCallback, StepCompletionGateway {

    private static final Logger log = LoggerFactory.getLogger(StepExecutor.class);

    private final PositionService positionService;
    private final AgvTaskQueue agvTaskQueue;
    private final TaskPlanStore taskPlanStore;
    private final AgvDriver agvDriver;
    private final StepKindRegistry stepKindRegistry;
    private final SignalWaitManager signalWaitManager;
    private final CompensationService compensationService;
    private final ExceptionService exceptionService;
    private final DispatchGate dispatchGate;
    /** 延迟重试调度：退避在独立线程池里等，绝不阻塞回调线程；声明式重试策略由其统一消费 */
    private final StepRetryScheduler retryScheduler;
    /** RCS 路由器（多 RCS：按 step 品类解析实例，用于补偿/取消下发到正确实例；无实现时返回 null） */
    private final ObjectProvider<RcsRouter> rcsRouterProvider;

    /** S2 双路径开关：true=按 kind 分发到 StepRuntime 插件；false=本类老路径（原逻辑不动） */
    @org.springframework.beans.factory.annotation.Value("${feature.step-runtime.enabled:false}")
    private boolean runtimeEnabled;

    /** Phase 1-3 同步处理链（不可变注册顺序） */
    private final List<StepHandler> syncChain;

    /** 等待 RCS 回调的步骤（key=stepId/batchNumber） */
    private final Map<String, TaskStep> pendingSteps = new ConcurrentHashMap<>();

    /** FROM 位已提前释放的步骤标记 */
    private final Map<String, Boolean> fromReleasedSteps = new ConcurrentHashMap<>();

    /** RCS 异常 status=6 后等待恢复的步骤（key=batchNumber），status=4 可从此恢复 */
    private final Map<String, TaskStep> recoverySteps = new ConcurrentHashMap<>();

    /** 发生过「FROM位补偿回锁」的步骤（key=stepId），任务完成时定向释放其补偿锁：
     *  覆盖两条路径——①失败补偿 compensateReleasedPositions 回锁；②TO位解锁失败回锁FROM */
    private final Set<String> compensatedSteps = ConcurrentHashMap.newKeySet();

    /**
     * 正在执行的补偿步骤（key=补偿步骤自己的 stepId/batchNumber）。
     * 独立于 {@link #pendingSteps}：补偿步骤不能混进正常回调链，否则会推进 plan 编排状态机。
     */
    private final Map<String, CompensationTask> compensationTasks = new ConcurrentHashMap<>();

    /** 补偿步骤与原步骤的绑定 */
    private static final class CompensationTask {
        final TaskStep compStep;
        final TaskStep originStep;

        CompensationTask(TaskStep compStep, TaskStep originStep) {
            this.compStep = compStep;
            this.originStep = originStep;
        }
    }

    public StepExecutor(PositionService positionService,
                        AgvTaskQueue agvTaskQueue,
                        TaskPlanStore taskPlanStore,
                        AgvDriver agvDriver,
                        StepKindRegistry stepKindRegistry,
                        SignalWaitManager signalWaitManager,
                        CompensationService compensationService,
                        ExceptionService exceptionService,
                        DispatchGate dispatchGate,
                        StepRetryScheduler retryScheduler,
                        ValidateHandler validateHandler,
                        LockHandler lockHandler,
                        DispatchHandler dispatchHandler,
                        ObjectProvider<RcsRouter> rcsRouterProvider) {
        this.positionService = positionService;
        this.agvTaskQueue = agvTaskQueue;
        this.taskPlanStore = taskPlanStore;
        this.agvDriver = agvDriver;
        this.stepKindRegistry = stepKindRegistry;
        this.signalWaitManager = signalWaitManager;
        this.compensationService = compensationService;
        this.exceptionService = exceptionService;
        this.dispatchGate = dispatchGate;
        this.retryScheduler = retryScheduler;
        this.rcsRouterProvider = rcsRouterProvider;

        // 硬编码注册顺序，不搞动态加载
        List<StepHandler> chain = new ArrayList<>(3);
        chain.add(validateHandler);
        chain.add(lockHandler);
        chain.add(dispatchHandler);
        this.syncChain = Collections.unmodifiableList(chain);
    }

    @PostConstruct
    public void init() {
        this.agvTaskQueue.setExecutor(this);
    }

    /**
     * 恢复取货完成标记：从 TaskPlanStore 已恢复的 planMap 中读取持久化的 pickupCompleted 标记，
     * 重建内存中的 fromReleasedSteps 映射。
     * 必须在 TaskPlanStore Phase 1 (recoverFromDb) 和 Phase 2 (resumeExecution) 之后执行，
     * 使用 @Order(1) 保证在 resumeExecution 的 @Order(0) 之后触发。
     */
    @EventListener(ApplicationReadyEvent.class)
    @org.springframework.core.annotation.Order(1)
    public void rebuildFromReleasedSteps() {
        Collection<TaskPlan> allPlans = taskPlanStore.getAllPlans();
        int recovered = 0;
        for (TaskPlan plan : allPlans) {
            for (TaskStep step : plan.getAllSteps()) {
                if (step.isPickupCompleted() && step.getStatus().isExecuting()) {
                    fromReleasedSteps.put(step.getStepId(), true);
                    recovered++;
                    log.info("恢复取货完成标记: stepId={}, taskNo={}, stepNo=#{}",
                            step.getStepId(), step.getTaskNo(), step.getStepNo());
                }
            }
        }
        if (recovered > 0) {
            log.info("取货完成标记恢复完成: {} 个步骤", recovered);
        }
    }

    /**
     * S2 新框架恢复：扫描 status=EXECUTING 的步骤，逐条调 runtime.rehydrate()。
     *
     * <p>仅 {@code feature.step-runtime.enabled=true} 时生效。
     * VehicleMoveRuntime.rehydrate 只做"已有 AGV 指令 → 注册等待回调"（与队列恢复路径
     * resumeExecution 幂等），不重复触发整链执行；单条失败不阻断其余步骤恢复。</p>
     */
    @EventListener(ApplicationReadyEvent.class)
    @org.springframework.core.annotation.Order(2)
    public void rehydrateExecutingSteps() {
        if (!runtimeEnabled) {
            return;
        }
        int rehydrated = 0;
        for (TaskPlan plan : taskPlanStore.getAllPlans()) {
            for (TaskStep step : plan.getAllSteps()) {
                if (!step.getStatus().isExecuting()) {
                    continue;
                }
                StepRuntime runtime = stepKindRegistry.resolveRuntime(step.getKind());
                if (runtime == null) {
                    log.warn("rehydrate 跳过未注册种类: stepId={}, kind={}", step.getStepId(), step.getKind());
                    continue;
                }
                try {
                    runtime.rehydrate(new StepContext(step, this));
                    rehydrated++;
                } catch (Exception e) {
                    log.error("rehydrate 失败: stepId={}, taskNo={}", step.getStepId(), step.getTaskNo(), e);
                }
            }
        }
        if (rehydrated > 0) {
            log.info("S2 runtime rehydrate 完成: {} 个 EXECUTING 步骤", rehydrated);
        }
    }

    // ==================== Phase 1-3：同步责任链 ====================

    @Override
    public void executeStep(TaskStep step) {
        log.info("==================================================");
        log.info("开始执行 {} (AGV={})", step, step.getAssignedAgvId());
        log.info("==================================================");

        // P4-2 派单门禁：四证不全 → BLOCKED（不算失败、不烧重试次数、不落异常单）
        String blockReason = dispatchGate.check(step);
        if (blockReason != null) {
            blockStep(step, blockReason);
            return;
        }

        // S2 双路径开关：新框架按 kind 分发到 runtime 插件（未注册种类 → 明确失败，不静默吞掉）
        if (runtimeEnabled) {
            StepRuntime runtime = stepKindRegistry.resolveRuntime(step.getKind());
            if (runtime == null) {
                failStep(step, "未注册的步骤种类(kind=" + step.getKind() + ")，无法执行");
                return;
            }
            StepKindDescriptor desc = stepKindRegistry.descriptor(step.getKind());
            // S3：非车辆步骤没有 DispatchHandler 的"置 EXECUTING + 持久化"环节，
            // 在 start 前补齐——看门狗扫描与重启 rehydrate 都以 EXECUTING 为口径，
            // 缺这一步会导致 SIGNAL_WAIT/SIGNAL_WRITE 永远停在 PENDING（rehydrate 成死代码）
            if (desc != null && !desc.requiresVehicle()) {
                step.setStatus(StepStatus.EXECUTING);
                taskPlanStore.onStepExecuting(step);
            }
            runtime.start(new StepContext(step, this));
            return;
        }

        // ── 老路径（原逻辑不动，保留一个版本周期） ──

        // 老路径没有非车辆分支：SIGNAL_WAIT/SIGNAL_WRITE 会误入车辆责任链（校验/锁位/派车），
        // 必须明确失败，绝不静默误派车
        StepKindDescriptor kindDesc = stepKindRegistry.descriptor(step.getKind());
        if (kindDesc != null && !kindDesc.requiresVehicle()) {
            failStep(step, "非车辆步骤(kind=" + step.getKind()
                    + ")需 feature.step-runtime.enabled=true 才能执行，当前开关未开启");
            return;
        }

        // 恢复路径：AGV 指令已下发，库位锁已保留，跳过错→直接注册等待回调
        boolean isResume = step.getStatus().isExecuting()
                && step.getAgvCommandId() != null && !step.getAgvCommandId().isEmpty();

        if (isResume) {
            Position fromPos = positionService.getPosition(step.getFromPosition());
            Position toPos = positionService.getPosition(step.getToPosition());
            if (fromPos == null || toPos == null) {
                failStep(step, "恢复失败: 位置不存在 from=" + step.getFromPosition() + ", to=" + step.getToPosition());
                return;
            }
            log.info("恢复模式: AGV指令已存在(cmdId={})，跳过Phase 1/2/3，直接注册等待RCS回调", step.getAgvCommandId());
            pendingSteps.put(step.getStepId(), step);
            return;
        }

        // 执行同步责任链：Validate → Lock → Dispatch
        for (StepHandler handler : syncChain) {
            handler.logEnter(log, step);
            boolean cont = handler.execute(step);
            if (!cont) {
                // 步骤失败，释放 AGV（直通模式按类型释放，旧模式按槽位释放）
                releaseAgv(step);
                return;
            }
            handler.logExit(log, step);
        }

        // Phase 3 成功：注册到待回调映射，等待 RCS 异步回调
        pendingSteps.put(step.getStepId(), step);
    }

    // ==================== StepCompletionGateway（S2 新框架出口，由 runtime 调用） ====================

    @Override
    public void registerPendingCallback(String batchNumber, TaskStep step) {
        pendingSteps.put(batchNumber, step);
    }

    @Override
    public void releaseVehicle(TaskStep step) {
        releaseAgv(step);
    }

    @Override
    public void complete(TaskStep step) {
        // 非车辆类 kind 的完成出口：复用 onAgvCompleted 的完整推进链
        // （位置字段为 null 时各环节自然跳过，仅置 DONE + advance + 投递下一步）
        onAgvCompleted(step);
    }

    /**
     * 释放 AGV（直通模式按类型通知空闲，旧模式按槽位释放）。
     * RCS 自主分配模式下 assignedAgvId 为 null，必须走类型级释放。
     *
     * <p>按步骤维度幂等：失败释放后又被人工强制完成时，不得二次释放
     * （旧槽位模式下二次释放会把同一个 AGV 重复分配给下一个步骤）。</p>
     */
    private void releaseAgv(TaskStep step) {
        if (step == null) return;
        if (step.isAgvReleased()) {
            log.debug("AGV 已释放，跳过重复释放: stepId={}", step.getStepId());
            return;
        }
        step.setAgvReleased(true);
        if (agvTaskQueue.isRcsAssign(step.getVehicleClass())) {
            agvTaskQueue.onAgvIdleForClass(step.getVehicleClass(), step.getTaskNo());
        } else {
            // RCS接收状态控制-恢复：中止路径（失败/取消/补偿收口）车辆停在"暂停接收"状态，
            // 必须解除，否则该车永远不会被 RCS 再次派发（含充电）。
            resumeReceiveQuietly(step);
            // 任务级锁模式：中止路径（失败/取消/补偿收口）清任务锁后释放车辆
            if (agvTaskQueue.isTaskLevelLock()) {
                agvTaskQueue.releaseTaskLock(step.getVehicleClass(), step.getTaskNo());
            }
            agvTaskQueue.onAgvIdle(step.getAssignedAgvId());
        }
    }

    /**
     * 针对具体车的"恢复接收任务"（best-effort）。
     * <p>RCS 自主选车模式（assignedAgvId 为空）不针对具体车，直接跳过。</p>
     */
    private void resumeReceiveQuietly(TaskStep step) {
        if (step == null) {
            return;
        }
        String robotId = step.getAssignedAgvId();
        if (robotId == null || robotId.isBlank()) {
            return;
        }
        resumeReceiveTaskQuietly(step, robotId);
    }

    /**
     * 任务级"恢复接收"：遍历本任务全部车辆步骤，对其涉及的每台车各恢复一次
     * （按 robotId 去重；best-effort，异常不影响主流程）。
     */
    private void resumeReceiveForPlan(TaskPlan plan) {
        if (plan == null || plan.getAllSteps() == null) {
            return;
        }
        java.util.Set<String> handled = new java.util.HashSet<>();
        for (TaskStep s : plan.getAllSteps()) {
            if (s == null) {
                continue;
            }
            String robotId = s.getAssignedAgvId();
            if (robotId == null || robotId.isBlank() || !handled.add(robotId)) {
                continue;
            }
            resumeReceiveTaskQuietly(s, robotId);
        }
    }

    /** 调用驱动恢复接收任务（best-effort，绝不抛出） */
    private void resumeReceiveTaskQuietly(TaskStep step, String robotId) {
        RcsInstance target = resolveRcsInstance(step);
        try {
            agvDriver.resumeReceiveTask(target, robotId);
        } catch (Exception e) {
            log.warn("恢复接收任务调用异常（忽略）: task={}, robot={}, {}",
                    step.getTaskNo(), robotId, e.getMessage());
        }
    }

    /**
     * 按 step 品类路由目标 RCS 实例（多 RCS）；无路由器实现时返回 null（调用方回落默认实例）。
     */
    private RcsInstance resolveRcsInstance(TaskStep step) {
        RcsRouter router = rcsRouterProvider != null ? rcsRouterProvider.getIfAvailable() : null;
        if (router == null || step == null) {
            return null;
        }
        try {
            return router.resolve(step.getVehicleClass());
        } catch (Exception e) {
            log.warn("RCS 实例路由失败，回落默认实例: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 步骤自然完成后的 AGV 收口（任务级锁感知）。
     *
     * <p>步骤级锁（默认）：等价于 {@link #releaseAgv}。</p>
     *
     * <p>任务级锁（wcs.vehicle-lock.granularity=task，仅 rcs-assign=false 生效）：
     * 任务计划中还有同品类未完成车辆步骤时保持锁（busy 不释放），同任务后续步骤
     * 经 {@code submit()} 的任务锁路由复用原车；该品类最后一个车辆步骤完成时才真正释放。
     * rcs-assign=true 直通模式完全不受影响。</p>
     */
    private void releaseAgvOnStepDone(TaskStep step) {
        // 多 RCS：自主选车品类直通，不受任务级锁影响（任务锁粒度暂为全局，见类注释）
        if (agvTaskQueue.isTaskLevelLock() && !agvTaskQueue.isRcsAssign(step.getVehicleClass())) {
            TaskStep nextSame = findNextVehicleStepOfSameClass(step);
            if (nextSame != null) {
                String pinned = nextSame.getAssignedAgvId();
                if (pinned == null || pinned.trim().isEmpty()
                        || pinned.equalsIgnoreCase(step.getAssignedAgvId())) {
                    log.info("任务级锁保持: task={}, class={}, agv={}, 任务还有同品类车辆步骤 #{}",
                            step.getTaskNo(), step.getVehicleClass(), step.getAssignedAgvId(),
                            nextSame.getStepNo());
                    return;
                }
                // 下一步已被段级指定到其它车辆：释放本车并清锁，由指定车路径（submitTo）接管
                log.info("任务级锁换车: task={}, class={}, 步骤#{} 指定车={}, 释放原车={}",
                        step.getTaskNo(), step.getVehicleClass(), nextSame.getStepNo(),
                        pinned, step.getAssignedAgvId());
            }
        }
        agvTaskQueue.releaseTaskLock(step.getVehicleClass(), step.getTaskNo());
        releaseAgv(step);
    }

    /** 任务计划中当前步骤之后第一个同品类、未终态（DONE/CANCELLED/COMPENSATED）的车辆步骤；无则 null */
    private TaskStep findNextVehicleStepOfSameClass(TaskStep step) {
        TaskPlan plan = taskPlanStore.getPlan(step.getTaskNo());
        if (plan == null || plan.getAllSteps() == null) {
            return null;
        }
        String vc = step.getVehicleClass() != null ? step.getVehicleClass().trim().toUpperCase() : null;
        if (vc == null || vc.isEmpty()) {
            return null;
        }
        for (TaskStep s : plan.getAllSteps()) {
            if (s.getStepNo() <= step.getStepNo()) {
                continue;
            }
            if (s.getStatus().isDone()
                    || s.getStatus() == StepStatus.CANCELLED
                    || s.getStatus() == StepStatus.COMPENSATED) {
                continue;
            }
            if (s.getVehicleClass() == null || !vc.equalsIgnoreCase(s.getVehicleClass().trim())) {
                continue;
            }
            return s;
        }
        return null;
    }

    // ==================== P4-2 派单门禁：阻塞与放行 ====================

    /**
     * 门禁拒绝：把步骤置为 BLOCKED 并记录原因。
     *
     * <p>与 {@link #failStep} 的区别是整个设计的核心：</p>
     * <ul>
     *   <li>不算失败 —— 不累加 retryCount，不进补偿流程；</li>
     *   <li>不落异常单 —— 车离线/位置暂被占是运营常态，全落单会把异常中心淹掉；</li>
     *   <li>不动计划状态 —— 这一步对外还什么都没发生，WMS 不该看到任何变化。</li>
     * </ul>
     */
    private void blockStep(TaskStep step, String reason) {
        step.setStatus(StepStatus.BLOCKED);
        step.setFailReason("门禁拒绝: " + reason);
        taskPlanStore.onStepBlocked(step);

        // 老槽位模式：submit 时已 CAS 占位，不归还会让这台车永久 busy；
        // RCS 直通模式：车根本没被占用，releaseAgv 会误报"空闲"进而触发蓄单池提前派单，必须跳过；
        // 任务级锁模式：保持任务锁与 busy，门禁恢复重投时经 submit() 的任务锁路由回到原车
        if (agvTaskQueue.isTaskLevelLock()) {
            log.info("[门禁] 任务级锁保持: task={}, class={}, agv={}, 等待门禁恢复后原车重投",
                    step.getTaskNo(), step.getVehicleClass(), step.getAssignedAgvId());
        } else if (!agvTaskQueue.isRcsAssign()) {
            releaseAgv(step);
        }
        log.warn("[门禁] 阻塞下发: task={}, stepNo=#{}, 原因={}",
                step.getTaskNo(), step.getStepNo(), reason);
    }

    /**
     * 尝试放行一个 BLOCKED 步骤（由重扫线程调用）。
     *
     * @return true=已重新投递；false=条件仍未满足
     */
    public boolean resumeBlockedStep(TaskStep step) {
        if (step == null || !step.getStatus().isBlocked()) {
            return false;
        }
        String reason = dispatchGate.check(step);
        if (reason != null) {
            String newReason = "门禁拒绝: " + reason;
            // 只在原因变化时写库，避免每 30 秒刷一次同样的日志和 UPDATE
            if (!newReason.equals(step.getFailReason())) {
                step.setFailReason(newReason);
                taskPlanStore.onStepBlocked(step);
                log.info("[门禁] 阻塞原因更新: task={}, stepNo=#{}, 原因={}",
                        step.getTaskNo(), step.getStepNo(), reason);
            }
            return false;
        }

        step.setStatus(StepStatus.PENDING);
        step.setFailReason(null);
        // 老模式下槽位已在阻塞时归还，重投后要能再次释放
        step.setAgvReleased(false);
        taskPlanStore.onStepUnblocked(step);
        log.info("[门禁] 条件恢复，重新投递: task={}, stepNo=#{}", step.getTaskNo(), step.getStepNo());

        String vc = step.getVehicleClass();
        if (vc != null && !vc.trim().isEmpty()) {
            agvTaskQueue.submit(vc, step);
        } else {
            agvTaskQueue.submitDirect(step);
        }
        return true;
    }

    // ==================== RCS 异步回调处理 ====================

    /**
     * RCS 回调入口（由 RcsController 调用）
     *
     * @param batchNumber     RCS 回调的批次号（对应 stepId）
     * @param status          RCS 任务状态: 0=init 1=已分解 2=已派发 3=任务中 4=已完成 5=已取消 6=异常
     * @param pickupCompleted AGV 是否已完成取货（仅 status=3 时有效，可为 null）
     */
    public void handleRcsCallback(String batchNumber, Integer status, Integer pickupCompleted) {
        // 补偿步骤优先分流：它有自己的完成语义（写落点 + 原步骤置 COMPENSATED），
        // 绝不能落进正常回调链去推进 plan 编排状态机
        CompensationTask comp = compensationTasks.get(batchNumber);
        if (comp != null) {
            log.info("[补偿] 收到RCS回调: cmdId={}, status={}", batchNumber, status);
            onCompensationCallback(comp.compStep, comp.originStep, status, null);
            return;
        }

        // 先查正常等待队列，再查异常恢复队列（RCS status=6 → failStep 后 status=4 恢复）
        TaskStep step = pendingSteps.remove(batchNumber);
        if (step == null) {
            step = recoverySteps.remove(batchNumber);
            if (step != null) {
                log.info("RCS异常恢复: batchNumber={}, status={}, stepNo=#{}", batchNumber, status, step.getStepNo());
            }
        }

        if (step == null) {
            log.warn("RCS回调未找到对应步骤: batchNumber={}, status={} (可能已被处理或超时)", batchNumber, status);
            return;
        }

        log.info("收到RCS回调: batchNumber={}, status={}, pickupCompleted={}, stepNo=#{}, type={}",
                batchNumber, status, pickupCompleted, step.getStepNo(), typeDesc(step));

        step.setAgvStatus(status);

        if (status != null && status == 4) {
            // 已完成：取货已完成（含失败前已取货、重启恢复）则直接进完成流程，严禁重复处理 FROM 位
            if (isPickupDone(step)) {
                fromReleasedSteps.put(step.getStepId(), true); // 补齐内存标记，供 onAgvCompleted 判断
                log.info("status=4 且取货已完成，跳过取货补做: {}", batchNumber);
            } else {
                log.info("status=4 但取货尚未完成，自动补做取货: {}", batchNumber);
                onPickupCompleted(step);
            }
            onAgvCompleted(step);
            fromReleasedSteps.remove(batchNumber);
        } else if (status != null && status == 5) {
            // 已取消（终端状态，RCS 不会恢复）
            fromReleasedSteps.remove(batchNumber);
            failStep(step, "RCS回调已取消: status=5");
        } else if (status != null && status == 6) {
            // 异常：标记 FAILED 给前端展示，同时放入恢复队列，RCS 自动恢复后 status=4 可重新完成
            // 注意：不清除 fromReleasedSteps，保留取货完成标记，避免恢复后重复释放 FROM 位
            failStep(step, "RCS回调异常: status=6");
            recoverySteps.put(batchNumber, step);
            log.warn("RCS回调异常 status=6，已标记FAILED，等待自动恢复: batchNumber={}, stepNo=#{}", batchNumber, step.getStepNo());
        } else {
            // 中间状态（0/1/2/3），持久化 agvStatus，继续等待
            taskPlanStore.onStepAgvStatusUpdate(step);
            if (pickupCompleted != null && pickupCompleted == 3) {
                onPickupCompleted(step);
            }
            log.info("RCS回调中间状态，继续等待: status={}, pickupCompleted={}", status, pickupCompleted);
            pendingSteps.put(batchNumber, step);
        }
    }

    // ==================== 取货完成 ====================

    /**
     * 取货是否已处理过（FROM 位已在取货环节释放/改写）。
     *
     * <p>两个来源：内存 {@code fromReleasedSteps}（本进程已处理）与步骤持久化标记
     * {@code pickupCompleted}（落库、重启可恢复）。二者必须都看——失败（status=5）时
     * 内存标记会被清理，但库位状态早已按取货完成改写，再处理一次会二次解锁/改写 FROM 位
     * 并误清该位托盘码。</p>
     */
    private boolean isPickupDone(TaskStep step) {
        return Boolean.TRUE.equals(fromReleasedSteps.get(step.getStepId())) || step.isPickupCompleted();
    }

    /** chainNo 是 LIFO 链的唯一标识；只有这些步骤的 STORAGE 空架状态写入才被放行。 */
    private static boolean isLifoStep(TaskStep step) {
        return step != null && step.getChainNo() != null;
    }

    private void onPickupCompleted(TaskStep step) {
        boolean allowLifoStorageRack = isLifoStep(step);
        if (isPickupDone(step)) {
            fromReleasedSteps.put(step.getStepId(), true); // 补齐内存标记
            log.warn("取货已完成，跳过重复取货完成（不改写 FROM 位）: {}", step.getStepId());
            return;
        }

        log.info("取货完成，提前释放FROM位: {} step={} #{}, from={} → {}",
                step.getStepId(), step.getStepNo(), step.getFromPosition(),
                step.getAfterFromState() != null ? step.getAfterFromState().getDesc() : "N/A");

        if (step.getAfterFromState() != null) {
            if (step.getAfterFromState() != PositionState.HAS_RACK_GOODS) {
                Position fromPos = positionService.getPosition(step.getFromPosition());
                if (fromPos != null && fromPos.getPalletCode() != null) {
                    step.setPalletCode(fromPos.getPalletCode());
                    positionService.setPalletCode(step.getFromPosition(), null);
                    taskPlanStore.persistStepPalletCode(step);
                    log.info("取货完成 暂存托盘码: {} → step, pallet={}", step.getFromPosition(), step.getPalletCode());
                }
            }

            if (step.getExpectFromState() != null) {
                if (isPositionNeededByLaterSteps(step, step.getFromPosition())) {
                    positionService.updatePreLockState(
                            step.getFromPosition(), step.getAfterFromState(),
                            step.getTaskNo(), allowLifoStorageRack);
                    log.info("取货完成 FROM位 {} 被后续步骤复用，保留任务锁 (preLockState→{})",
                            step.getFromPosition(), step.getAfterFromState().getDesc());
                } else {
                    String lockToken = step.lockToken(step.getFromPosition());
                    boolean ok = positionService.unlockPosition(
                            step.getFromPosition(), step.getAfterFromState(),
                            lockToken, allowLifoStorageRack);
                    if (!ok) {
                        log.error("取货完成 FROM位解锁失败: {}", step.getFromPosition());
                    }
                    log.info("FROM位 {} → {} (取货完成)", step.getFromPosition(), step.getAfterFromState().getDesc());
                }
            } else {
                positionService.updateState(step.getFromPosition(),
                        step.getAfterFromState(), allowLifoStorageRack);
                log.info("FROM位 {} → {} (取货完成)", step.getFromPosition(), step.getAfterFromState().getDesc());
            }
        }

        fromReleasedSteps.put(step.getStepId(), true);
        step.setPickupCompleted(true);
        taskPlanStore.persistPickupCompleted(step);
    }

    /**
     * 查询步骤取货是否已完成（对外口径，取消校验等使用）。
     *
     * <p>内存标记 {@code fromReleasedSteps} 在失败（status=5）/取消时会被清理，因此必须回查
     * 步骤上的持久化标记 {@code pickupCompleted}（落库、重启可恢复），否则会漏判「已取货」。
     * 与 {@link #isPickupDone} 口径一致：内存标记 ∪ 持久化标记。</p>
     */
    public boolean isPickupCompleted(String stepId) {
        if (Boolean.TRUE.equals(fromReleasedSteps.get(stepId))) {
            return true;
        }
        TaskStep step = taskPlanStore.findStepByStepId(stepId);
        return step != null && step.isPickupCompleted();
    }

    // ==================== AGV 完成 ====================

    private void onAgvCompleted(TaskStep step) {
        log.info("AGV回调处理: {} 完成", step.getStepId());
        boolean allowLifoStorageRack = isLifoStep(step);

        // 取货已完成（含失败/重启后持久化标记）→ FROM 位已在取货环节处理过，此处不得再动
        boolean fromAlreadyReleased = isPickupDone(step);
        boolean fromOk = true;
        boolean toOk = true;

        // 0. palletCode 转移
        transferPalletCode(step);

        // 1. 释放/更新 FROM 位
        if (!fromAlreadyReleased && step.getAfterFromState() != null) {
            if (step.getExpectFromState() != null) {
                if (isPositionNeededByLaterSteps(step, step.getFromPosition())) {
                    fromOk = positionService.updatePreLockState(
                            step.getFromPosition(), step.getAfterFromState(),
                            step.getTaskNo(), allowLifoStorageRack);
                    if (!fromOk) {
                        log.error("FROM位保留锁失败（preLockState更新失败）: {}", step.getFromPosition());
                    } else {
                        log.info("FROM位 {} 被后续步骤复用，保留任务锁 (preLockState→{})",
                                step.getFromPosition(), step.getAfterFromState().getDesc());
                    }
                } else {
                    String lockToken = step.lockToken(step.getFromPosition());
                    fromOk = positionService.unlockPosition(
                            step.getFromPosition(), step.getAfterFromState(),
                            lockToken, allowLifoStorageRack);
                    if (!fromOk) {
                        log.error("FROM位解锁失败（可能已被其他任务占用）: {}", step.getFromPosition());
                    }
                    log.info("FROM位 {} → {}", step.getFromPosition(), step.getAfterFromState().getDesc());
                }
            } else {
                positionService.updateState(step.getFromPosition(),
                        step.getAfterFromState(), allowLifoStorageRack);
                log.info("FROM位 {} → {}", step.getFromPosition(), step.getAfterFromState().getDesc());
            }
        } else if (fromAlreadyReleased) {
            log.info("FROM位 {} 已在取货完成时释放，跳过", step.getFromPosition());
        }

        // 2. 释放/更新 TO 位
        if (step.getAfterToState() != null) {
            if (step.getExpectToState() != null) {
                if (isPositionNeededByLaterSteps(step, step.getToPosition())) {
                    toOk = positionService.updatePreLockState(
                            step.getToPosition(), step.getAfterToState(),
                            step.getTaskNo(), allowLifoStorageRack);
                    if (!toOk) {
                        log.error("TO位保留锁失败（preLockState更新失败）: {}", step.getToPosition());
                    } else {
                        log.info("TO位 {} 被后续步骤复用，保留任务锁 (preLockState→{})",
                                step.getToPosition(), step.getAfterToState().getDesc());
                    }
                } else {
                    String lockToken = step.lockToken(step.getToPosition());
                    toOk = positionService.unlockPosition(
                            step.getToPosition(), step.getAfterToState(),
                            lockToken, allowLifoStorageRack);
                    if (!toOk) {
                        log.error("TO位解锁失败（可能已被其他任务占用）: {}", step.getToPosition());
                    }
                }
            } else {
                positionService.updateState(step.getToPosition(),
                        step.getAfterToState(), allowLifoStorageRack);
            }
            log.info("TO位 {} → {}", step.getToPosition(), step.getAfterToState().getDesc());
        }

        // 3. 状态一致性补偿：FROM 成功但 TO 失败 → 回锁 FROM 并告警
        if (fromOk && !toOk && step.getExpectFromState() != null) {
            if (fromAlreadyReleased) {
                log.error("状态不一致: TO位解锁失败，但FROM已提前释放无法回滚！需人工干预: taskNo={} stepNo={}",
                        step.getTaskNo(), step.getStepNo());
            } else {
                String lockToken = step.lockToken(step.getFromPosition());
                boolean rolledBack = positionService.lockPosition(
                        step.getFromPosition(), step.getAfterFromState(), lockToken);
                if (rolledBack) {
                    compensatedSteps.add(step.getStepId()); // 登记补偿锁，任务完成时定向释放
                }
                log.error("状态不一致补偿: TO位解锁失败，已回锁FROM={} → LOCKED (rollback={})",
                        step.getFromPosition(), rolledBack);
                log.error("需人工干预: taskNo={} stepNo={}", step.getTaskNo(), step.getStepNo());
            }
        }

        // 4. 标记步骤 DONE
        step.setStatus(StepStatus.DONE);
        taskPlanStore.onStepDone(step);
        log.info("事务提交完成，步骤 {} → DONE", step.getStepId());

        // 5. 投递下一步
        onStepDone(step);
    }

    // ==================== 步骤完成后的调度 ====================

    private boolean isPositionNeededByLaterSteps(TaskStep currentStep, String positionCode) {
        if (positionCode == null) return false;
        TaskPlan plan = taskPlanStore.getPlan(currentStep.getTaskNo());
        if (plan == null) return false;
        for (int i = currentStep.getStepNo(); i < plan.getTotalSteps(); i++) {
            TaskStep later = plan.getAllSteps().get(i);
            if (later.getStatus().isDone()) continue;
            boolean fromMatch = positionCode.equals(later.getFromPosition());
            boolean toMatch = positionCode.equals(later.getToPosition());
            if (fromMatch && later.getExpectFromState() != null) return true;
            if (toMatch && later.getExpectToState() != null) return true;
        }
        return false;
    }

    private void onStepDone(TaskStep step) {
        TaskPlan plan = taskPlanStore.getPlan(step.getTaskNo());
        if (plan == null) {
            log.error("找不到任务计划: {}", step.getTaskNo());
            releaseAgv(step);
            return;
        }

        // 并行汇聚感知推进：串行步骤等价于 advancePastStep(stepNo)；
        // 并行成员则等整组落定后才跨过整个组，期间指针保持在组内。
        plan.onStepCompleted(step);
        taskPlanStore.updatePlanCurrentStepIndex(plan.getTaskNo(), plan.getCurrentStepIndex());

        List<TaskStep> readySteps = plan.getReadySteps();
        if (readySteps.isEmpty()) {
            if (plan.isCompleted()) {
                log.info("========== 任务单完成: {} ==========", plan.getTaskNo());
                // RCS接收状态控制-恢复：任务整体完成，解除本任务所有车辆步骤的"暂停接收"，
                // 让 RCS 重新接管该车的后台调度（充电等）；步骤级/任务级锁两种粒度都覆盖。
                resumeReceiveForPlan(plan);
                // 任务整体完成，释放任务失败时挂起的补偿锁（位置仍由本任务持有时才释放）
                releaseCompensatedPositions(plan.getTaskNo());
                printPlanSummary(plan);
            } else {
                // 仍有步骤未落定（如某分支失败等待介入），不宣告完成
                log.info("任务 {} 无就绪步骤但未全部落定，等待失败处理/人工介入", plan.getTaskNo());
            }
        } else {
            // 串行至多一个；并行汇聚组可能同时返回多个分支头，逐个投递（已派发的分支会自动跳过）
            for (TaskStep nextStep : readySteps) {
                if (!nextStep.getStatus().isPending()) {
                    continue;
                }
                dispatchReadyStep(plan, nextStep);
            }
        }

        // 步骤完成收口：步骤级锁直接释放；任务级锁按"是否还有同品类车辆步骤"决定保持或释放
        releaseAgvOnStepDone(step);
    }

    /** 将就绪步骤投递到执行路径（非车辆步骤直接执行，车辆步骤进 AGV 队列） */
    private void dispatchReadyStep(TaskPlan plan, TaskStep nextStep) {
        StepKindDescriptor nextDesc = stepKindRegistry.descriptor(nextStep.getKind());
        if (runtimeEnabled && nextDesc != null && !nextDesc.requiresVehicle()) {
            // S3：非车辆步骤（vehicleClass=null）不进 AGV 队列，直接进入执行器
            // （runtime.start 同步注册等待，不占车辆槽位）
            log.info("投递下一步: {} #{}/{} → 直接执行(非车辆步骤 {})",
                    classLabel(nextStep), nextStep.getStepNo(),
                    plan.getTotalSteps(), nextDesc.displayName());
            executeStep(nextStep);
        } else {
            log.info("投递下一步: {} #{}/{} → AGV队列({})",
                    classLabel(nextStep), nextStep.getStepNo(),
                    plan.getTotalSteps(), typeDesc(nextStep));
            // P3-1：段级指定车（多段混车型）必须走定向提交，否则会被空闲选车改派
            String pinnedRobot = nextStep.getAssignedAgvId();
            if (pinnedRobot == null || pinnedRobot.trim().isEmpty()
                    || !agvTaskQueue.submitTo(pinnedRobot, nextStep)) {
                if (pinnedRobot != null && !pinnedRobot.trim().isEmpty()) {
                    log.warn("定向提交失败，回落品类派发: task={}#{}, robot={}, class={}",
                            nextStep.getTaskNo(), nextStep.getStepNo(), pinnedRobot,
                            nextStep.getVehicleClass());
                }
                agvTaskQueue.submit(nextStep.getVehicleClass(), nextStep);
            }
        }
    }

    // ==================== palletCode 转移 ====================

    private void transferPalletCode(TaskStep step) {
        if (step.getAfterToState() != PositionState.HAS_RACK_GOODS) {
            return;
        }

        String palletCode = step.getPalletCode();
        if (palletCode == null) {
            Position fromPos = positionService.getPosition(step.getFromPosition());
            if (fromPos == null || fromPos.getPalletCode() == null) {
                return;
            }
            palletCode = fromPos.getPalletCode();
            positionService.setPalletCode(step.getFromPosition(), null);
        }

        positionService.setPalletCode(step.getToPosition(), palletCode);
        log.info("palletCode 转移: {} → {}, pallet={}", step.getFromPosition(), step.getToPosition(), palletCode);
    }

    // ==================== 失败处理 ====================

    @Override
    public void failStep(TaskStep step, String reason) {
        log.error("步骤失败: {} (type={}, AGV={})", reason,
                typeDesc(step), step.getAssignedAgvId());
        step.setStatus(StepStatus.FAILED);
        step.setFailReason(reason);

        // 失败补偿接管：compensation_mode 默认 NONE，直接走原逻辑（行为完全不变）
        if (compensationService.shouldIntercept(step, isPickupDone(step))) {
            handleFailureWithCompensation(step);
            return;
        }

        // P1-3 自动重试：只针对"物理状态未改变"的失败（下发失败/超时/设备离线）。
        // 放在补偿拦截之后——货已在车上说明物理状态已改变，必须人工/补偿处置，不能自动重跑。
        if (tryAutoRetry(step, reason)) {
            return;
        }

        taskPlanStore.onStepFailed(step);
        // 所有失败统一沉淀异常单（不再只是任务表上的一个 FAILED 状态）
        exceptionService.reportStepFailed(step, reason);
        releaseAgv(step);
        // 任务失败补偿：本任务内已释放 FROM 位的位置重新锁定，防止"状态已置空但物理未完成"
        // 的位置被后续任务的预分配误选中（现场事故：TSK261013000071 失败后
        // B04-02-21-01 仍为"空闲无空架"，被 075/077 连续预分配为目标位）
        compensateReleasedPositions(step);
    }

    /**
     * 自动重试尝试（P1-3）。
     *
     * <p>命中条件：失败类型在白名单内 且 未达重试上限。</p>
     *
     * <p>命中后<b>不做</b>完整失败链路：</p>
     * <ul>
     *   <li>不落异常单——重试还没结束，先落单会让异常中心被"即将自愈"的失败灌满；</li>
     *   <li>不回传 WMS——避免先报 FAILED 再报成功；</li>
     *   <li>不做 FROM 位回锁——步骤马上要重新执行，回锁只会与自身抢锁。</li>
     * </ul>
     * <p>但<b>必须</b>释放 AGV 并发许可，否则重试永远拿不到车。</p>
     *
     * @return true=已安排重试（调用方不应再走失败链路）
     */
    private boolean tryAutoRetry(TaskStep step, String reason) {
        ExceptionType type = ExceptionType.fromReason(reason);
        // 重试决策与退避统一由 StepRetryScheduler 依"步骤种类声明式策略 + 全局兜底"计算
        int maxAttempts = retryScheduler.maxAttempts(step);
        if (!retryScheduler.retryable(step, type) || step.getRetryCount() >= maxAttempts) {
            if (step.getRetryCount() > 0) {
                log.error("[自动重试] 已重试 {} 次仍失败，停止重试转人工: taskNo={}, stepNo=#{}, kind={}, type={}, reason={}",
                        step.getRetryCount(), step.getTaskNo(), step.getStepNo(), step.getKind(), type, reason);
                step.setFailReason(reason + String.format("（已自动重试 %d 次）", step.getRetryCount()));
            }
            return false;
        }

        int attempt = step.incrementRetry();
        long delay = retryScheduler.delayMs(step, attempt);

        // 落库 FAILED 但不通知 WMS：重试成功后会重新走完成链路
        taskPlanStore.onStepFailed(step, false);
        // 步骤级锁：释放 AGV 并发许可，重试重新选车；
        // 任务级锁：保持任务锁与 busy，重试重投时经 submit() 的任务锁路由回到原车
        if (agvTaskQueue.isTaskLevelLock()) {
            log.warn("[自动重试] 任务级锁保持: task={}, class={}, agv={}, 重试将回原车执行",
                    step.getTaskNo(), step.getVehicleClass(), step.getAssignedAgvId());
        } else {
            releaseAgv(step);
        }
        retryScheduler.schedule(step, delay, () -> retryFailedStep(step));

        log.warn("[自动重试] 安排第 {}/{} 次重试: taskNo={}, stepNo=#{}, kind={}, type={}, 退避={}ms, 原因={}",
                attempt, maxAttempts, step.getTaskNo(), step.getStepNo(), step.getKind(), type, delay, reason);
        return true;
    }

    /**
     * 补偿流程接管失败处理。
     *
     * <p>与老路径的差异：</p>
     * <ul>
     *   <li>不立即回传 WMS（{@code notifyWms=false}）——等补偿有结果后统一回传；</li>
     *   <li>不释放 AGV 并发许可——车背着货还在，许可必须占着，否则并发数虚高；</li>
     *   <li>不做 {@code compensateReleasedPositions} 回锁——FROM 位即将被货物填回，
     *       回锁只会让落点写入更麻烦。</li>
     * </ul>
     */
    private void handleFailureWithCompensation(TaskStep step) {
        CompensationMode mode = compensationService.currentMode();
        taskPlanStore.onStepFailed(step, false);
        compensationService.registerPending(step);

        log.warn("[补偿] 步骤失败进入补偿流程: mode={}, taskNo={}, stepNo=#{}, from={}, to={}",
                mode, step.getTaskNo(), step.getStepNo(), step.getFromPosition(), step.getToPosition());

        if (!mode.isAuto()) {
            // MANUAL：挂起等人工选择去向，AGV 许可保持占用
            log.warn("[补偿] 等待人工选择去向: taskNo={}, stepNo=#{}", step.getTaskNo(), step.getStepNo());
            exceptionService.reportStepFailed(step, step.getFailReason());
            return;
        }

        CompensationTarget target = compensationService.currentTarget();
        if (!target.requiresMove()) {
            compensationService.settleAsFailed(step, "落点=原地待处理，等待人工");
            releaseAgv(step);
            compensateReleasedPositions(step);
            return;
        }

        TaskStep compStep = compensationService.build(
                taskPlanStore.getPlan(step.getTaskNo()), step, target);
        if (compStep == null) {
            compensationService.settleAsFailed(step, "无可用的补偿落点，等待人工");
            releaseAgv(step);
            compensateReleasedPositions(step);
            return;
        }
        dispatchCompensation(compStep, step);
    }

    /** 下发补偿搬运，并把补偿步骤注册到独立队列等待 RCS 回调 */
    private void dispatchCompensation(TaskStep compStep, TaskStep originStep) {
        compensationTasks.put(compStep.getStepId(), new CompensationTask(compStep, originStep));
        compStep.setStatus(StepStatus.EXECUTING);
        compStep.setAgvCommandId(compStep.getStepId());
        compStep.setAgvStatus(0);

        RcsInstance compTarget = resolveRcsInstance(compStep);
        if (!agvDriver.isEnabled(compTarget)) {
            log.info("[补偿] AgvDriver未启用，直接按送达处理: cmdId={}", compStep.getStepId());
            onCompensationCallback(compStep, originStep, 4, null);
            return;
        }
        try {
            String result = agvDriver.dispatchTask(compTarget, compStep.getRequestData());
            compStep.setResponseData(result);
            // 成功判定交由驱动（适配各厂商成功码/字段差异）
            String failReason = agvDriver.checkDispatchResponse(compTarget, result);
            if (failReason != null) {
                onCompensationCallback(compStep, originStep, 5, failReason);
                return;
            }
            log.info("[补偿] 已下发反向搬运: cmdId={}, {} → {}",
                    compStep.getStepId(), compStep.getFromPosition(), compStep.getToPosition());
        } catch (Exception e) {
            onCompensationCallback(compStep, originStep, 5, "AGV下发失败: " + e.getMessage());
        }
    }

    /**
     * 外部补偿下发入口（P3-2 链式取消补偿）：供 {@code CompensationService} 的链取消补偿
     * 复用内部独立补偿队列与回调收口机制。
     *
     * <p>{@code compStep} 为独立构造的补偿步骤（不进 plan 推进链），
     * {@code originStep} 用于补偿收口记账（送达后置 COMPENSATED 并落库）。</p>
     */
    public void dispatchExternalCompensation(TaskStep compStep, TaskStep originStep) {
        dispatchCompensation(compStep, originStep);
    }

    /** 补偿结果收口（status 语义与 RCS 一致：4=完成，5/6=失败） */
    private void onCompensationCallback(TaskStep compStep, TaskStep originStep,
                                        Integer status, String failMsg) {
        compStep.setAgvStatus(status);
        if (status != null && status == 4) {
            compensationTasks.remove(compStep.getStepId());
            compensationService.complete(compStep, originStep);
            releaseUnusedTargetReservation(originStep);
            releaseAgv(originStep);
        } else if (status != null && (status == 5 || status == 6)) {
            // 补偿失败：只补一次，立即降级人工，绝不自动重试
            compensationTasks.remove(compStep.getStepId());
            compensationService.degrade(compStep, originStep,
                    failMsg != null ? failMsg : ("RCS补偿任务状态=" + status));
            // 货已离位、补偿又没送达，FROM 位此刻是"空闲但物理上还可能退回来"的失真状态。
            // 不锁住就会被别的任务预分配，人工再补偿时反而无处可退。
            compensateReleasedPositions(originStep);
            releaseAgv(originStep);
        } else {
            // 中间状态（0/1/2/3）：继续等待后续回调
            log.info("[补偿] 中间状态继续等待: cmdId={}, status={}", compStep.getStepId(), status);
        }
    }

    /**
     * 任务失败补偿：遍历任务计划，对已取货完成并释放过 FROM 位的步骤，
     * 将这些位置重新锁定（LOCKED by 本任务），避免状态失真位置被其他任务误分配。
     * <p>补偿锁在任务整体完成时由 {@link #releaseCompensatedPositions} 自动释放，
     * 若任务未恢复则需人工核对后解锁（日志已 WARN 提示）。</p>
     */
    private void compensateReleasedPositions(TaskStep failedStep) {
        try {
            TaskPlan plan = taskPlanStore.getPlan(failedStep.getTaskNo());
            if (plan == null || plan.getAllSteps() == null || plan.getAllSteps().isEmpty()) {
                return;
            }
            for (TaskStep s : plan.getAllSteps()) {
                if (!isPickupDone(s)) {
                    continue;
                }
                if (s.getFromPosition() == null || s.getAfterFromState() == null) {
                    continue;
                }
                String code = s.getFromPosition();
                PositionState after = s.getAfterFromState();
                if (positionService.lockPosition(code, after, failedStep.getTaskNo())) {
                    // 登记补偿锁，任务整体完成（含人工强制完成）时由 releaseCompensatedPositions 定向释放
                    compensatedSteps.add(s.getStepId());
                    log.warn("[任务失败补偿] 已释放的FROM位重新锁定待核对: taskNo={}, stepNo={}, 位置={}, 期望状态={}",
                            failedStep.getTaskNo(), s.getStepNo(), code, after.getDesc());
                } else {
                    log.info("[任务失败补偿] FROM位补偿锁定失败(已被占用或状态变化)，跳过: taskNo={}, 位置={}",
                            failedStep.getTaskNo(), code);
                }
            }
        } catch (Exception e) {
            log.warn("[任务失败补偿] 补偿锁定异常: taskNo={}", failedStep.getTaskNo(), e);
        }
    }

    /**
     * 任务整体完成后释放失败补偿锁（位置仍由本任务锁定时才释放，否则说明已被其他任务占用，跳过）。
     */
    private void releaseCompensatedPositions(String taskNo) {
        try {
            TaskPlan plan = taskPlanStore.getPlan(taskNo);
            if (plan == null || plan.getAllSteps() == null) {
                return;
            }
            for (TaskStep s : plan.getAllSteps()) {
                // 只处理真正发生过补偿回锁的步骤：
                // 正常完成的步骤 FROM 位已在取货完成时释放，再试解锁只会产生误导性 WARN
                if (!compensatedSteps.remove(s.getStepId())) {
                    continue;
                }
                if (s.getFromPosition() == null || s.getAfterFromState() == null) {
                    continue;
                }
                if (positionService.unlockPosition(s.getFromPosition(), s.getAfterFromState(),
                        taskNo, isLifoStep(s))) {
                    log.info("[任务完成补偿] 已释放失败补偿锁: taskNo={}, 位置={} → {}",
                            taskNo, s.getFromPosition(), s.getAfterFromState().getDesc());
                }
            }
        } catch (Exception e) {
            log.warn("[任务完成补偿] 释放补偿锁异常: taskNo={}", taskNo, e);
        }
    }

    /**
     * 补偿送达后撤销目标位预占。
     *
     * <p>货已退回起点，目标位从未被真正占用，但下发时预占的锁还在。
     * 补偿成功不落异常单，这把锁没有任何待处理项能提醒运维——
     * 不放就是该库位永久 LOCKED，只能靠人偶然发现。</p>
     *
     * <p>多段任务下，目标位若还要被后续未执行步骤取货，则保留预占。</p>
     */
    private void releaseUnusedTargetReservation(TaskStep originStep) {
        String to = originStep.getToPosition();
        if (to == null) {
            return;
        }
        try {
            Position pos = positionService.getPosition(to);
            if (pos == null || pos.getState() != PositionState.LOCKED
                    || !originStep.getTaskNo().equals(pos.getLockedByTask())) {
                return;
            }
            TaskPlan plan = taskPlanStore.getPlan(originStep.getTaskNo());
            if (plan != null) {
                for (TaskStep s : plan.getAllSteps()) {
                    if (s == originStep || !to.equals(s.getFromPosition())) {
                        continue;
                    }
                    if (s.getStatus() != StepStatus.DONE
                            && s.getStatus() != StepStatus.COMPENSATED
                            && s.getStatus() != StepStatus.CANCELLED) {
                        log.info("[补偿] 目标位仍被后续步骤引用，保留预占: {}", to);
                        return;
                    }
                }
            }
            PositionState restore = pos.getPreLockState() != null
                    ? pos.getPreLockState() : PositionState.FREE;
            if (positionService.unlockPosition(to, restore, originStep.getTaskNo(),
                    isLifoStep(originStep))) {
                log.info("[补偿] 已撤销目标位预占: {} → {}", to, restore.getDesc());
            }
        } catch (Exception e) {
            log.warn("[补偿] 撤销目标位预占失败: step={}, to={}", originStep.getStepId(), to, e);
        }
    }

    // ==================== 人工补偿 ====================

    /**
     * 人工发起补偿：把失败步骤车上的货送到指定落点（退回原位 / 送异常区）。
     *
     * <p>不受 {@code compensation_mode} 限制——即使配置为 NONE，运维仍可手工救货。</p>
     *
     * @return null=已受理；非 null=拒绝原因
     */
    public String compensateFailedStep(TaskStep step, CompensationTarget target) {
        if (step == null) {
            return "步骤不存在";
        }
        if (!step.getStatus().isFailed()) {
            return "只有 FAILED 状态可以发起补偿，当前状态=" + step.getStatus().getDesc();
        }
        if (!canManuallyCompensate(step)) {
            return "该步骤不满足补偿条件（非车辆搬运 / 取货未完成 / 位置信息缺失）";
        }
        if (target == null || !target.requiresMove()) {
            return "请选择有效的补偿落点";
        }
        boolean running = compensationTasks.values().stream()
                .anyMatch(t -> t.originStep.getStepId().equals(step.getStepId()));
        if (running) {
            return "该步骤的补偿任务正在执行中";
        }

        TaskStep compStep = compensationService.build(
                taskPlanStore.getPlan(step.getTaskNo()), step, target);
        if (compStep == null) {
            // 异常区满/无可用落点：人工发起补偿也走不通，必须留单
            exceptionService.report(ExceptionType.MANUAL, step.getTaskNo(), step.getStepNo(), step.getStepId(),
                    step.getToPosition(), step.getFromPosition(), step.getToPosition(),
                    "人工补偿无可用落点（异常区已满或未配置）");
            return "构建补偿任务失败（无可用的异常区库位）";
        }
        // 人工补偿：若此前已释放过 AGV 许可（NONE 路径），标记复位以重新占用
        step.setAgvReleased(false);
        compensationService.registerPending(step);
        taskPlanStore.onStepFailed(step, false);
        dispatchCompensation(compStep, step);
        log.warn("[补偿] 人工发起: taskNo={}, stepNo=#{}, 落点={}",
                step.getTaskNo(), step.getStepNo(), target.getDesc());
        return null;
    }

    /**
     * 人工处置「就地落位」：确认货物已经在目标位上，直接记账收口，不再下发搬运。
     *
     * <p>适用场景：放货动作实际完成但回调丢失/超时，货已物理到位，重发搬运反而会撞货。
     * 这是人工确认通道，由操作员目视确认后触发。</p>
     *
     * @return null=已受理；非 null=拒绝原因
     */
    public String localizeFailedStep(TaskStep step) {
        if (step == null) {
            return "步骤不存在";
        }
        if (!step.getStatus().isFailed()) {
            return "只有 FAILED 状态可以就地落位，当前状态=" + step.getStatus().getDesc();
        }
        if (!isPickupDone(step)) {
            return "取货未完成（货未在车上），无法就地落位";
        }
        if (step.getToPosition() == null) {
            return "目标位置缺失，无法就地落位";
        }
        Position toPos = positionService.getPosition(step.getToPosition());
        if (toPos == null) {
            return "目标库位不存在: " + step.getToPosition();
        }
        boolean allowLifoStorageRack = isLifoStep(step);

        // 目标位已有货：说明货确实到位（或已被占用），只做状态收口，不重复记账覆盖
        boolean alreadyLoaded = toPos.getState() == PositionState.HAS_RACK_GOODS;
        if (!alreadyLoaded) {
            PositionState after = step.getAfterToState() != null
                    ? step.getAfterToState() : PositionState.HAS_RACK_GOODS;
            if (step.getPalletCode() != null) {
                positionService.setPalletCode(step.getToPosition(), step.getPalletCode());
            }
            boolean released = positionService.unlockPosition(
                    step.getToPosition(), after,
                    step.lockToken(step.getToPosition()), allowLifoStorageRack);
            if (!released) {
                positionService.updateState(step.getToPosition(), after, allowLifoStorageRack);
            }
            log.info("TO位 {} → {}（就地落位记账）", step.getToPosition(), after.getDesc());
        }

        step.setAgvReleased(false);
        step.setStatus(StepStatus.COMPENSATED);
        taskPlanStore.onStepCompensated(step);
        releaseAgv(step);

        // FROM 位收口：就地落位的前提是取货已完成（上方守卫），货确定在目标位，
        // 源位必然已空。失败路径（compensateReleasedPositions / TO解锁失败回滚）
        // 曾把 FROM 位回锁"待核对"，此处账已平，锁一并释放，避免源位永久锁定。
        if (step.getFromPosition() != null && !step.getFromPosition().equals(step.getToPosition())) {
            try {
                Position fromPos = positionService.getPosition(step.getFromPosition());
                if (fromPos != null && step.getTaskNo().equals(fromPos.getLockedByTask())) {
                    PositionState fromState = step.getAfterFromState() != null
                            ? step.getAfterFromState() : PositionState.FREE;
                    positionService.unlockPosition(step.getFromPosition(), fromState,
                            step.lockToken(step.getFromPosition()), allowLifoStorageRack);
                    log.info("FROM位 {} → {}（就地落位释放待核对锁）",
                            step.getFromPosition(), fromState.getDesc());
                }
            } catch (Exception e) {
                log.warn("[补偿] 就地落位释放FROM位失败: {} taskNo={}",
                        step.getFromPosition(), step.getTaskNo(), e);
            }
        }
        // 登记摘除：FROM 锁已在本方法内定向释放，任务后续收尾不再重复处理
        compensatedSteps.remove(step.getStepId());
        // 与补偿完成同口径：取消计划内未派发的后续步骤，避免僵尸任务
        compensationService.cancelRemainingSteps(step);

        log.warn("[补偿] 就地落位完成: taskNo={}, stepNo=#{}, to={}, 已在该位={}",
                step.getTaskNo(), step.getStepNo(), step.getToPosition(), alreadyLoaded);
        return null;
    }

    /**
     * 人工确认「原地待处理」：不下发搬运，释放 AGV 许可并回传 WMS。
     *
     * @return null=已受理；非 null=拒绝原因
     */
    public String holdFailedStep(TaskStep step) {
        if (step == null) {
            return "步骤不存在";
        }
        if (!step.getStatus().isFailed()) {
            return "只有 FAILED 状态可以确认待处理，当前状态=" + step.getStatus().getDesc();
        }
        // "原地待处理"是车辆/货物语义（ settleAsFailed 走补偿收尾），非车辆步骤不占车不动货，无意义
        if (step.getKind() != StepKind.VEHICLE_MOVE) {
            return "原地待处理仅适用于车辆搬运步骤，" + step.getKind().getDesc() + "请用重试或人工放行";
        }
        compensationService.settleAsFailed(step, "人工确认原地待处理");
        step.setAgvReleased(false);
        releaseAgv(step);
        log.warn("[补偿] 人工确认原地待处理: taskNo={}, stepNo=#{}", step.getTaskNo(), step.getStepNo());
        return null;
    }

    /** 该步骤是否正在执行补偿（前端展示用） */
    public boolean isCompensating(String stepId) {
        return compensationTasks.values().stream()
                .anyMatch(t -> t.originStep.getStepId().equals(stepId));
    }

    /**
     * 该步骤的补偿任务运行视图（前端展示用），无运行中补偿返回 null。
     *
     * <p>补偿步骤是内存短动作（不落库、不进 plan），前端只能经由本视图看到
     * 反向搬运的执行状态。</p>
     */
    public java.util.Map<String, Object> getCompensationView(String stepId) {
        return compensationTasks.values().stream()
                .filter(t -> t.originStep.getStepId().equals(stepId))
                .findFirst()
                .map(t -> {
                    TaskStep c = t.compStep;
                    java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
                    m.put("compStepId", c.getStepId());
                    m.put("fromPosition", c.getFromPosition());
                    m.put("toPosition", c.getToPosition());
                    m.put("agvStatus", c.getAgvStatus());
                    return m;
                })
                .orElse(null);
    }

    /** 人工补偿条件（不看 compensation_mode，运维通道） */
    private boolean canManuallyCompensate(TaskStep step) {
        return isPickupDone(step)
                && step.getKind() == StepKind.VEHICLE_MOVE
                && step.getVehicleClass() != null
                && step.getFromPosition() != null
                && step.getToPosition() != null;
    }

    // ==================== GUI 重试 ====================

    public void retryFailedStep(TaskStep step) {
        // 人工重试优先于任何待触发的自动重试：先把登记取消，避免退避到点后又重跑一遍
        retryScheduler.cancel(step);
        if (!step.getStatus().canRetry()) {
            log.warn("步骤 {} 不是 FAILED 状态({})，无法重试", step.getStepId(), step.getStatus());
            return;
        }

        // 生成新 stepId，更新 requestData 中的 batchNumber
        String oldStepId = step.getStepId();
        String newStepId = SnowflakeIdGenerator.nextStepId();
        // 非车辆步骤（如 SIGNAL_WAIT）requestData 可能为 null，跳过 batchNumber 替换
        if (step.getRequestData() != null) {
            step.setRequestData(step.getRequestData().replace(
                    "\"batchNumber\":\"" + oldStepId + "\"",
                    "\"batchNumber\":\"" + newStepId + "\""));
        }

        log.info("重试步骤: {} → {}, taskNo={}, stepNo=#{}", oldStepId, newStepId, step.getTaskNo(), step.getStepNo());

        step.setStepId(newStepId);
        step.setStatus(StepStatus.PENDING);
        step.setFailReason(null);
        step.setAgvCommandId(null);
        step.setAgvReleased(false);    // 重新入队，需重新释放
        step.setPickupCompleted(false); // 重试=整步重新执行，取货标记随新 stepId 归零（否则新一次取货不会被处理）

        // 持久化：删除旧 DB 记录 + 插入新记录 + 更新计划状态为 CREATED
        taskPlanStore.replaceStepId(step, oldStepId);
        taskPlanStore.onStepResetToPending(step);

        // S3：非车辆步骤不进 AGV 队列，直接进入执行器重新注册
        StepKindDescriptor desc = stepKindRegistry.descriptor(step.getKind());
        if (runtimeEnabled && desc != null && !desc.requiresVehicle()) {
            executeStep(step);
        } else {
            agvTaskQueue.submit(step.getVehicleClass(), step);
        }
    }

    // ==================== 人工强制完成（异常兜底） ====================

    /**
     * 人工强制完成 FAILED 步骤 —— 用于重试仍失败、需要人工确认「AGV 实际已送达」的异常场景。
     *
     * <p>复用 RCS status=4 完成链路，但按取货状态分流，避免重复处理 FROM 位：</p>
     * <ul>
     *   <li>取货已完成（{@code pickupCompleted} 持久化标记为真）：只更新 TO 位状态 + 转移托盘码，
     *       FROM 位保持取货时的结果不动（{@link #isPickupDone}）；</li>
     *   <li>取货未完成：先补做取货完成（释放 FROM 位、暂存托盘码），再走完成流程。</li>
     * </ul>
     * <p>随后步骤置 DONE 并推进下一步，末步完成时照常回调 WMS。</p>
     *
     * <p>与正常回调的差异：FAILED 步骤已从 {@code pendingSteps} 移除，这里重新注册后再触发，
     * 使状态机与人工意图一致。TO 位/托盘将按「已送达」流转，不可撤销。</p>
     *
     * @return true=已受理；false=步骤不为 FAILED/SUSPENDED 状态，未做任何变更
     */
    public boolean forceCompleteFailedStep(TaskStep step) {
        // SUSPENDED 同样受理：超时挂起最常见的原因就是回调丢了，车其实早已送达，
        // 此时人工确认后按"已送达"闭环是正确处置（重试反而会让车再跑一趟）
        if (step != null) {
            // 人工强制完成必须压过待触发的自动重试，否则重试会把已完成的步骤再跑一遍
            retryScheduler.cancel(step);
        }
        if (step == null || (!step.getStatus().isFailed() && !step.getStatus().isSuspended())) {
            log.warn("强制完成被拒绝: 步骤不是 FAILED/SUSPENDED 状态, step={}",
                    step == null ? "null" : step.getStepId() + "/" + step.getStatus());
            return false;
        }

        // 人工强制完成会覆盖补偿流程，清理待补偿登记与补偿中的任务绑定
        compensationService.removePending(step.getStepId());

        boolean pickupDone = isPickupDone(step);
        log.warn("人工强制完成失败步骤: stepId={}, taskNo={}, stepNo=#{}, 取货已完成={} (FROM位将{})，原失败原因={}",
                step.getStepId(), step.getTaskNo(), step.getStepNo(), pickupDone,
                pickupDone ? "保持现状不改写" : "在取货环节释放", step.getFailReason());

        step.setFailReason(null);
        pendingSteps.put(step.getStepId(), step);
        handleRcsCallback(step.getStepId(), 4, 3);
        return true;
    }

    // ==================== RCS 取消 ====================

    /**
     * S3：非车辆步骤人工放行 / 强制完成（EXECUTING 挂起恢复、FAILED 兜底）。
     * 走 runtime.forceComplete——SIGNAL_WAIT 会先移除等待注册再完成；
     * 车辆步骤请走 {@link #forceCompleteFailedStep}（位置收尾分流）。
     *
     * @return true=已受理
     */
    public boolean forceCompleteKindStep(TaskStep step) {
        if (!runtimeEnabled) {
            log.warn("非车辆步骤人工放行被拒: feature.step-runtime.enabled 未开启, stepId={}",
                    step == null ? null : step.getStepId());
            return false;
        }
        if (step == null) {
            return false;
        }
        // 状态防呆：DONE 重复放行会重复推进下一步（重复下发），PENDING 还没开始无需放行
        if (step.getStatus().isDone() || step.getStatus().isPending()) {
            log.warn("非车辆步骤人工放行被拒: 状态={}（仅 EXECUTING/FAILED/SUSPENDED 受理）, stepId={}",
                    step.getStatus(), step.getStepId());
            return false;
        }
        StepRuntime runtime = stepKindRegistry.resolveRuntime(step.getKind());
        if (runtime == null) {
            log.warn("非车辆步骤人工放行被拒: 未注册种类 kind={}, stepId={}", step.getKind(), step.getStepId());
            return false;
        }
        try {
            runtime.forceComplete(new StepContext(step, this));
            return true;
        } catch (Exception e) {
            log.error("非车辆步骤人工放行异常: stepId={}", step.getStepId(), e);
            return false;
        }
    }

    public String cancelExecutingStep(String taskNo) {
        for (Map.Entry<String, TaskStep> entry : pendingSteps.entrySet()) {
            TaskStep step = entry.getValue();
            if (!taskNo.equals(step.getTaskNo())) {
                continue;
            }

            String batchNumber = entry.getKey();
            log.info("取消RCS执行中步骤: batchNumber={}, stepNo=#{}, type={}",
                    batchNumber, step.getStepNo(), typeDesc(step));

            RcsInstance cancelTarget = resolveRcsInstance(step);
            if (agvDriver.isEnabled(cancelTarget) && step.getAgvCommandId() != null) {
                boolean cancelResult;
                try {
                    cancelResult = agvDriver.cancelTask(cancelTarget, batchNumber);
                    log.info("AgvDriver取消响应: batchNumber={}, result={}", batchNumber, cancelResult);
                } catch (Exception e) {
                    log.error("AGV取消请求失败 batchNumber={}, 拒绝取消: {}", batchNumber, e.getMessage());
                    return "rejected";
                }

                if (!cancelResult) {
                    log.warn("AgvDriver拒绝取消: batchNumber={}", batchNumber);
                    return "rejected";
                }
            } else {
                log.info("AgvDriver未启用或无cmdId，跳过取消: batchNumber={}", batchNumber);
            }

            pendingSteps.remove(batchNumber);
            fromReleasedSteps.remove(batchNumber);

            step.setAgvStatus(5);
            step.setFailReason("任务已取消");
            step.setStatus(StepStatus.CANCELLED);
            taskPlanStore.onStepCancelled(step);

            releaseAgv(step);

            log.info("RCS执行中步骤已取消: taskNo={}, batchNumber={}", taskNo, batchNumber);
            return "accepted";
        }
        // S3：非车辆步骤（如 SIGNAL_WAIT）不进 pendingSteps，走等待注册表取消
        if (runtimeEnabled) {
            int cancelled = signalWaitManager.cancelByTask(taskNo);
            if (cancelled > 0) {
                log.info("已取消 {} 个非车辆执行中步骤: taskNo={}", cancelled, taskNo);
                return "accepted";
            }
        }

        log.debug("无RCS执行中步骤: taskNo={}", taskNo);
        return "no_step";
    }

    // ==================== 工具 ====================

    private void printPlanSummary(TaskPlan plan) {
        log.info("  任务单号: {}", plan.getTaskNo());
        log.info("  总步骤数: {}", plan.getTotalSteps());
        log.info("  各步骤状态:");
        for (TaskStep s : plan.getAllSteps()) {
            log.info("    #{} {}: {}", s.getStepNo(), classLabel(s), s.getStatus().getDesc());
        }
    }

    // ==================== 工具（动态品类安全视图） ====================

    /**
     * 品类展示名：存量品类取 StepType.getDesc()（日志逐字符一致），
     * 动态新品类（无法映射存量枚举，stepType 视图为 null）回退 vehicleClass 原文。
     */
    private static String typeDesc(TaskStep step) {
        if (step.getStepType() != null) {
            return step.getStepType().getDesc();
        }
        return step.getVehicleClass() != null ? step.getVehicleClass() : "无品类";
    }

    /** 品类编码：存量品类取 StepType.name()，动态新品类回退 vehicleClass 原文 */
    private static String classLabel(TaskStep step) {
        if (step.getStepType() != null) {
            return step.getStepType().name();
        }
        return step.getVehicleClass() != null ? step.getVehicleClass() : "NONE";
    }
}
