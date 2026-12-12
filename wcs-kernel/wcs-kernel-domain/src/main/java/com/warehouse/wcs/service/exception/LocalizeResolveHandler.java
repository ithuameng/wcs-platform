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

    private final TaskPlanStorePort taskPlanStore;

    /**
     * 延迟解析 StepExecutor：StepExecutor → CompensationService → ExceptionService(SPI 列表)
     * → 本 Handler → StepExecutor 构成构造器循环，直接注入会导致 Spring Boot 3 启动失败
     * （Boot 3 默认禁止循环引用，且构造器循环即便 allow-circular-references 也无法打破）。
     * 本 Handler 只在人工处置时用到 StepExecutor，改为运行时查找即可断开环。
     */
    private final ObjectProvider<StepExecutor> stepExecutorProvider;

    public LocalizeResolveHandler(TaskPlanStorePort taskPlanStore,
                                  ObjectProvider<StepExecutor> stepExecutorProvider) {
        this.taskPlanStore = taskPlanStore;
        this.stepExecutorProvider = stepExecutorProvider;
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

    /**
     * 按步骤类型过滤：就地落位是"承认定搬运已生效"的收口动作，
     * 只对占车搬货的 VEHICLE_MOVE 有意义；SIGNAL_WAIT / SIGNAL_WRITE 不占车不动货，
     * 目标位为空，执行只会报错或把库位货物状态改乱。
     * stepKind 为 null（步骤查不到）时同样不显示——执行也会因步骤不存在而失败。
     */
    @Override
    public boolean support(ExceptionType type, String stepKind) {
        return StepKind.VEHICLE_MOVE.name().equals(stepKind);
    }

    @Override
    public void resolve(ExceptionView exception, String params) {
        TaskStep step = ExceptionSteps.require(taskPlanStore, exception);
        String error = stepExecutorProvider.getObject().localizeFailedStep(step);
        if (error != null) {
            throw new IllegalStateException(error);
        }
        log.warn("[处置] 就地落位完成: exceptionNo={}, taskNo={}, stepNo={}",
                exception.getExceptionNo(), exception.getTaskNo(), exception.getStepNo());
    }
}
