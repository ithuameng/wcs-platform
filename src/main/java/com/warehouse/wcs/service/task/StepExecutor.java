package com.warehouse.wcs.service.task;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.config.RcsApiConfig;
import com.warehouse.wcs.model.*;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.utils.HttpClientUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 步骤执行器 - 核心算法（Spring Bean）
 *
 * 执行流程：Phase 1 前置校验 → Phase 2 CAS锁定 → Phase 3 下发AGV指令
 *           → Phase 4 等待回调 → Phase 5 回调处理
 *
 * Spring 启动后通过 @PostConstruct 向 AgvTaskQueue 注册回调。
 */
@Component
public class StepExecutor implements AgvTaskQueue.StepExecutorCallback {

    private static final Logger log = LoggerFactory.getLogger(StepExecutor.class);

    private final PositionService positionService;
    private final AgvTaskQueue agvTaskQueue;
    private final TaskPlanStore taskPlanStore;
    private final RcsApiConfig rcsApiConfig;

    /**
     * 等待 RCS 回调的步骤（key=stepId/batchNumber）
     * 线程安全：AGV 队列线程写入，RCS 回调线程读取并移除
     */
    private final Map<String, TaskStep> pendingSteps = new ConcurrentHashMap<>();
    private final Map<String, String> pendingAgvIds = new ConcurrentHashMap<>();

    /**
     * 标记FROM位已提前释放的步骤（key=stepId）。
     * AGV 取货完成回调后，FROM 位状态已更新，最终完成时跳过 FROM 释放。
     */
    private final Map<String, Boolean> fromReleasedSteps = new ConcurrentHashMap<>();

    public StepExecutor(PositionService positionService,
                        AgvTaskQueue agvTaskQueue,
                        TaskPlanStore taskPlanStore,
                        RcsApiConfig rcsApiConfig) {
        this.positionService = positionService;
        this.agvTaskQueue = agvTaskQueue;
        this.taskPlanStore = taskPlanStore;
        this.rcsApiConfig = rcsApiConfig;
    }

    /**
     * Spring 初始化后注册回调
     */
    @PostConstruct
    public void init() {
        this.agvTaskQueue.setExecutor(this);
    }

    // ==================== Phase 1-3: 同步执行 ====================

