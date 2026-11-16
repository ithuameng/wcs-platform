package com.warehouse.wcs.service.exception;

import com.warehouse.wcs.entity.TaskExceptionEntity;
import com.warehouse.wcs.model.ExceptionType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 处置动作：就地落位（P2-2 内置实现）。
 *
 * <p>用于"货其实已经到位，只是回调丢了"的场景：确认目标位落货并收口，不再下发搬运。
 * 与 {@link RestoreResolveHandler} 的区别是——归位会把货搬回去，就地落位承认这次搬运已生效。</p>
 *
 * <p>属于人工确认动作，执行前应由操作员在现场确认货物物理位置。</p>
 */
@Component
public class LocalizeResolveHandler implements ExceptionResolveSpi {

    private static final Logger log = LoggerFactory.getLogger(LocalizeResolveHandler.class);

    private final TaskPlanStore taskPlanStore;

    private final StepExecutor stepExecutor;

    public LocalizeResolveHandler(TaskPlanStore taskPlanStore, StepExecutor stepExecutor) {
        this.taskPlanStore = taskPlanStore;
        this.stepExecutor = stepExecutor;
    }

    @Override
    public String action() {
        return "localize";
    }

    @Override
    public String actionDesc() {
        return "就地落位（确认货已在目标位）";
    }

    @Override
    public boolean support(ExceptionType type) {
        return true;
    }

    @Override
    public void resolve(TaskExceptionEntity exception, String params) {
        TaskStep step = ExceptionSteps.require(taskPlanStore, exception);
        String error = stepExecutor.localizeFailedStep(step);
        if (error != null) {
            throw new IllegalStateException(error);
        }
        log.warn("[处置] 就地落位完成: exceptionNo={}, taskNo={}, stepNo={}",
                exception.getExceptionNo(), exception.getTaskNo(), exception.getStepNo());
    }
}
