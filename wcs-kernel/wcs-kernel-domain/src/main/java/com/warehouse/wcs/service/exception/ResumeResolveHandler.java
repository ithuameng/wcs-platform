package com.warehouse.wcs.service.exception;

import com.warehouse.wcs.kernel.model.ExceptionView;
import com.warehouse.wcs.model.ExceptionType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStorePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 处置动作：断点续做（P2-2 内置实现）。
 *
 * <p>把失败步骤重新下发一次，任务从该步骤继续推进。货物仍在车上，
 * 只适用于搬运未真正开始的失败（下发失败、设备离线、超时）。</p>
 *
 * <p>若续做再次失败，会由失败出口重新落一张异常单（stepId 已变更，不会与旧单冲突）。</p>
 */
@Component
public class ResumeResolveHandler implements ExceptionResolveSpi {

    private static final Logger log = LoggerFactory.getLogger(ResumeResolveHandler.class);

    private final TaskPlanStorePort taskPlanStore;

    /** 延迟解析：见 LocalizeResolveHandler 同类说明（构造器循环导致 Boot 3 启动失败） */
    private final ObjectProvider<StepExecutor> stepExecutorProvider;

    public ResumeResolveHandler(TaskPlanStorePort taskPlanStore,
                                ObjectProvider<StepExecutor> stepExecutorProvider) {
        this.taskPlanStore = taskPlanStore;
        this.stepExecutorProvider = stepExecutorProvider;
    }

    @Override
    public String action() {
        return "resume";
    }

    @Override
    public String actionDesc() {
        return "断点续做";
    }

    @Override
    public boolean support(ExceptionType type) {
        // 补偿类异常已发生货位变更，续做会二次搬运；人工介入类需要现场处理
        return type != ExceptionType.COMPENSATION_FAIL && type != ExceptionType.MANUAL;
    }

    /**
     * 按步骤类型过滤：断点续做对三种 kind 都适用（SIGNAL_WAIT 重新武装等待、
     * SIGNAL_WRITE 整组重写幂等、VEHICLE_MOVE 重新派车）；
     * stepKind 为 null（步骤查不到/历史残留单）时不显示——执行也会因步骤不存在而失败。
     */
    @Override
    public boolean support(ExceptionType type, String stepKind) {
        return stepKind != null && !stepKind.isEmpty() && support(type);
    }

    @Override
    public void resolve(ExceptionView exception, String params) {
        TaskStep step = ExceptionSteps.require(taskPlanStore, exception);
        if (!step.getStatus().canRetry()) {
            throw new IllegalStateException("步骤当前状态不可续做: " + step.getStatus().getDesc());
        }
        log.warn("[处置] 断点续做: exceptionNo={}, taskNo={}, stepNo={}",
                exception.getExceptionNo(), exception.getTaskNo(), exception.getStepNo());
        stepExecutorProvider.getObject().retryFailedStep(step);
    }
}