    @Override
    public void executeStep(TaskStep step) {
        log.info("==================================================");
        log.info("开始执行 {} (AGV={})", step, step.getAssignedAgvId());
        log.info("==================================================");

        // ====== 重启恢复路径：AGV 指令已下发，库位锁已保留，跳过前置校验和CAS锁定 ======
        boolean isResume = step.getStatus() == StepStatus.EXECUTING
                && step.getAgvCommandId() != null && !step.getAgvCommandId().isEmpty();

        if (isResume) {
            // 仅做最基础的存在性校验
            Position fromPos = positionService.getPosition(step.getFromPosition());
            Position toPos = positionService.getPosition(step.getToPosition());
            if (fromPos == null || toPos == null) {
                failStep(step,
                        "恢复失败: 位置不存在 from=" + step.getFromPosition() + ", to=" + step.getToPosition());
                return;
            }
            log.info("恢复模式: AGV指令已存在(cmdId={})，跳过Phase 1/2，直接注册等待RCS回调", step.getAgvCommandId());
            pendingSteps.put(step.getStepId(), step);
            pendingAgvIds.put(step.getStepId(), step.getAssignedAgvId());
            return;
        }

        // ====== Phase 1: 前置强校验 ======
        Position fromPos = positionService.getPosition(step.getFromPosition());
        Position toPos   = positionService.getPosition(step.getToPosition());

        // 1a. 位置存在性校验
        if (fromPos == null || toPos == null) {
            failStep(step,
                "位置不存在: from=" + step.getFromPosition() + ", to=" + step.getToPosition());
            return;
        }

        // 1b. 源位期望状态校验（含可重入感知）
        if (step.getExpectFromState() != null
                && fromPos.getState() != step.getExpectFromState()) {
            // 可重入：编排阶段预锁导致状态为 LOCKED，若由本任务锁定则放行
            if (!(fromPos.getState() == PositionState.LOCKED
                    && step.getTaskNo().equals(fromPos.getLockedByTask()))) {
                failStep(step, String.format(
                    "源位状态不匹配: 期望=%s, 实际=%s (位置=%s)",
                    step.getExpectFromState().getDesc(),
                    fromPos.getState().getDesc(),
                    step.getFromPosition()));
                return;
            }
            log.debug("源位可重入: {} 已被本任务预锁, token={}", step.getFromPosition(), step.getTaskNo());
        }

        // 1c. 目标位期望状态校验（含可重入感知）
        if (step.getExpectToState() != null
                && toPos.getState() != step.getExpectToState()) {
            // 可重入：编排阶段预锁导致状态为 LOCKED，若由本任务锁定则放行
            if (!(toPos.getState() == PositionState.LOCKED
                    && step.getTaskNo().equals(toPos.getLockedByTask()))) {
                failStep(step, String.format(
                    "目标位状态不匹配: 期望=%s, 实际=%s (位置=%s)",
                    step.getExpectToState().getDesc(),
                    toPos.getState().getDesc(),
                    step.getToPosition()));
                return;
            }
            log.debug("目标位可重入: {} 已被本任务预锁, token={}", step.getToPosition(), step.getTaskNo());
        }

        // 1d. 锁定竞争校验（仅拒绝不同任务的锁，允许本任务预锁）
        if (step.getExpectFromState() != null
                && fromPos.getLockedByTask() != null
                && !fromPos.getLockedByTask().equals(step.getTaskNo())) {
            failStep(step,
                "源位已被其他任务锁定: " + step.getFromPosition() + " lockedBy=" + fromPos.getLockedByTask());
            return;
        }
        if (step.getExpectToState() != null
                && toPos.getLockedByTask() != null
                && !toPos.getLockedByTask().equals(step.getTaskNo())) {
            failStep(step,
                "目标位已被其他任务锁定: " + step.getToPosition() + " lockedBy=" + toPos.getLockedByTask());
            return;
        }

        // 1e. zone-aware 状态合法性校验
        //     确保 afterFrom/afterTo 对所属区域合法（尤其防止 STORAGE 进入 HAS_RACK）
        if (!validateZoneStates(fromPos, toPos, step)) {
            failStep(step,
                "zone-aware 状态校验失败: " + step.getFromPosition() + "→" + step.getToPosition());
            return;
        }

        log.info("Phase 1 前置校验通过 ✓");

        // ====== Phase 2: CAS 原子锁定资源 ======
        // 设计说明：当 expectFrom/expectTo 为 null 时，表示该位置属于存储区
        // 存储区由 WMS 管理状态，WCS 不对其做 CAS 锁定，只做基本的 null 安全校验。
        // 反之为 入库缓存区/出库缓存区/接驳位，执行 CAS 锁定。
        String fromToken = step.lockToken(step.getFromPosition());
        String toToken   = step.lockToken(step.getToPosition());

        // 锁定源位
        PositionState expectFrom = step.getExpectFromState();
        if (expectFrom != null) {
            // 缓存区/接驳位：CAS 锁定，校验当前状态
            boolean fromLocked = positionService.lockPosition(
                step.getFromPosition(), expectFrom, fromToken);
            if (!fromLocked) {
                failStep(step,
                    "锁定源位失败: " + step.getFromPosition() + " (期望=" + expectFrom + ")");
                return;
            }
        }
        // else: 存储区，不锁定，由 WMS 管理

        // 锁定目标位
        PositionState expectTo = step.getExpectToState();
        if (expectTo != null) {
            // 缓存区/接驳位：CAS 锁定，校验当前状态
            boolean toLocked = positionService.lockPosition(
                step.getToPosition(), expectTo, toToken);
            if (!toLocked) {
                // 回滚：释放已锁定的源位
                if (expectFrom != null) {
                    log.warn("目标位锁定失败，回滚源位: {}", step.getFromPosition());
                    positionService.unlockPosition(step.getFromPosition(), expectFrom, fromToken);
                }
                failStep(step,
                    "锁定目标位失败: " + step.getToPosition() + " (期望=" + expectTo + ")");
                return;
            }
        }
        // else: 存储区，不锁定，由 WMS 管理

        log.info("Phase 2 CAS锁定成功 ✓");

        // ====== Phase 3: 下发 AGV 指令（真实 RCS） ======
        // 首次执行：构建指令并通过 HTTP 下发到真实 RCS
        step.setStatus(StepStatus.EXECUTING);
        String cmdId = step.getStepId();
        step.setAgvCommandId(cmdId);
        step.setAgvStatus(0);  // init，下发成功后状态为0

        taskPlanStore.onStepExecuting(step);  // 持久化：步骤→执行中

        // 通过 HTTP 下发任务到真实 RCS
        String requestData = step.getRequestData();
        if (requestData == null || requestData.isEmpty()) {
            failStep(step, "requestData为空，无法下发AGV指令");
            return;
        }

        // 多AGV模式：注入 robotId 到请求体
        String finalRequestData = injectRobotId(requestData, step.getAssignedAgvId());
        log.info("Phase 3 下发AGV指令到RCS: cmdId={}, agv={}, request={}", cmdId, step.getAssignedAgvId(), finalRequestData);

        boolean rcsEnabled = rcsApiConfig.getEnabled() != null && rcsApiConfig.getEnabled();
        if (rcsEnabled) {
            // ====== RCS 已启用：真实 HTTP 下发 ======
            try {
                String result = HttpClientUtils.sendPost(
                        rcsApiConfig.getIp(), rcsApiConfig.getPort(),
                        rcsApiConfig.getRcsAddOrderUrl(), finalRequestData, rcsApiConfig.getTimeOut());
                log.info("RCS响应: {}", result);
                step.setResponseData(result);
            } catch (Exception e) {
                failStep(step, "RCS下发失败: " + e.getMessage());
                return;
            }
        } else {
            // ====== RCS 未启用：跳过 HTTP 调用，默认下发成功 ======
            log.info("RCS未启用(enabled=false)，跳过HTTP下发，默认成功");
            step.setResponseData("{\"rcsEnabled\":false,\"result\":\"skipped\"}");
        }

        // 注册到待回调映射，等待 RCS 异步回调
        pendingSteps.put(step.getStepId(), step);
        pendingAgvIds.put(step.getStepId(), step.getAssignedAgvId());
    }

