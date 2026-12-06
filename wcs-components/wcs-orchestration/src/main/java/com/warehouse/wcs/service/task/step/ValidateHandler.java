package com.warehouse.wcs.service.task.step;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Phase 1：前置强校验。
 *
 * <p>校验流程：</p>
 * <ol>
 *   <li>位置存在性校验 —— from/to 必须在库位表中存在</li>
 *   <li>源位期望状态校验 —— from 当前状态必须匹配 expectFromState（含可重入感知）</li>
 *   <li>目标位期望状态校验 —— to 当前状态必须匹配 expectToState（含可重入感知）</li>
 *   <li>锁定竞争校验 —— 拒绝不同任务的锁占用</li>
 *   <li>zone-aware 状态合法性校验 —— 防止 STORAGE 区进入非法状态</li>
 * </ol>
 *
 * <p>所有校验失败均调用 failStep → 返回 false 中断链。</p>
 */
@Component
public class ValidateHandler implements StepHandler {

    private static final Logger log = LoggerFactory.getLogger(ValidateHandler.class);

    private final PositionService positionService;
    private final TaskPlanStore taskPlanStore;

    public ValidateHandler(PositionService positionService, TaskPlanStore taskPlanStore) {
        this.positionService = positionService;
        this.taskPlanStore = taskPlanStore;
    }

    @Override
    public boolean execute(TaskStep step) {
        // 恢复路径跳过校验（已在 StepExecutor 中做前置处理）
        if (isResume(step)) {
            return true;
        }

        Position fromPos = positionService.getPosition(step.getFromPosition());
        Position toPos = positionService.getPosition(step.getToPosition());

        // 1. 位置存在性校验
        if (fromPos == null || toPos == null) {
            fail(step, "位置不存在: from=" + step.getFromPosition() + ", to=" + step.getToPosition());
            return false;
        }

        // 2. 源位期望状态校验（含可重入感知）
        if (step.getExpectFromState() != null && fromPos.getState() != step.getExpectFromState()) {
            if (!(fromPos.getState() == PositionState.LOCKED
                    && step.getTaskNo().equals(fromPos.getLockedByTask()))) {
                fail(step, String.format("源位状态不匹配: 期望=%s, 实际=%s (位置=%s)",
                        step.getExpectFromState().getDesc(), fromPos.getState().getDesc(), step.getFromPosition()));
                return false;
            }
            log.debug("源位可重入: {} 已被本任务预锁, token={}", step.getFromPosition(), step.getTaskNo());
        }

        // 3. 目标位期望状态校验（含可重入感知）
        if (step.getExpectToState() != null && toPos.getState() != step.getExpectToState()) {
            if (!(toPos.getState() == PositionState.LOCKED
                    && step.getTaskNo().equals(toPos.getLockedByTask()))) {
                fail(step, String.format("目标位状态不匹配: 期望=%s, 实际=%s (位置=%s)",
                        step.getExpectToState().getDesc(), toPos.getState().getDesc(), step.getToPosition()));
                return false;
            }
            log.debug("目标位可重入: {} 已被本任务预锁, token={}", step.getToPosition(), step.getTaskNo());
        }

        // 4. 锁定竞争校验
        if (step.getExpectFromState() != null && fromPos.getLockedByTask() != null
                && !fromPos.getLockedByTask().equals(step.getTaskNo())) {
            fail(step, "源位已被其他任务锁定: " + step.getFromPosition() + " lockedBy=" + fromPos.getLockedByTask());
            return false;
        }
        if (step.getExpectToState() != null && toPos.getLockedByTask() != null
                && !toPos.getLockedByTask().equals(step.getTaskNo())) {
            fail(step, "目标位已被其他任务锁定: " + step.getToPosition() + " lockedBy=" + toPos.getLockedByTask());
            return false;
        }

        // 5. zone-aware 状态合法性校验
        if (!validateZoneStates(fromPos, toPos, step)) {
            fail(step, "zone-aware 状态校验失败: " + step.getFromPosition() + "→" + step.getToPosition());
            return false;
        }

        log.info("Phase 1 前置校验通过 ✓");
        return true;
    }

    private boolean validateZoneStates(Position fromPos, Position toPos, TaskStep step) {
        // chainNo 只由 LIFO 链设置；普通产品路径保持 STORAGE 禁止 HAS_RACK 的原口径
        boolean allowLifoStorageRack = step.getChainNo() != null;
        if (step.getAfterFromState() != null
                && !PositionState.isValidForZone(
                        step.getAfterFromState(), fromPos.getZoneType(), allowLifoStorageRack)) {
            log.error("zone校验失败: FROM位 {}({}) 不允许 afterState={}",
                    step.getFromPosition(), fromPos.getZoneCode(), step.getAfterFromState().getDesc());
            return false;
        }
        if (step.getAfterToState() != null
                && !PositionState.isValidForZone(
                        step.getAfterToState(), toPos.getZoneType(), allowLifoStorageRack)) {
            log.error("zone校验失败: TO位 {}({}) 不允许 afterState={}",
                    step.getToPosition(), toPos.getZoneCode(), step.getAfterToState().getDesc());
            return false;
        }
        return true;
    }

    /** 恢复路径判定 */
    static boolean isResume(TaskStep step) {
        return step.getStatus().isExecuting()
                && step.getAgvCommandId() != null && !step.getAgvCommandId().isEmpty();
    }

    private void fail(TaskStep step, String reason) {
        log.error("步骤失败: {} (AGV={})", reason, step.getAssignedAgvId());
        step.setStatus(StepStatus.FAILED);
        step.setFailReason(reason);
        taskPlanStore.onStepFailed(step);
    }
}
