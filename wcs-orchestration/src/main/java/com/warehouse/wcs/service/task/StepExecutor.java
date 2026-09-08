package com.warehouse.wcs.service.task;

import com.warehouse.wcs.model.*;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.task.step.DispatchHandler;
import com.warehouse.wcs.service.task.step.LockHandler;
import com.warehouse.wcs.service.task.step.StepHandler;
import com.warehouse.wcs.service.task.step.ValidateHandler;
import com.warehouse.wcs.spi.AgvDriver;
import com.warehouse.wcs.utils.SnowflakeIdGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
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
 */
@Component
public class StepExecutor implements AgvTaskQueue.StepExecutorCallback {

    private static final Logger log = LoggerFactory.getLogger(StepExecutor.class);

    private final PositionService positionService;
    private final AgvTaskQueue agvTaskQueue;
    private final TaskPlanStore taskPlanStore;
    private final AgvDriver agvDriver;

    /** Phase 1-3 同步处理链（不可变注册顺序） */
    private final List<StepHandler> syncChain;

    /** 等待 RCS 回调的步骤（key=stepId/batchNumber） */
    private final Map<String, TaskStep> pendingSteps = new ConcurrentHashMap<>();

    /** FROM 位已提前释放的步骤标记 */
    private final Map<String, Boolean> fromReleasedSteps = new ConcurrentHashMap<>();

