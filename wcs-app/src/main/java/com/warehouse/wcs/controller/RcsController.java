package com.warehouse.wcs.controller;

import com.warehouse.wcs.dto.RcsPickPermissionDto;
import com.warehouse.wcs.dto.RcsPickPermissionResponse;
import com.warehouse.wcs.dto.RcsResultDto;
import com.warehouse.wcs.dto.RcsTaskReturnDto;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * RCS 回调接口
 * <p>
 * 接收真实 RCS 系统的任务状态回传与权限申请，通过 batchNumber 匹配到对应的 TaskStep，
 * 触发 StepExecutor 完成后续的锁释放和步骤推进。
 */
@RestController
public class RcsController {

    private static final Logger log = LoggerFactory.getLogger(RcsController.class);

    private final StepExecutor stepExecutor;
    private final TaskPlanStore taskPlanStore;
    private final PositionService positionService;

    public RcsController(StepExecutor stepExecutor, TaskPlanStore taskPlanStore,
                         PositionService positionService) {
        this.stepExecutor = stepExecutor;
        this.taskPlanStore = taskPlanStore;
        this.positionService = positionService;
    }

    /**
     * RCS 指令任务回传
     * <p>
     * RCS 在任务状态变更时回调此接口，batchNumber 对应下发时的 stepId。
     *
     * @param rcsResultDto batchNumber=流水号, status=订单状态(0-6)
     * @return 固定返回 code=0 表示接收成功
     */
    @PostMapping("/rcsTaskResultBack")
    public RcsTaskReturnDto rcsTaskResultBack(@RequestBody @Valid RcsResultDto rcsResultDto) {
        log.info("收到RCS回调: batchNumber={}, status={}", rcsResultDto.getBatchNumber(), rcsResultDto.getStatus());

        stepExecutor.handleRcsCallback(rcsResultDto.getBatchNumber(), rcsResultDto.getStatus(),
                rcsResultDto.getLoadCompleted());

        RcsTaskReturnDto result = new RcsTaskReturnDto();
        result.setCode(0);
        result.setMsg("success");
        return result;
    }

