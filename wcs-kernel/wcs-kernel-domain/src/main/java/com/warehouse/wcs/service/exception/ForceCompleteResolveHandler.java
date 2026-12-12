package com.warehouse.wcs.service.exception;

import com.warehouse.wcs.kernel.model.ExceptionView;
import com.warehouse.wcs.model.ExceptionType;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStorePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 处置动作：人工放行（确认非车辆步骤已完成 / 跳过等待）。
 *
 * <p>非车辆步骤（信号等待/写入、输送线搬运、设备搬运、运行期分支）不占车、不动货，
 * 失败多为"信号没来 / 回调丢了 / 条件求值失败"：重新下发未必安全
 * （如输送线已启动、设备已执行），此时由操作员目视确认后人工放行、直接推进是正确收口。</p>
 *
 * <p>车辆步骤不走本动作：其取货/落位/托盘状态需要专门分流，请用
 * {@link LocalizeResolveHandler}（确认货已到位）或 {@link RestoreResolveHandler}（退回原货位）。</p>
 *
 * <p>复用 {@link StepExecutor#forceCompleteKindStep}：它会调用各 kind 的
 * {@code StepRuntime.forceComplete} 做专属清理（如 SIGNAL_WAIT 注销等待注册、
 * CONVEYOR_MOVE 关闭异常单）后走统一完成出口。</p>
 */
@Component
public class ForceCompleteResolveHandler implements ExceptionResolveSpi {

    private static final Logger log = LoggerFactory.getLogger(ForceCompleteResolveHandler.class);

    /** 支持人工放行的非车辆步骤种类（与 StepKindDescriptor.requiresVehicle()==false 对齐） */
    private static final Set<String> SUPPORTED_KINDS = new HashSet<>(Arrays.asList(
            StepKind.SIGNAL_WAIT.name(),
            StepKind.SIGNAL_WRITE.name(),
            StepKind.CONVEYOR_MOVE.name(),
            StepKind.DEVICE_MOVE.name(),
            StepKind.RUNTIME_GUARD.name()));

    private final TaskPlanStorePort taskPlanStore;
    private final ObjectProvider<StepExecutor> stepExecutorProvider;

    public ForceCompleteResolveHandler(TaskPlanStorePort taskPlanStore,
                                       ObjectProvider<StepExecutor> stepExecutorProvider) {
        this.taskPlanStore = taskPlanStore;
        this.stepExecutorProvider = stepExecutorProvider;
    }

    @Override
    public String action() {
        return "force_complete";
    }

    @Override
    public String actionDesc() {
        return "人工放行（确认已完成）";
    }

    @Override
    public boolean support(ExceptionType type) {
        // 所有异常类型均允许人工放行：包括 MANUAL（人工介入类）与 TIMEOUT（挂起类），
        // 这正是人工兜底通道；只有补偿失败应由专门的搬运营救处理，这里也允许现场确认收口。
        return true;
    }

    @Override
    public boolean support(ExceptionType type, String stepKind) {
        return stepKind != null && SUPPORTED_KINDS.contains(stepKind);
    }

    @Override
    public void resolve(ExceptionView exception, String params) {
        TaskStep step = ExceptionSteps.require(taskPlanStore, exception);
        boolean accepted = stepExecutorProvider.getObject().forceCompleteKindStep(step);
        if (!accepted) {
            throw new IllegalStateException("步骤当前状态不接受人工放行: " + step.getStatus().getDesc());
        }
        log.warn("[处置] 人工放行完成: exceptionNo={}, taskNo={}, stepNo={}, kind={}",
                exception.getExceptionNo(), exception.getTaskNo(), exception.getStepNo(), step.getKind());
    }
}