    // ==================== Phase 5: 回调处理 ====================

    /**
     * RCS 回调入口（由 RcsController 调用）
     *
     * @param batchNumber     RCS 回调的批次号（对应 stepId）
     * @param status          RCS 返回的任务状态: 0=init, 1=已分解, 2=已派发, 3=任务中, 4=已完成, 5=已取消, 6=异常
     * @param pickupCompleted AGV 是否已完成取货（仅 status=3 时有意义，可为 null）
     */
    public void handleRcsCallback(String batchNumber, Integer status, Integer pickupCompleted) {
        TaskStep step = pendingSteps.remove(batchNumber);
        String agvId = pendingAgvIds.remove(batchNumber);

        if (step == null) {
            log.warn("RCS回调未找到对应步骤: batchNumber={}, status={} (可能已被处理或超时)", batchNumber, status);
            return;
        }

        log.info("收到RCS回调: batchNumber={}, status={}, pickupCompleted={}, stepNo=#{}, agvId={}",
                batchNumber, status, pickupCompleted, step.getStepNo(), agvId);

        // 同步 RCS 返回的 AGV 状态
        step.setAgvStatus(status);

        if (status != null && status == 4) {
            // 任务完成前必须取货完成（若尚未完成，自动补做）
            if (!Boolean.TRUE.equals(fromReleasedSteps.get(batchNumber))) {
                log.info("status=4 但取货尚未完成，自动补做取货: {}", batchNumber);
                onPickupCompleted(step);
            }
            onAgvCompleted(step);
            fromReleasedSteps.remove(batchNumber);
        } else if (status != null && (status == 5 || status == 6)) {
            // 已取消 或 异常
            fromReleasedSteps.remove(batchNumber);
            failStep(step, "RCS回调异常状态: status=" + status);
        } else {
            // 中间状态（0/1/2/3），持久化 agvStatus 防止崩溃丢失
            taskPlanStore.onStepAgvStatusUpdate(step);
            if (pickupCompleted != null && pickupCompleted == 3) {
                onPickupCompleted(step);
            }
            // 继续等待后续回调
            log.info("RCS回调中间状态，继续等待: status={}, pickupCompleted={}", status, pickupCompleted);
            pendingSteps.put(batchNumber, step);
            pendingAgvIds.put(batchNumber, agvId);
        }
    }