    /**
     * 取卸货权限申请
     * <p>
     * AGV 行驶至距取货点/卸货点一定距离后，RCS 调用此接口向 WCS 申请是否允许执行取/卸货动作。
     * WCS 根据步骤定义的期望状态（expectFromState / expectToState）与仓位有效状态进行比对：
     * <ul>
     *   <li>LOAD（取货）：比对 fromPosition 有效状态 == expectFromState</li>
     *   <li>UNLOAD（卸货）：比对 toPosition 有效状态 == expectToState</li>
     * </ul>
     * 有效状态规则（修复：编排预锁导致的死锁拒绝）：
     * <ul>
     *   <li>仓位未锁定 → 直接用当前 state 比对</li>
     *   <li>仓位被本任务锁定（编排阶段预锁，state=LOCKED）→ 用 preLockState（锁前业务状态）比对；
     *       否则任务持锁期间权限永远被拒，形成"等回调释放 → 回调等取卸货"的死锁</li>
     *   <li>仓位被其他任务锁定 → 直接拒绝</li>
     * </ul>
     * 一致则允许，不一致则拒绝，RCS 应持续轮询直至允许。
     * <p>
     * 仅执行中（EXECUTING）的步骤可被放行，防止已完成步骤被旧 batchNumber 重复放行。
     *
     * @param dto batchNumber=步骤ID, taskType=LOAD|UNLOAD
     * @return allowed=true/false，拒绝时附带 reason 和 positionCode
     */
    @PostMapping("/rcsLoadUnLoadPermission")
    public RcsPickPermissionResponse rcsLoadUnLoadPermission(@RequestBody @Valid RcsPickPermissionDto dto) {
        String batchNumber = dto.getBatchNumber();
        String taskType = dto.getTaskType();
        log.info("收到取卸货权限申请: batchNumber={}, taskType={}", batchNumber, taskType);

        // 1. 根据 batchNumber（stepId）查找步骤
        TaskStep step = taskPlanStore.findStepByStepId(batchNumber);
        if (step == null) {
            log.warn("取卸货权限申请失败: 未找到步骤 batchNumber={}", batchNumber);
            return RcsPickPermissionResponse.error(1, "未找到对应步骤: " + batchNumber);
        }

        // 1.1 仅执行中的步骤可放行（防已完成/已取消步骤被重复放行）
        if (step.getStatus() != StepStatus.EXECUTING) {
            String reason = String.format("步骤未在执行中: status=%s", step.getStatus());
            log.warn("取卸货权限申请拒绝: batchNumber={}, taskType={}, {}", batchNumber, taskType, reason);
            return RcsPickPermissionResponse.denied(step.getFromPosition(), reason);
        }

        // 2. 根据 taskType 确定要校验的仓位编码和期望状态
        String positionCode;
        PositionState expectedState;

        if ("LOAD".equals(taskType)) {
            positionCode = step.getFromPosition();
            expectedState = step.getExpectFromState();
        } else {
            // UNLOAD
            positionCode = step.getToPosition();
            expectedState = step.getExpectToState();
        }

        if (positionCode == null) {
            log.warn("取卸货权限申请失败: {} 仓位为空 batchNumber={}", taskType, batchNumber);
            return RcsPickPermissionResponse.error(2, taskType + " 仓位为空");
        }

        if (expectedState == null) {
            // 无期望状态约束（如存储区不校验），直接通过
            log.info("取卸货权限: {} 仓位={} 无期望状态约束，直接允许", taskType, positionCode);
            return RcsPickPermissionResponse.allowed(positionCode);
        }

        // 3. 查询仓位实际状态
        Position position = positionService.getPosition(positionCode);
        if (position == null) {
            log.warn("取卸货权限申请失败: 仓位不存在 code={}", positionCode);
            return RcsPickPermissionResponse.error(3, "仓位不存在: " + positionCode);
        }

        PositionState actualState = position.getState();

        // 4. 计算有效状态：本任务预锁的仓位用 preLockState 参与比对
        //    （编排阶段即 casLock 预锁源/目标位 → state=LOCKED，真实业务状态存于 preLockState）
        PositionState effectiveState = actualState;
        if (actualState == PositionState.LOCKED) {
            if (!step.getTaskNo().equals(position.getLockedByTask())) {
                String reason = String.format("仓位 %s 被其他任务锁定: lockedBy=%s",
                        positionCode, position.getLockedByTask());
                log.info("取卸货权限: 拒绝, batchNumber={}, taskType={}, {}", batchNumber, taskType, reason);
                return RcsPickPermissionResponse.denied(positionCode, reason);
            }
            PositionState preLockState = position.getPreLockState();
            if (preLockState == null) {
                // 异常态：本任务持锁但锁前状态缺失，拒绝并提示人工检查，不猜测放行
                String reason = String.format("仓位 %s 由本任务锁定但锁前状态未知，需人工检查", positionCode);
                log.warn("取卸货权限: 拒绝, batchNumber={}, taskType={}, {}", batchNumber, taskType, reason);
                return RcsPickPermissionResponse.denied(positionCode, reason);
            }
            effectiveState = preLockState;
        }

        // 5. 比对有效状态 vs 期望状态
        if (effectiveState == expectedState) {
            log.info("取卸货权限: 允许, batchNumber={}, taskType={}, position={}, 有效={}, 实际={}, 期望={}",
                    batchNumber, taskType, positionCode, effectiveState, actualState, expectedState);
            return RcsPickPermissionResponse.allowed(positionCode);
        } else {
            String reason = String.format("仓位 %s 期望状态=%s，实际状态=%s（有效状态=%s）",
                    positionCode, expectedState, actualState, effectiveState);
            log.info("取卸货权限: 拒绝, batchNumber={}, taskType={}, {}", batchNumber, taskType, reason);
            return RcsPickPermissionResponse.denied(positionCode, reason);
        }
    }
}
