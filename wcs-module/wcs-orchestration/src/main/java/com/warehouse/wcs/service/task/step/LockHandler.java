package com.warehouse.wcs.service.task.step;

import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Phase 2：CAS 原子锁定资源。
 *
 * <p>设计说明：</p>
 * <ul>
 *   <li>expectFrom/expectTo 为 null → 存储区，由 WMS 管理状态，WCS 不做 CAS 锁定</li>
 *   <li>expectFrom/expectTo 非 null → 缓存区/接驳区，执行 CAS 锁定</li>
 *   <li>目标位锁定失败时，自动回滚已锁定的源位（两阶段锁原子性）</li>
 * </ul>
 */
@Component
public class LockHandler implements StepHandler {

    private static final Logger log = LoggerFactory.getLogger(LockHandler.class);

    private final PositionService positionService;
    private final TaskPlanStore taskPlanStore;

    /** 是否已锁定源位（用于回滚判断） */
    private boolean fromLocked = false;

    public LockHandler(PositionService positionService, TaskPlanStore taskPlanStore) {
        this.positionService = positionService;
        this.taskPlanStore = taskPlanStore;
    }

    @Override
    public boolean execute(TaskStep step) {
        // 恢复路径：AGV 指令已下发，库位锁已保留，跳过
        if (ValidateHandler.isResume(step)) {
            return true;
        }

        fromLocked = false;
        String fromToken = step.lockToken(step.getFromPosition());
        String toToken = step.lockToken(step.getToPosition());

        // 锁定源位
        PositionState expectFrom = step.getExpectFromState();
        if (expectFrom != null) {
            boolean ok = positionService.lockPosition(step.getFromPosition(), expectFrom, fromToken);
            if (!ok) {
                fail(step, "锁定源位失败: " + step.getFromPosition() + " (期望=" + expectFrom + ")");
                return false;
            }
            fromLocked = true;
        }
        // else: 存储区不锁定

        // 锁定目标位
        PositionState expectTo = step.getExpectToState();
        if (expectTo != null) {
            boolean ok = positionService.lockPosition(step.getToPosition(), expectTo, toToken);
            if (!ok) {
                // 回滚：释放已锁定的源位
                if (fromLocked) {
                    log.warn("目标位锁定失败，回滚源位: {}", step.getFromPosition());
                    positionService.unlockPosition(step.getFromPosition(), expectFrom, fromToken);
                    fromLocked = false;
                }
                fail(step, "锁定目标位失败: " + step.getToPosition() + " (期望=" + expectTo + ")");
                return false;
            }
        }
        // else: 存储区不锁定

        log.info("Phase 2 CAS锁定成功 ✓");
        return true;
    }

    private void fail(TaskStep step, String reason) {
        log.error("步骤失败: {} (AGV={})", reason, step.getAssignedAgvId());
        step.setStatus(StepStatus.FAILED);
        step.setFailReason(reason);
        taskPlanStore.onStepFailed(step);
    }
}