    public StepExecutor(PositionService positionService,
                        AgvTaskQueue agvTaskQueue,
                        TaskPlanStore taskPlanStore,
                        AgvDriver agvDriver,
                        ValidateHandler validateHandler,
                        LockHandler lockHandler,
                        DispatchHandler dispatchHandler) {
        this.positionService = positionService;
        this.agvTaskQueue = agvTaskQueue;
        this.taskPlanStore = taskPlanStore;
        this.agvDriver = agvDriver;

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
                if (step.isPickupCompleted() && step.getStatus() == StepStatus.EXECUTING) {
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

    // ==================== Phase 1-3：同步责任链 ====================

    @Override
    public void executeStep(TaskStep step) {
        log.info("==================================================");
        log.info("开始执行 {} (AGV={})", step, step.getAssignedAgvId());
        log.info("==================================================");

        // 恢复路径：AGV 指令已下发，库位锁已保留，跳过错→直接注册等待回调
        boolean isResume = step.getStatus() == StepStatus.EXECUTING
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

    /**
     * 释放 AGV（直通模式按类型通知空闲，旧模式按槽位释放）。
     * RCS 自主分配模式下 assignedAgvId 为 null，必须走类型级释放。
     */
    private void releaseAgv(TaskStep step) {
        if (step == null) return;
        if (agvTaskQueue.isRcsAssign()) {
            agvTaskQueue.onAgvIdle(step.getStepType(), step.getTaskNo());
        } else {
            agvTaskQueue.onAgvIdle(step.getAssignedAgvId());
        }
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
        TaskStep step = pendingSteps.remove(batchNumber);

        if (step == null) {
            log.warn("RCS回调未找到对应步骤: batchNumber={}, status={} (可能已被处理或超时)", batchNumber, status);
            return;
        }

        log.info("收到RCS回调: batchNumber={}, status={}, pickupCompleted={}, stepNo=#{}, type={}",
                batchNumber, status, pickupCompleted, step.getStepNo(), step.getStepType().getDesc());

        step.setAgvStatus(status);

        if (status != null && status == 4) {
            // 已完成：若取货未完成则先补做
            if (!Boolean.TRUE.equals(fromReleasedSteps.get(batchNumber))) {
                log.info("status=4 但取货尚未完成，自动补做取货: {}", batchNumber);
                onPickupCompleted(step);
            }
            onAgvCompleted(step);
            fromReleasedSteps.remove(batchNumber);
        } else if (status != null && (status == 5 || status == 6)) {
            fromReleasedSteps.remove(batchNumber);
            failStep(step, "RCS回调异常状态: status=" + status);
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

    private void onPickupCompleted(TaskStep step) {
        if (Boolean.TRUE.equals(fromReleasedSteps.get(step.getStepId()))) {
            log.warn("FROM位已释放，跳过重复取货完成: {}", step.getStepId());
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
                            step.getFromPosition(), step.getAfterFromState(), step.getTaskNo());
                    log.info("取货完成 FROM位 {} 被后续步骤复用，保留任务锁 (preLockState→{})",
                            step.getFromPosition(), step.getAfterFromState().getDesc());
                } else {
                    String lockToken = step.lockToken(step.getFromPosition());
                    boolean ok = positionService.unlockPosition(
                            step.getFromPosition(), step.getAfterFromState(), lockToken);
                    if (!ok) {
                        log.error("取货完成 FROM位解锁失败: {}", step.getFromPosition());
                    }
                    log.info("FROM位 {} → {} (取货完成)", step.getFromPosition(), step.getAfterFromState().getDesc());
                }
            } else {
                positionService.updateState(step.getFromPosition(), step.getAfterFromState());
                log.info("FROM位 {} → {} (取货完成)", step.getFromPosition(), step.getAfterFromState().getDesc());
            }
        }

        fromReleasedSteps.put(step.getStepId(), true);
        step.setPickupCompleted(true);
        taskPlanStore.persistPickupCompleted(step);
    }

    public boolean isPickupCompleted(String stepId) {
        return Boolean.TRUE.equals(fromReleasedSteps.get(stepId));
    }

    // ==================== AGV 完成 ====================

    private void onAgvCompleted(TaskStep step) {
        log.info("AGV回调处理: {} 完成", step.getStepId());

        boolean fromAlreadyReleased = Boolean.TRUE.equals(fromReleasedSteps.get(step.getStepId()));
        boolean fromOk = true;
        boolean toOk = true;

        // 0. palletCode 转移
        transferPalletCode(step);

        // 1. 释放/更新 FROM 位
        if (!fromAlreadyReleased && step.getAfterFromState() != null) {
            if (step.getExpectFromState() != null) {
                if (isPositionNeededByLaterSteps(step, step.getFromPosition())) {
                    fromOk = positionService.updatePreLockState(
                            step.getFromPosition(), step.getAfterFromState(), step.getTaskNo());
                    if (!fromOk) {
                        log.error("FROM位保留锁失败（preLockState更新失败）: {}", step.getFromPosition());
                    } else {
                        log.info("FROM位 {} 被后续步骤复用，保留任务锁 (preLockState→{})",
                                step.getFromPosition(), step.getAfterFromState().getDesc());
                    }
                } else {
                    String lockToken = step.lockToken(step.getFromPosition());
                    fromOk = positionService.unlockPosition(
                            step.getFromPosition(), step.getAfterFromState(), lockToken);
                    if (!fromOk) {
                        log.error("FROM位解锁失败（可能已被其他任务占用）: {}", step.getFromPosition());
                    }
                    log.info("FROM位 {} → {}", step.getFromPosition(), step.getAfterFromState().getDesc());
                }
            } else {
                positionService.updateState(step.getFromPosition(), step.getAfterFromState());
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
                            step.getToPosition(), step.getAfterToState(), step.getTaskNo());
                    if (!toOk) {
                        log.error("TO位保留锁失败（preLockState更新失败）: {}", step.getToPosition());
                    } else {
                        log.info("TO位 {} 被后续步骤复用，保留任务锁 (preLockState→{})",
                                step.getToPosition(), step.getAfterToState().getDesc());
                    }
                } else {
                    String lockToken = step.lockToken(step.getToPosition());
                    toOk = positionService.unlockPosition(
                            step.getToPosition(), step.getAfterToState(), lockToken);
                    if (!toOk) {
                        log.error("TO位解锁失败（可能已被其他任务占用）: {}", step.getToPosition());
                    }
                }
            } else {
                positionService.updateState(step.getToPosition(), step.getAfterToState());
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
            if (later.getStatus() == StepStatus.DONE) continue;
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

        plan.advancePastStep(step.getStepNo());
        taskPlanStore.updatePlanCurrentStepIndex(plan.getTaskNo(), plan.getCurrentStepIndex());

        if (plan.hasNextStep()) {
            TaskStep nextStep = plan.getCurrentStep();
            log.info("投递下一步: {} #{}/{} → AGV队列({})",
                    nextStep.getStepType().name(), nextStep.getStepNo(),
                    plan.getTotalSteps(), nextStep.getStepType().getDesc());
            agvTaskQueue.submit(nextStep.getStepType(), nextStep);
        } else {
            log.info("========== 任务单完成: {} ==========", plan.getTaskNo());
            printPlanSummary(plan);
        }

        releaseAgv(step);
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

    private void failStep(TaskStep step, String reason) {
        log.error("步骤失败: {} (type={}, AGV={})", reason,
                step.getStepType().getDesc(), step.getAssignedAgvId());
        step.setStatus(StepStatus.FAILED);
        step.setFailReason(reason);
        taskPlanStore.onStepFailed(step);
        releaseAgv(step);
    }

    // ==================== GUI 重试 ====================

    public void retryFailedStep(TaskStep step) {
        if (step.getStatus() != StepStatus.FAILED) {
            log.warn("步骤 {} 不是 FAILED 状态({})，无法重试", step.getStepId(), step.getStatus());
            return;
        }

        // 生成新 stepId，更新 requestData 中的 batchNumber
        String oldStepId = step.getStepId();
        String newStepId = SnowflakeIdGenerator.nextStepId();
        String newRequestData = step.getRequestData().replace(
                "\"batchNumber\":\"" + oldStepId + "\"",
                "\"batchNumber\":\"" + newStepId + "\"");

        log.info("重试步骤: {} → {}, taskNo={}, stepNo=#{}", oldStepId, newStepId, step.getTaskNo(), step.getStepNo());

        step.setStepId(newStepId);
        step.setRequestData(newRequestData);
        step.setStatus(StepStatus.PENDING);
        step.setFailReason(null);
        step.setAgvCommandId(null);

        // 持久化：删除旧 DB 记录 + 插入新记录 + 更新计划状态为 CREATED
        taskPlanStore.replaceStepId(step, oldStepId);
        taskPlanStore.onStepResetToPending(step);

        agvTaskQueue.submit(step.getStepType(), step);
    }

    // ==================== RCS 取消 ====================

    public String cancelExecutingStep(String taskNo) {
        for (Map.Entry<String, TaskStep> entry : pendingSteps.entrySet()) {
            TaskStep step = entry.getValue();
            if (!taskNo.equals(step.getTaskNo())) {
                continue;
            }

            String batchNumber = entry.getKey();
            log.info("取消RCS执行中步骤: batchNumber={}, stepNo=#{}, type={}",
                    batchNumber, step.getStepNo(), step.getStepType().getDesc());

            if (agvDriver.isEnabled() && step.getAgvCommandId() != null) {
                boolean cancelResult;
                try {
                    cancelResult = agvDriver.cancelTask(batchNumber);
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
        log.debug("无RCS执行中步骤: taskNo={}", taskNo);
        return "no_step";
    }

    // ==================== 工具 ====================

    private void printPlanSummary(TaskPlan plan) {
        log.info("  任务单号: {}", plan.getTaskNo());
        log.info("  总步骤数: {}", plan.getTotalSteps());
        log.info("  各步骤状态:");
        for (TaskStep s : plan.getAllSteps()) {
            log.info("    #{} {}: {}", s.getStepNo(), s.getStepType().name(), s.getStatus().getDesc());
        }
    }
}