    /**
     * 取货完成处理：AGV 已将货物从源位取走，提前释放 FROM 位。
     *
     * 在 AGV 搬运过程中，源仓位可以提前释放给后续任务使用，
     * 无需等待整个搬运任务完成（到达目标位）。
     */
    private void onPickupCompleted(TaskStep step) {
        if (Boolean.TRUE.equals(fromReleasedSteps.get(step.getStepId()))) {
            log.warn("FROM位已释放，跳过重复取货完成: {}", step.getStepId());
            return;
        }

        log.info("取货完成，提前释放FROM位: {} step={} #{}, from={} → {}",
                step.getStepId(), step.getStepNo(), step.getFromPosition(),
                step.getAfterFromState() != null ? step.getAfterFromState().getDesc() : "N/A");

        // 释放/更新 FROM 位（与 onAgvCompleted 中 FROM 处理逻辑一致）
        if (step.getAfterFromState() != null) {
            // 若 FROM 位货物被取走（不再是 HAS_RACK_GOODS），暂存托盘码并清除
            if (step.getAfterFromState() != PositionState.HAS_RACK_GOODS) {
                Position fromPos = positionService.getPosition(step.getFromPosition());
                if (fromPos != null && fromPos.getPalletCode() != null) {
                    step.setPalletCode(fromPos.getPalletCode());
                    positionService.setPalletCode(step.getFromPosition(), null);
                    taskPlanStore.persistStepPalletCode(step);  // 立即持久化，防止重启丢失
                    log.info("取货完成 暂存托盘码: {} → step, pallet={}", step.getFromPosition(), step.getPalletCode());
                }
            }

            if (step.getExpectFromState() != null) {
                if (isPositionNeededByLaterSteps(step, step.getFromPosition())) {
                    // 后续步骤还要使用 FROM 位，保留锁，仅更新 preLockState
                    String fromToken = step.lockToken(step.getFromPosition());
                    boolean ok = positionService.updatePreLockState(
                            step.getFromPosition(), step.getAfterFromState(), step.getTaskNo());
                    if (!ok) {
                        log.error("取货完成 FROM位保留锁失败: {}", step.getFromPosition());
                    } else {
                        log.info("取货完成 FROM位 {} 被后续步骤复用，保留任务锁 (preLockState→{})",
                                step.getFromPosition(), step.getAfterFromState().getDesc());
                    }
                } else {
                    String fromToken = step.lockToken(step.getFromPosition());
                    boolean ok = positionService.unlockPosition(
                            step.getFromPosition(), step.getAfterFromState(), fromToken);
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
    }

    /**
     * 查询步骤是否已完成取货（供 GUI 判断按钮可用性）
     */
    public boolean isPickupCompleted(String stepId) {
        return Boolean.TRUE.equals(fromReleasedSteps.get(stepId));
    }

    /**
     * 【手动模拟】模拟 AGV 取货完成：释放 FROM 位、暂存托盘码。
     * 用于测试/演示场景，跳过真实 RCS 回调。
     *
     * @param step 要模拟取货的步骤（必须处于 EXECUTING 状态）
     * @throws RuntimeException 若步骤状态不允许取货
     */
    public void forcePickupDone(TaskStep step) {
        if (step.getStatus() != StepStatus.EXECUTING) {
            throw new RuntimeException("步骤 " + step.getStepId() + " 状态为 " + step.getStatus()
                    + "，不是 EXECUTING，无法模拟取货完成。需先 retry_step 将步骤重置为 PENDING 并重新执行");
        }
        // 若步骤不在 pendingSteps 中（手动补做场景），也允许执行
        onPickupCompleted(step);
    }

    /**
     * 【手动模拟】模拟 AGV 搬运完成（RCS status=4）：释放 FROM+TO 位、标记步骤 DONE、触发下一步。
     * 使用与真实 RCS 回调完全一致的逻辑（onAgvCompleted）。
     *
     * @param step 要模拟完成的步骤（必须处于 EXECUTING 状态）
     * @throws RuntimeException 若步骤状态不允许完成
     */
    public void forceStepDone(TaskStep step) {
        if (step.getStatus() != StepStatus.EXECUTING) {
            throw new RuntimeException("步骤 " + step.getStepId() + " 状态为 " + step.getStatus()
                    + "，不是 EXECUTING，无法模拟完成。需先 retry_step 将步骤重置为 PENDING 并重新执行");
        }
        // 确保 AGV 已分配（模拟环境下可能未分配）
        if (step.getAssignedAgvId() == null || step.getAssignedAgvId().isEmpty()) {
            step.setAssignedAgvId("SIMULATED-AGV");
        }
        // 若尚未取货，自动先做取货完成
        if (!Boolean.TRUE.equals(fromReleasedSteps.get(step.getStepId()))) {
            onPickupCompleted(step);
        }
        onAgvCompleted(step);
    }

    /**
     * AGV 完成回调（RCS 任务完成后触发）
     * 按文档 §9.6 事务边界设计
     *
     * 补偿机制：若 FROM 解锁成功但 TO 解锁失败，尝试回锁 FROM 并记录告警，
     * 避免部分状态变更导致的数据不一致。
     */
    private void onAgvCompleted(TaskStep step) {
        log.info("AGV回调处理: {} 完成", step.getStepId());

        boolean fromAlreadyReleased = Boolean.TRUE.equals(fromReleasedSteps.get(step.getStepId()));

        // ====== 事务 BEGIN ======
        boolean fromOk = true;
        boolean toOk   = true;

        // 0. palletCode 转移：若 TO 位变为 HAS_RACK_GOODS，将 FROM 位的 palletCode 转移过去
        transferPalletCode(step);

        // 1. 释放/更新 FROM 位（若取货完成时已提前释放，跳过）
        if (!fromAlreadyReleased && step.getAfterFromState() != null) {
            if (step.getExpectFromState() != null) {
                if (isPositionNeededByLaterSteps(step, step.getFromPosition())) {
                    // 后续步骤还要使用 FROM 位，保留锁，仅更新 preLockState
                    String fromToken = step.lockToken(step.getFromPosition());
                    fromOk = positionService.updatePreLockState(
                            step.getFromPosition(), step.getAfterFromState(), step.getTaskNo());
                    if (!fromOk) {
                        log.error("FROM位保留锁失败（preLockState更新失败）: {}", step.getFromPosition());
                    } else {
                        log.info("FROM位 {} 被后续步骤复用，保留任务锁 (preLockState→{})",
                                step.getFromPosition(), step.getAfterFromState().getDesc());
                    }
                } else {
                    String fromToken = step.lockToken(step.getFromPosition());
                    fromOk = positionService.unlockPosition(
                        step.getFromPosition(), step.getAfterFromState(), fromToken);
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

        // 2. 释放/更新 TO 位（若后续步骤仍需本位置，保留锁不释放）
        if (step.getAfterToState() != null) {
            if (step.getExpectToState() != null) {
                if (isPositionNeededByLaterSteps(step, step.getToPosition())) {
                    // 后续步骤还要使用这个位置，保留锁，仅更新 preLockState
                    // 状态仍为 LOCKED，后续步骤执行时通过可重入机制放行
                    toOk = positionService.updatePreLockState(
                            step.getToPosition(), step.getAfterToState(), step.getTaskNo());
                    if (!toOk) {
                        log.error("TO位保留锁失败（preLockState更新失败）: {}", step.getToPosition());
                    } else {
                        log.info("TO位 {} 被后续步骤复用，保留任务锁 (preLockState→{})",
                                step.getToPosition(), step.getAfterToState().getDesc());
                    }
                } else {
                    String toToken = step.lockToken(step.getToPosition());
                    toOk = positionService.unlockPosition(
                        step.getToPosition(), step.getAfterToState(), toToken);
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
        //    注意：若 FROM 已在取货完成时提前释放，则无法回滚（可能已被其他任务占用），仅告警
        if (fromOk && !toOk && step.getExpectFromState() != null) {
            if (fromAlreadyReleased) {
                log.error("状态不一致: TO位解锁失败，但FROM已提前释放无法回滚！需人工干预: taskNo={} stepNo={}",
                        step.getTaskNo(), step.getStepNo());
            } else {
                String fromToken = step.lockToken(step.getFromPosition());
                boolean rolledBack = positionService.lockPosition(
                    step.getFromPosition(), step.getAfterFromState(), fromToken);
                log.error("状态不一致补偿: TO位解锁失败，已回锁FROM={} → LOCKED (rollback={})",
                        step.getFromPosition(), rolledBack);
                log.error("需人工干预: taskNo={} stepNo={}", step.getTaskNo(), step.getStepNo());
            }
        }

        // 4. 更新步骤状态为 DONE
        step.setStatus(StepStatus.DONE);
        taskPlanStore.onStepDone(step);  // 持久化：步骤→完成
        // ====== 事务 COMMIT ======

        log.info("事务提交完成，步骤 {} → DONE", step.getStepId());

        // ====== 事务外：投递下一步 ======
        onStepDone(step);
    }

    /**
     * AGV 取消回调（RCS 返回 status=5 已取消时触发）
     * 取消成功视为 DONE，不触发后续步骤执行。
     */
    // ==================== 步骤完成后的调度 ====================

    /**
     * 判断位置是否被本任务的后续步骤（尚未完成的）所使用。
     * 检查所有 stepNo 大于当前步骤的非 DONE 步骤中，该位置是否作为 FROM 或 TO 出现。
     * 只有 expectFrom/expectTo 非 null（即需要锁定）的位置才算"使用"。
     */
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

    /**
     * 步骤完成后，将下一步投递到对应 AGV 的任务队列
     * （按文档 §3.2 onStepDone 设计，异步不阻塞回调线程）
     */
    private void onStepDone(TaskStep step) {
        TaskPlan plan = taskPlanStore.getPlan(step.getTaskNo());
        if (plan == null) {
            log.error("找不到任务计划: {}", step.getTaskNo());
            agvTaskQueue.onAgvIdle(step.getAssignedAgvId());
            return;
        }

        // 基于已完成步骤号设置指针到下一步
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

        // 当前 AGV 空闲，尝试从队列取下一个任务
        agvTaskQueue.onAgvIdle(step.getAssignedAgvId());
    }

    // ==================== zone-aware 状态校验 ====================

    /**
     * 校验步骤的 afterFrom/afterTo 状态对其所属区域是否合法。
     *
     * 核心约束：STORAGE 区禁止进入 HAS_RACK（存储区永远不会有纯空架）。
     * BUFFER/DOCK 区允许全部 4 个状态。
     *
     * @return true=通过校验
     */
    private boolean validateZoneStates(Position fromPos, Position toPos, TaskStep step) {
        // 校验 afterFrom
        if (step.getAfterFromState() != null
                && !PositionState.isValidForZone(step.getAfterFromState(), fromPos.getZoneType())) {
            log.error("zone校验失败: FROM位 {}({}) 不允许 afterState={}",
                    step.getFromPosition(), fromPos.getZoneType().getCode(),
                    step.getAfterFromState().getDesc());
            return false;
        }

        // 校验 afterTo
        if (step.getAfterToState() != null
                && !PositionState.isValidForZone(step.getAfterToState(), toPos.getZoneType())) {
            log.error("zone校验失败: TO位 {}({}) 不允许 afterState={}",
                    step.getToPosition(), toPos.getZoneType().getCode(),
                    step.getAfterToState().getDesc());
            return false;
        }

        return true;
    }

    // ==================== palletCode 转移 ====================

    /**
     * 步骤完成时，若 TO 位变为 HAS_RACK_GOODS，则将 FROM 位的 palletCode 转移到 TO 位。
     *
     * 规则：CARRY 步骤搬运托盘时，托盘编码跟随货物从 fromPosition 转移到 toPosition。
     *       LATENT 步骤搬运空架时不涉及托盘。
     *
     * 优先使用 step 上暂存的 palletCode（取货完成时从 FROM 位提取），
     * 若 step 上无则从 FROM 位当前位置读取（取货未提前完成的场景）。
     */
    private void transferPalletCode(TaskStep step) {
        if (step.getAfterToState() != PositionState.HAS_RACK_GOODS) {
            return; // TO 位不需要托盘码
        }

        String palletCode = step.getPalletCode();
        if (palletCode == null) {
            // 取货未提前完成，从 FROM 位当前位置读取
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

    /**
     * 步骤失败处理。
     *
     * 职责：
     *   1. 标记步骤状态为 FAILED
     *   2. 释放 AGV，继续处理队列中的下一个任务
     *
     * 注意：Phase 2 中的锁回滚（FROM 锁成功但 TO 锁失败）已在 executeStep 中处理，
     *       此处无需重复回滚。
     */
    private void failStep(TaskStep step, String reason) {
        log.error("步骤失败: {} (AGV={})", reason, step.getAssignedAgvId());
        step.setStatus(StepStatus.FAILED);
        step.setFailReason(reason);
        taskPlanStore.onStepFailed(step);  // 持久化：步骤→失败

        // 注意：不释放仓位锁。
        // 失败步骤的锁保留，等待人工重试。

        // 释放 AGV，继续处理队列中的下一个任务
        agvTaskQueue.onAgvIdle(step.getAssignedAgvId());
    }

    /**
     * 重试失败的步骤（由 GUI 重试按钮触发）
     *
     * 场景：Phase 3 网络问题导致 RCS 下发失败，步骤变为 FAILED。
     * 此时库位仍处于 LOCKED 状态（Phase 2 CAS 锁定成功），
     * 重置为 PENDING 重新走 Phase 1-3 流程，利用可重入锁机制放行。
     */
    public void retryFailedStep(TaskStep step) {
        if (step.getStatus() != StepStatus.FAILED) {
            log.warn("步骤 {} 不是 FAILED 状态({})，无法重试", step.getStepId(), step.getStatus());
            return;
        }

        // 不再重新获取许可：失败时 failStep 未释放许可，许可仍由本任务持有。
        // 仓位锁也仍由本任务持有（Phase 2 CAS 锁定后未解锁），重试时利用可重入机制直接放行。

        log.info("重试步骤: {} #{}, taskNo={}", step.getStepId(), step.getStepNo(), step.getTaskNo());

        // 重置步骤状态
        step.setStatus(StepStatus.PENDING);
        step.setFailReason(null);
        step.setAgvCommandId(null);
        taskPlanStore.onStepResetToPending(step);  // 持久化：步骤→PENDING

        // 提交到 AGV 队列重新执行
        agvTaskQueue.submit(step.getStepType(), step);
    }

    /**
     * 取消指定任务在 RCS 中正在执行的步骤（供任务取消使用）。
     *
     * 流程：
     *   1. 从 pendingSteps 中查找属于该 taskNo 的 EXECUTING 步骤
     *   2. 向 RCS 发送取消 HTTP 请求
     *   3. RCS 接受 → 清理本地映射并标记步骤失败
     *   4. RCS 拒绝 → 不清理，上层拒绝整体取消
     *
     * @param taskNo 任务单号
     * @return "accepted"=RCS接受取消并已清理, "no_step"=无执行中步骤可直接取消, "rejected"=RCS拒绝取消
     */
    public String cancelExecutingStep(String taskNo) {
        for (java.util.Map.Entry<String, TaskStep> entry : pendingSteps.entrySet()) {
            TaskStep step = entry.getValue();
            if (!taskNo.equals(step.getTaskNo())) {
                continue;
            }

            String batchNumber = entry.getKey();
            log.info("取消RCS执行中步骤: batchNumber={}, stepNo=#{}, agvId={}",
                    batchNumber, step.getStepNo(), pendingAgvIds.get(batchNumber));

            // 向 RCS 发送取消请求
            if (rcsApiConfig.getEnabled() != null && rcsApiConfig.getEnabled()
                    && step.getAgvCommandId() != null) {
                String cancelResult;
                try {
                    String cancelBody = String.format("{\"batchNumber\":\"%s\"}", batchNumber);
                    cancelResult = HttpClientUtils.sendPost(
                            rcsApiConfig.getIp(), rcsApiConfig.getPort(),
                            rcsApiConfig.getRcsCancelOrderUrl(), cancelBody, rcsApiConfig.getTimeOut());
                    log.info("RCS取消响应: batchNumber={}, result={}", batchNumber, cancelResult);
                } catch (Exception e) {
                    log.error("RCS取消请求失败 batchNumber={}, 拒绝取消: {}", batchNumber, e.getMessage());
                    return "rejected";
                }

                // 仅当 RCS 明确返回 true 时才接受取消
                if (cancelResult == null || !cancelResult.trim().equalsIgnoreCase("true")) {
                    log.warn("RCS拒绝取消: batchNumber={}, response={}", batchNumber, cancelResult);
                    return "rejected";
                }
            } else {
                log.info("RCS未启用或无cmdId，跳过HTTP取消请求: batchNumber={}", batchNumber);
            }

            // RCS 已接受（或无需通知RCS），清理本地映射
            String agvId = pendingAgvIds.remove(batchNumber);
            pendingSteps.remove(batchNumber);
            fromReleasedSteps.remove(batchNumber);

            // 标记步骤失败
            step.setAgvStatus(5);  // RCS status 5 = 已取消
            step.setFailReason("任务已取消");
            step.setStatus(StepStatus.FAILED);
            taskPlanStore.onStepFailed(step);  // 持久化

            // 重置 AGV 忙闲标记，让队列中下一个任务可以被执行
            if (agvId != null) {
                agvTaskQueue.onAgvIdle(agvId);
            }

            log.info("RCS执行中步骤已取消: taskNo={}, batchNumber={}", taskNo, batchNumber);
            return "accepted";
        }
        log.debug("无RCS执行中步骤: taskNo={}", taskNo);
        return "no_step";
    }

    /**
     * 往已有请求 JSON 中注入 robotId（多 AGV 模式）。
     * 若 requestData 不是合法 JSON，则直接返回原文。
     */
    private String injectRobotId(String requestData, String agvId) {
        if (agvId == null || agvId.isEmpty()) return requestData;
        try {
            JSONObject obj = JSONUtil.parseObj(requestData);
            obj.set("robotId", agvId);
            return obj.toString();
        } catch (Exception e) {
            log.warn("injectRobotId 解析 requestData 失败，保持原文: {}", e.getMessage());
            return requestData;
        }
    }

    private void printPlanSummary(TaskPlan plan) {
        log.info("  任务单号: {}", plan.getTaskNo());
        log.info("  总步骤数: {}", plan.getTotalSteps());
        log.info("  各步骤状态:");
        for (TaskStep s : plan.getAllSteps()) {
            log.info("    #{} {}: {}", s.getStepNo(), s.getStepType().name(), s.getStatus().getDesc());
        }
    }
}
