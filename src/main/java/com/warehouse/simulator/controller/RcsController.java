package com.warehouse.simulator.controller;

import com.warehouse.simulator.dto.RcsPickPermissionDto;
import com.warehouse.simulator.dto.RcsPickPermissionResponse;
import com.warehouse.simulator.dto.RcsResultDto;
import com.warehouse.simulator.dto.RcsTaskReturnDto;
import com.warehouse.simulator.model.Position;
import com.warehouse.simulator.model.PositionState;
import com.warehouse.simulator.model.TaskStep;
import com.warehouse.simulator.service.position.PositionService;
import com.warehouse.simulator.service.task.StepExecutor;
import com.warehouse.simulator.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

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
                rcsResultDto.getPickupCompleted());

        RcsTaskReturnDto result = new RcsTaskReturnDto();
        result.setCode(0);
        result.setMsg("success");
        return result;
    }

    /**
     * 取卸货权限申请
     * <p>
     * AGV 行驶至距取货点/卸货点一定距离后，RCS 调用此接口向 WCS 申请是否允许执行取/卸货动作。
     * WCS 根据步骤定义的期望状态（expectFromState / expectToState）与仓位实际状态进行比对：
     * <ul>
     *   <li>PICK（取货）：比对 fromPosition 实际状态 == expectFromState</li>
     *   <li>PLACE（卸货）：比对 toPosition 实际状态 == expectToState</li>
     * </ul>
     * 一致则允许，不一致则拒绝，RCS 应持续轮询直至允许。
     *
     * @param dto batchNumber=步骤ID, taskType=PICK|PLACE
     * @return allowed=true/false，拒绝时附带 reason 和 positionCode
     */
    @PostMapping("/rcsPickPlacePermission")
    public RcsPickPermissionResponse rcsPickPlacePermission(@RequestBody @Valid RcsPickPermissionDto dto) {
        String batchNumber = dto.getBatchNumber();
        String taskType = dto.getTaskType();
        log.info("收到取卸货权限申请: batchNumber={}, taskType={}", batchNumber, taskType);

        // 1. 根据 batchNumber（stepId）查找步骤
        TaskStep step = taskPlanStore.findStepByStepId(batchNumber);
        if (step == null) {
            log.warn("取卸货权限申请失败: 未找到步骤 batchNumber={}", batchNumber);
            return RcsPickPermissionResponse.error(1, "未找到对应步骤: " + batchNumber);
        }

        // 2. 根据 taskType 确定要校验的仓位编码和期望状态
        String positionCode;
        PositionState expectedState;

        if ("PICK".equals(taskType)) {
            positionCode = step.getFromPosition();
            expectedState = step.getExpectFromState();
        } else {
            // PLACE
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

        // 4. 比对实际状态 vs 期望状态
        if (actualState == expectedState) {
            log.info("取卸货权限: 允许, batchNumber={}, taskType={}, position={}, 实际={}, 期望={}",
                    batchNumber, taskType, positionCode, actualState, expectedState);
            return RcsPickPermissionResponse.allowed(positionCode);
        } else {
            String reason = String.format("仓位 %s 期望状态=%s，实际状态=%s", positionCode, expectedState, actualState);
            log.info("取卸货权限: 拒绝, batchNumber={}, taskType={}, {}", batchNumber, taskType, reason);
            return RcsPickPermissionResponse.denied(positionCode, reason);
        }
    }
}
