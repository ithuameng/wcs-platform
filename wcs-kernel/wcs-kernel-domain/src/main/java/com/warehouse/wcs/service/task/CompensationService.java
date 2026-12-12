package com.warehouse.wcs.service.task;

import com.warehouse.wcs.model.CompensationMode;
import com.warehouse.wcs.model.CompensationTarget;
import com.warehouse.wcs.model.ExceptionType;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.kernel.model.TaskStepRuntimeView;
import com.warehouse.wcs.kernel.port.ExceptionCommandPort;
import com.warehouse.wcs.kernel.port.TaskStepRuntimePort;
import com.warehouse.wcs.service.config.spi.SceneConfigProvider;
import com.warehouse.wcs.service.orchestration.StepBuilder;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.spi.PositionPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 步骤失败补偿（Saga 反向恢复）。
 *
 * <p><b>背景</b>：WCS 搬运是不可逆物理动作，没有数据库式回滚，只能再跑一次反向搬运。
 * 步骤失败且货物已经在车上时，系统必须回答一个问题：货去哪？</p>
 *
 * <ul>
 *   <li>{@link CompensationTarget#ORIGIN} — 退回失败步骤的 FROM 位，事务闭环，WCS 账实恢复</li>
 *   <li>{@link CompensationTarget#ABNORMAL_AREA} — 送异常区，货位变化由 WMS 回传携带</li>
 * </ul>
 *
 * <p><b>硬约束</b>：</p>
 * <ol>
 *   <li>只处理「取货已完成」的失败 —— 取货前失败没有物理位移，补偿是空跑；</li>
 *   <li>补偿步骤绝不进入 {@code plan.getSteps()} / {@code planMap} 推进链 —— 否则会冒充原步骤成功，
 *       把编排状态机推错位；本类构造的补偿步骤只在本类与 StepExecutor 的独立队列间流转；</li>
 *   <li>只补一次：补偿自身失败立即降级人工，禁止自动重试（否则 AGV 无限空跑）。</li>
 * </ol>
 *
 * <p><b>补偿步骤本体不落 t_task_step</b>，但补偿映射与状态落步骤运行态表：
 * 原步骤 stepId → 补偿步骤 stepId，以及 COMPENSATING / DONE / FAILED / CANCELLED。
 * 进程重启后据此重建待补偿队列，MANUAL 挂起的补偿不会丢失。</p>
 */
@Component
public class CompensationService {
    @Autowired
    private StepBuilder stepBuilder = StepBuilder.defaults();


    private static final Logger log = LoggerFactory.getLogger(CompensationService.class);

    private final ObjectProvider<SceneConfigProvider> sceneConfigProvider;
    private final PositionPort positionService;
    private final TaskPlanStorePort taskPlanStore;
    private final ExceptionCommandPort exceptionService;
    private final TaskStepRuntimePort runtimeStore;

    /** 待补偿步骤（key=原失败 stepId）：MANUAL 模式下挂起等人工，同时防止重复发起 */
    private final Map<String, TaskStep> pendingCompensations = new ConcurrentHashMap<>();

    /** 补偿下发通道（@Lazy 打断与 StepExecutor 的构造期循环依赖；单测环境可为 null） */
    @Autowired(required = false)
    @Lazy
    private StepExecutor stepExecutor;

    public CompensationService(ObjectProvider<SceneConfigProvider> sceneConfigProvider,
                               PositionPort positionService,
                               TaskPlanStorePort taskPlanStore,
                               ExceptionCommandPort exceptionService,
                               TaskStepRuntimePort runtimeStore) {
        this.sceneConfigProvider = sceneConfigProvider;
        this.positionService = positionService;
        this.taskPlanStore = taskPlanStore;
        this.exceptionService = exceptionService;
        this.runtimeStore = runtimeStore;
    }

    /**
     * 重启后重建待补偿队列：从运行态表找出所有 COMPENSATING 步骤，
     * 按 stepId 从已恢复的 TaskPlan 中找原步骤重新登记——MANUAL 模式的人工补偿不会因重启丢失。
     * Order(3) 在 TaskPlanStorePort.resumeExecution(Order 0) 与 runtime rehydrate(Order 2) 之后。
     */
    @Order(3)
    @EventListener(ApplicationReadyEvent.class)
    public void restorePendingCompensations() {
        try {
            List<TaskStepRuntimeView> records = runtimeStore.findCompensating();
            int restored = 0;
            for (TaskStepRuntimeView r : records) {
                if (r.getStepId() == null || pendingCompensations.containsKey(r.getStepId())) continue;
                TaskStep found = findStep(r.getStepId());
                if (found != null) {
                    pendingCompensations.put(r.getStepId(), found);
                    restored++;
                    log.warn("[补偿] 重启重建待补偿步骤: taskNo={}, stepNo=#{}, stepId={}, compStepId={}",
                            found.getTaskNo(), found.getStepNo(), r.getStepId(), r.getCompStepId());
                } else {
                    log.warn("[补偿] 重启重建失败：找不到步骤 stepId={}", r.getStepId());
                }
            }
            if (restored > 0) {
                log.warn("[补偿] 重启重建待补偿队列完成: {} 个步骤待人工处置", restored);
            }
        } catch (Exception e) {
            log.error("[补偿] 重启重建待补偿队列异常", e);
        }
    }

    private TaskStep findStep(String stepId) {
        for (TaskPlan plan : taskPlanStore.getAllPlans()) {
            for (TaskStep s : plan.getAllSteps()) {
                if (stepId.equals(s.getStepId())) return s;
            }
        }
        return null;
    }

    // ==================== 配置读取 ====================

    /** 当前场景配置，无 Provider 实现时返回 null（视为不补偿） */
    private SceneConfig currentConfig() {
        SceneConfigProvider provider = sceneConfigProvider.getIfAvailable();
        return provider != null ? provider.getActiveScene() : null;
    }

    /** 当前补偿模式，任何异常/缺失都兜底 NONE（历史配置零影响） */
    public CompensationMode currentMode() {
        SceneConfig cfg = currentConfig();
        return cfg != null && cfg.getCompensationMode() != null
                ? cfg.getCompensationMode() : CompensationMode.NONE;
    }

    /** 当前补偿落点，兜底 ORIGIN */
    public CompensationTarget currentTarget() {
        SceneConfig cfg = currentConfig();
        return cfg != null && cfg.getCompensationTarget() != null
                ? cfg.getCompensationTarget() : CompensationTarget.ORIGIN;
    }

    // ==================== 接管判定 ====================

    /**
     * 该失败是否由补偿流程接管。
     *
     * <p>接管意味着调用方<b>不得</b>立即回传 WMS、<b>不得</b>释放 AGV 许可——由补偿结束时统一收口。</p>
     *
     * @param step       失败的步骤
     * @param pickupDone 该步骤取货是否已完成（货在车上）
     */
    public boolean shouldIntercept(TaskStep step, boolean pickupDone) {
        CompensationMode mode = currentMode();
        if (!mode.isEnabled()) {
            return false;
        }
        if (!pickupDone) {
            // 取货前失败：没有物理位移，补偿无意义，保持历史 FAILED 行为
            return false;
        }
        if (step.getKind() != StepKind.VEHICLE_MOVE || step.getVehicleClass() == null) {
            // 非车辆步骤（信号等待等）没有物理搬运
            return false;
        }
        if (step.getFromPosition() == null || step.getToPosition() == null) {
            return false;
        }
        // RCS 状态 6 = 异常可自动恢复：交给 RCS 自行恢复，此时抢跑反向搬运会与其自动恢复打架，
        // 造成同一托货被搬两次。只有 5（明确失败/取消）才由 WCS 接管补偿。
        if (step.getAgvStatus() != null && step.getAgvStatus() == 6) {
            log.info("[补偿] RCS状态=6(可自动恢复)，不接管补偿: taskNo={}, stepNo=#{}",
                    step.getTaskNo(), step.getStepNo());
            return false;
        }
        return true;
    }

    /** 登记待补偿步骤（MANUAL 挂起用，同时落库防止重启丢失/重复发起） */
    public void registerPending(TaskStep step) {
        pendingCompensations.put(step.getStepId(), step);
        runtimeStore.update(step.getStepId(), null, null, "COMPENSATING");
    }

    /** 是否为待补偿步骤（内存 + DB 兜底，重启后内存未重建时也能判定） */
    public boolean isPending(String stepId) {
        if (pendingCompensations.containsKey(stepId)) {
            return true;
        }
        TaskStepRuntimeView runtime = runtimeStore.get(stepId);
        return runtime != null && "COMPENSATING".equals(runtime.getCompStatus());
    }

    /** 移除待补偿登记（落 CANCELLED，与补偿完成/失败区分） */
    public TaskStep removePending(String stepId) {
        runtimeStore.update(stepId, null, null, "CANCELLED");
        return pendingCompensations.remove(stepId);
    }

    // ==================== 构造补偿步骤 ====================

    /**
     * 构造反向搬运步骤（不落库、不进 plan）。
     *
     * <p>方向：{@code from = 失败步骤的 to}（货当前所在）→ {@code to = 落点}。
     * 车辆品类沿用失败步骤——货就在这辆车上，不该换品类。</p>
     *
     * @return 补偿步骤；落点不可用（异常区已满）时返回 null
     */
    public TaskStep build(TaskPlan plan, TaskStep failedStep, CompensationTarget target) {
        if (target == null || !target.requiresMove()) {
            return null;
        }

        String targetPosition;
        if (target == CompensationTarget.ABNORMAL_AREA) {
            Position slot = positionService.findAndLock(
                    ZoneType.ABNORMAL_AREA, PositionState.FREE, failedStep.getTaskNo());
            if (slot == null) {
                log.error("[补偿] 异常区无可用库位，无法送异常区: taskNo={}, stepNo=#{}",
                        failedStep.getTaskNo(), failedStep.getStepNo());
                return null;
            }
            targetPosition = slot.getPositionCode();
            log.info("[补偿] 已锁定异常区库位: {} (taskNo={})", targetPosition, failedStep.getTaskNo());
        } else {
            targetPosition = failedStep.getFromPosition();
        }

        PositionState payloadState = inferPayloadState(failedStep);
        String stepId = com.warehouse.wcs.utils.SnowflakeIdGenerator.nextStepId();

        TaskStep comp = new TaskStep(
                stepId, failedStep.getTaskNo(), failedStep.getStepNo(),
                StepKind.VEHICLE_MOVE, failedStep.getVehicleClass(), null,
                failedStep.getToPosition(),          // 货当前所在（失败步骤的目标位）
                targetPosition,                       // 落点
                null, null,                           // 不走责任链校验，expect 全空
                null,                                 // 不动 FROM 位
                payloadState,                         // 落点应变为
                stepBuilder.buildRequestData(stepId, failedStep.getVehicleClass(),
                        failedStep.getToPosition(), targetPosition),
                null, null, null);

        // 持久化补偿映射：原步骤 stepId → 补偿步骤 stepId，重启后据此识别补偿已发起
        runtimeStore.update(failedStep.getStepId(), null, stepId, "COMPENSATING");
        log.info("[补偿] 构造反向搬运: taskNo={}, stepNo=#{}, {} → {} (落点={}), 载荷状态={}",
                failedStep.getTaskNo(), failedStep.getStepNo(), failedStep.getToPosition(),
                targetPosition, target.getDesc(), payloadState.getDesc());
        return comp;
    }

    /**
     * 推断车上载荷对应的库位状态。
     *
     * <p>取货前 FROM 位的状态就是货物的原始形态：空架还是带托盘货物。
     * 推到不出来时按「带托盘货物」保守处理（宁可多记货物，不可丢货）。</p>
     */
    private PositionState inferPayloadState(TaskStep step) {
        if (step.getExpectFromState() == PositionState.HAS_RACK) {
            return PositionState.HAS_RACK;
        }
        return PositionState.HAS_RACK_GOODS;
    }

    /** 链取消补偿/普通补偿都可能带 chainNo，只有 LIFO 链需要放行 STORAGE 空架。 */
    private static boolean isLifoCompensation(TaskStep compStep, TaskStep originStep) {
        return (compStep != null && compStep.getChainNo() != null)
                || (originStep != null && originStep.getChainNo() != null);
    }

    // ==================== LIFO 链式取消补偿（P3-2） ====================

    /**
     * 链中途取消补偿：接驳位不能遗留无主支架。
     *
     * <p>由 {@code TaskPlanStorePort.cancelPlan} 在计划标记 CANCELLED 后调用。
     * 推导规则（只依赖计划步骤状态，重启后依然可恢复推导）：
     * DONE 的 REHANDLE_OUT 使接驳位压上支架（+1），DONE 的 REHANDLE_BACK 取走支架（-1），
     * 差值即"还压在接驳位上的支架"；对每个遗留支架生成 REHANDLE_BACK 反向补偿，
     * 落点 = 支架原栈的最外 FREE 空位（不还原原位）。</p>
     *
     * <p>补偿步骤走独立补偿队列（{@link StepExecutor#dispatchExternalCompensation}），
     * 绝不进入 plan 推进链；补偿发起失败只告警不重试，剩余支架转人工。</p>
     *
     * @param plan 被取消的任务计划
     * @return 实际发起的回迁补偿数量
     */
    public int compensateChainCancellation(TaskPlan plan) {
        List<TaskStep> comps = buildChainRehandleBacks(plan);
        int dispatched = 0;
        for (TaskStep comp : comps) {
            TaskStep originOut = findOriginOut(plan, comp.getFromPosition());
            if (stepExecutor != null && originOut != null) {
                stepExecutor.dispatchExternalCompensation(comp, originOut);
                dispatched++;
                log.warn("[补偿] 链取消，接驳位支架回迁补偿已下发: task={}, chain={}, {} → {}",
                        comp.getTaskNo(), comp.getChainNo(), comp.getFromPosition(), comp.getToPosition());
            } else {
                log.error("[补偿] 链取消补偿未下发（无下发通道或原始步骤缺失），转人工处理: chain={}, {} → {}",
                        comp.getChainNo(), comp.getFromPosition(), comp.getToPosition());
            }
        }
        return dispatched;
    }

    /**
     * 构建接驳位遗留支架的回迁补偿步骤（不落库、不进 plan 推进链）。
     */
    public List<TaskStep> buildChainRehandleBacks(TaskPlan plan) {
        if (plan == null || plan.getAllSteps() == null) {
            return List.of();
        }

        Map<String, Integer> dockHolds = new LinkedHashMap<>();
        for (TaskStep s : plan.getAllSteps()) {
            String role = s.getStepRole();
            if (role == null) {
                continue;
            }
            if ("REHANDLE_OUT".equals(role) && s.getStatus() == StepStatus.DONE) {
                dockHolds.merge(s.getToPosition(), 1, Integer::sum);
            } else if ("REHANDLE_BACK".equals(role) && s.getStatus() == StepStatus.DONE) {
                dockHolds.computeIfPresent(s.getFromPosition(), (k, v) -> v <= 1 ? null : v - 1);
            }
        }
        if (dockHolds.isEmpty()) {
            return List.of();
        }

        List<TaskStep> comps = new ArrayList<>();
        Set<String> usedSlots = new HashSet<>();
        // 接驳栈 LIFO：dockHolds 保持 REHANDLE_OUT 放入顺序，最后放入的支架先回迁
        List<String> dockCodes = new ArrayList<>(dockHolds.keySet());
        for (int i = dockCodes.size() - 1; i >= 0; i--) {
            String dock = dockCodes.get(i);
            TaskStep originOut = findOriginOut(plan, dock);
            String stackCode = resolveStackCode(originOut);
            String slot = pickReachableStackSlot(stackCode, dock, usedSlots);
            if (originOut == null || slot == null) {
                log.error("[补偿] 无法确定链取消回迁落点，转人工处理: task={}, chain={}, dock={}, stack={}",
                        plan.getTaskNo(), plan.getChainNo(), dock, stackCode);
                continue;
            }
            comps.add(buildChainRehandleBack(plan, originOut, dock, slot));
            usedSlots.add(slot);
        }
        if (!comps.isEmpty()) {
            log.warn("[补偿] 链取消，构造接驳位支架回迁补偿 {} 个: task={}, chain={}",
                    comps.size(), plan.getTaskNo(), plan.getChainNo());
        }
        return comps;
    }

    /** 支架原栈：取该接驳位对应 REHANDLE_OUT 步骤源位所属栈 */
    private String resolveStackCode(TaskStep originOut) {
        if (originOut == null || originOut.getFromPosition() == null) {
            return null;
        }
        Position origin = positionService.getPosition(originOut.getFromPosition());
        return origin != null ? origin.getStackCode() : null;
    }

    /** 栈内可达的最里空位：最外已占/锁定深度之后的第一个 FREE（避免落入被外侧挡住的洞） */
    private String pickReachableStackSlot(String stackCode, String excludeCode, Set<String> usedSlots) {
        if (stackCode == null) {
            return null;
        }
        List<Position> positions = new ArrayList<>();
        for (Position p : positionService.getAllPositions().values()) {
            if (stackCode.equals(p.getStackCode()) && p.getDepthIndex() != null) {
                positions.add(p);
            }
        }
        if (positions.isEmpty()) {
            return null;
        }

        int maxOccupied = 0;
        for (Position p : positions) {
            if (p.getState() != PositionState.FREE || p.hasBusinessLock()
                    || p.getLockedByTask() != null || usedSlots.contains(p.getPositionCode())
                    || p.getPositionCode().equals(excludeCode)) {
                maxOccupied = Math.max(maxOccupied, p.getDepthIndex());
            }
        }
        final int firstAvailableDepth = maxOccupied + 1;
        return positions.stream()
                .filter(p -> p.getState() == PositionState.FREE)
                .filter(p -> !p.hasBusinessLock())
                .filter(p -> p.getLockedByTask() == null)
                .filter(p -> !usedSlots.contains(p.getPositionCode()))
                .filter(p -> !p.getPositionCode().equals(excludeCode))
                .filter(p -> p.getDepthIndex() >= firstAvailableDepth)
                .min(Comparator.comparingInt(Position::getDepthIndex))
                .map(Position::getPositionCode)
                .orElse(null);
    }

    private TaskStep buildChainRehandleBack(TaskPlan plan, TaskStep originOut, String dock, String slotCode) {
        PositionState payload = inferPayloadState(originOut);
        String stepId = com.warehouse.wcs.utils.SnowflakeIdGenerator.nextStepId();

        TaskStep comp = new TaskStep(
                stepId, originOut.getTaskNo(), originOut.getStepNo(),
                StepKind.VEHICLE_MOVE, originOut.getVehicleClass(), null,
                dock, slotCode,
                null, null,                       // expect 全空：补偿不走责任链前置校验
                PositionState.FREE, payload,      // FROM 位（接驳位）回 FREE，落点回堆
                stepBuilder.buildRequestData(stepId, originOut.getVehicleClass(), dock, slotCode),
                null, null, null);

        comp.setChainNo(plan.getChainNo() != null ? plan.getChainNo() : originOut.getChainNo());
        comp.setSeqNo(originOut.getSeqNo());
        comp.setStepRole("REHANDLE_BACK");

        // 持久化补偿映射：重启后据此识别补偿已发起（与 build() 的恢复语义一致）
        runtimeStore.update(originOut.getStepId(), null, stepId, "COMPENSATING");
        return comp;
    }

    private TaskStep findOriginOut(TaskPlan plan, String dock) {
        if (dock == null) {
            return null;
        }
        for (TaskStep s : plan.getAllSteps()) {
            if ("REHANDLE_OUT".equals(s.getStepRole())
                    && dock.equals(s.getToPosition())
                    && s.getStatus() == StepStatus.DONE) {
                return s;
            }
        }
        return null;
    }

    // ==================== 补偿收口 ====================

    /**
     * 补偿送达：落点状态落地 + 托盘码回写 + 原步骤置 COMPENSATED + 对外回传。
     *
     * <p>对外状态仍是 {@code FAILED}——从 WMS 视角这次搬运没有完成，绝不能报 DONE。</p>
     */
    public void complete(TaskStep compStep, TaskStep originStep) {
        String position = compStep.getToPosition();
        PositionState state = compStep.getAfterToState();
        boolean allowLifoStorageRack = isLifoCompensation(compStep, originStep);

        try {
            Position landed = positionService.getPosition(position);
            if (landed != null && landed.getLockedByTask() != null
                    && !originStep.getTaskNo().equals(landed.getLockedByTask())) {
                // 落点已被其他任务锁定：物理上货已经送到，必须记账，但这里必须留痕（可能是并发抢占）
                log.error("[补偿] 落点已被其他任务锁定，仍按实际送达记账: {} 占用者={}，本任务={}",
                        position, landed.getLockedByTask(), originStep.getTaskNo());
            }
            positionService.updateState(position, state, allowLifoStorageRack);
            if (originStep.getPalletCode() != null && !originStep.getPalletCode().isEmpty()) {
                positionService.setPalletCode(position, originStep.getPalletCode());
            }
            landed = positionService.getPosition(position);
            if (landed != null && landed.getLockedByTask() != null
                    && originStep.getTaskNo().equals(landed.getLockedByTask())) {
                positionService.unlockPosition(position, state, originStep.getTaskNo(), allowLifoStorageRack);
            }
            log.info("[补偿] 送达落点: {} → {}, pallet={}", position, state.getDesc(), originStep.getPalletCode());
        } catch (Exception e) {
            log.error("[补偿] 落点状态写入失败: {} taskNo={}", position, originStep.getTaskNo(), e);
        }

        // 账已平（货确定送达落点）：释放 degrade 路径回锁的 FROM 位"待核对"锁。
        // 送异常区时 FROM 位确定已空，恢复其期望状态；退回原位时落点==FROM 位，
        // 上面 unlockPosition 已按载荷状态释放（锁已清），此处按占用者校验后自然跳过。
        if (originStep.getFromPosition() != null && !originStep.getFromPosition().equals(position)) {
            try {
                Position fromPos = positionService.getPosition(originStep.getFromPosition());
                if (fromPos != null && originStep.getTaskNo().equals(fromPos.getLockedByTask())) {
                    PositionState fromState = originStep.getAfterFromState() != null
                            ? originStep.getAfterFromState() : PositionState.FREE;
                    positionService.unlockPosition(originStep.getFromPosition(), fromState,
                            originStep.getTaskNo(), allowLifoStorageRack);
                    log.info("[补偿] 已释放FROM位待核对锁: {} → {}", originStep.getFromPosition(), fromState.getDesc());
                }
            } catch (Exception e) {
                log.warn("[补偿] 释放FROM位待核对锁失败: {} taskNo={}", originStep.getFromPosition(), originStep.getTaskNo(), e);
            }
        }

        originStep.setStatus(StepStatus.COMPENSATED);
        originStep.setFailReason(appendNote(originStep.getFailReason(),
                "已补偿至 " + position + "（" + state.getDesc() + "）"));
        runtimeStore.update(originStep.getStepId(), null, null, "DONE");
        pendingCompensations.remove(originStep.getStepId());

        // 落库（status=COMPENSATED）+ 对外回传 FAILED
        taskPlanStore.onStepCompensated(originStep);

        // 原步骤已终态，计划内未派发的后续步骤不再推进，自动取消
        // （否则 PENDING 步骤永远挂着，前端任务监控会出现"僵尸任务"）
        cancelRemainingSteps(originStep);

        // 自动关闭该步骤的关联 OPEN 异常单，解除派单门禁（DispatchGate 按
        // hasOpenByPosition 检查）对该库位后续派单的持续阻塞
        exceptionService.autoResolveByStep(originStep.getTaskNo(), originStep.getStepNo(),
                originStep.getStepId(), "货物已反向搬运至 " + position);

        log.warn("[补偿] 完成: taskNo={}, stepNo=#{}, 落点={}",
                originStep.getTaskNo(), originStep.getStepNo(), position);
    }

    /**
     * 步骤收口（补偿完成或就地落位）后，取消计划内尚未派发的后续步骤（PENDING/BLOCKED）。
     *
     * <p>只取消未派发的步骤——EXECUTING/SUSPENDED 可能已在车辆上，需人工裁决，
     * 不在此自动处理。失败步骤本身及之前的步骤不受影响。
     * 取消仅持久化（{@link TaskPlanStorePort#onStepCancelled}），不触发 WMS 回调——
     * 对外语义仍是 FAILED（onStepCompensated 已回传）。</p>
     *
     * <p>public：就地落位（{@code StepExecutor#localizeFailedStep}）与补偿完成走
     * 同样的收尾，防止多步骤任务的后续步骤变成僵尸任务。</p>
     */
    public void cancelRemainingSteps(TaskStep originStep) {
        try {
            TaskPlan plan = taskPlanStore.getPlan(originStep.getTaskNo());
            if (plan == null || plan.getAllSteps() == null) {
                return;
            }
            boolean cancelledAny = false;
            for (TaskStep s : plan.getAllSteps()) {
                if (s.getStepNo() <= originStep.getStepNo()) {
                    continue;
                }
                if (s.getStatus() == StepStatus.PENDING || s.getStatus() == StepStatus.BLOCKED) {
                    s.setStatus(StepStatus.CANCELLED);
                    s.setFailReason(appendNote(s.getFailReason(),
                            "前置步骤 #" + originStep.getStepNo() + " 已补偿，本步骤自动取消"));
                    taskPlanStore.onStepCancelled(s);
                    cancelledAny = true;
                }
            }
            if (cancelledAny) {
                log.warn("[补偿] 已自动取消未派发的后续步骤: taskNo={}, 自步骤#{}之后",
                        originStep.getTaskNo(), originStep.getStepNo());
            }
        } catch (Exception e) {
            log.warn("[补偿] 取消后续步骤异常: taskNo={}", originStep.getTaskNo(), e);
        }
    }

    /**
     * 补偿失败：立即降级人工，不再自动重试。
     *
     * <p>释放已占用的落点锁，原步骤保持 FAILED，此时才对外回传（避免 WMS 长时间无响应后再收到二次状态）。</p>
     */
    public void degrade(TaskStep compStep, TaskStep originStep, String reason) {
        if (compStep != null && compStep.getToPosition() != null) {
            try {
                Position target = positionService.getPosition(compStep.getToPosition());
                if (target != null && originStep.getTaskNo().equals(target.getLockedByTask())) {
                    positionService.unlockPosition(compStep.getToPosition(), PositionState.FREE,
                            originStep.getTaskNo());
                    log.info("[补偿] 已释放落点锁: {}", compStep.getToPosition());
                }
            } catch (Exception e) {
                log.warn("[补偿] 释放落点锁失败: {}", compStep.getToPosition(), e);
            }
        }

        originStep.setStatus(StepStatus.FAILED);
        originStep.setFailReason(appendNote(originStep.getFailReason(),
                "补偿失败，需人工处理：" + reason));
        runtimeStore.update(originStep.getStepId(), null, null, "FAILED");
        pendingCompensations.remove(originStep.getStepId());
        taskPlanStore.onStepFailed(originStep, true);

        // 补偿失败必须沉淀异常单：这是"货状态不确定"的唯一可用凭据
        exceptionService.reportCompensationFailed(originStep, "补偿失败，需人工处理：" + reason);

        log.error("[补偿] 失败并降级人工（不再自动重试）: taskNo={}, stepNo=#{}, 原因={}",
                originStep.getTaskNo(), originStep.getStepNo(), reason);
    }

    /**
     * 无需搬运的收口（HOLD / 无可用落点）：原步骤保持 FAILED，对外回传。
     */
    public void settleAsFailed(TaskStep originStep, String note) {
        originStep.setStatus(StepStatus.FAILED);
        originStep.setFailReason(appendNote(originStep.getFailReason(), note));
        runtimeStore.update(originStep.getStepId(), null, null, "FAILED");
        pendingCompensations.remove(originStep.getStepId());
        taskPlanStore.onStepFailed(originStep, true);

        // 无自动收口路径（HOLD / 无可用落点）：落人工介入单，保证异常不会被日志淹没
        exceptionService.report(ExceptionType.MANUAL, originStep.getTaskNo(), originStep.getStepNo(),
                originStep.getStepId(), originStep.getToPosition(),
                originStep.getFromPosition(), originStep.getToPosition(), note);
    }

    private String appendNote(String origin, String note) {
        if (origin == null || origin.isEmpty()) {
            return note;
        }
        return origin + " | " + note;
    }
}
