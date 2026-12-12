package com.warehouse.wcs.service.exception;

import com.warehouse.wcs.kernel.model.ExceptionView;
import com.warehouse.wcs.model.CompensationTarget;
import com.warehouse.wcs.model.ExceptionType;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStorePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 处置动作：退回原货位（P2-2 内置实现）。
 *
 * <p>货在车上时下发反向搬运回失败步骤的 from 位，事务闭环，账实不变。
 * 这是补偿失败后最保守的收口方式。</p>
 *
 * <p>本动作只负责"下发"，补偿执行结果由补偿链路负责：补偿成功步骤转 COMPENSATED，
 * 补偿失败会另行落一张 {@link ExceptionType#COMPENSATION_FAIL} 异常单。</p>
 */
@Component
public class RestoreResolveHandler implements ExceptionResolveSpi {

    private static final Logger log = LoggerFactory.getLogger(RestoreResolveHandler.class);

    private final TaskPlanStorePort taskPlanStore;

    /** 延迟解析：见 LocalizeResolveHandler 同类说明（构造器循环导致 Boot 3 启动失败） */
    private final ObjectProvider<StepExecutor> stepExecutorProvider;

    public RestoreResolveHandler(TaskPlanStorePort taskPlanStore,
                                 ObjectProvider<StepExecutor> stepExecutorProvider) {
        this.taskPlanStore = taskPlanStore;
        this.stepExecutorProvider = stepExecutorProvider;
    }

    @Override
    public String action() {
        return "restore";
    }

    @Override
    public String actionDesc() {
        return "退回原货位";
    }

    @Override
    public boolean support(ExceptionType type) {
        return true;
    }

    /**
     * 按步骤类型过滤：退回原货位需要"车货在车上 + 反向搬运"，只对 VEHICLE_MOVE 有意义；
     * SIGNAL_WAIT / SIGNAL_WRITE 不占车不动货，无反向搬运可下发。
     * stepKind 为 null（步骤查不到）时同样不显示——执行也会因步骤不存在而失败。
     */
    @Override
    public boolean support(ExceptionType type, String stepKind) {
        return StepKind.VEHICLE_MOVE.name().equals(stepKind);
    }

    @Override
    public void resolve(ExceptionView exception, String params) {
        TaskStep step = ExceptionSteps.require(taskPlanStore, exception);
        String error = stepExecutorProvider.getObject().compensateFailedStep(step, CompensationTarget.ORIGIN);
        if (error != null) {
            throw new IllegalStateException(error);
        }
        log.warn("[处置] 退回原货位已下发: exceptionNo={}, taskNo={}, stepNo={}",
                exception.getExceptionNo(), exception.getTaskNo(), exception.getStepNo());
    }
}
