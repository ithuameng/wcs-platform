package com.warehouse.wcs.service.task.step;

import com.warehouse.wcs.model.TaskStep;
import org.slf4j.Logger;

/**
 * 步骤处理链节点——内部责任链接口。
 *
 * <p>不对外暴露 SPI，仅用于拆分 StepExecutor 的 732 行单体方法。
 * 5 个内置 Handler 硬编码注册顺序：Validate → Lock → Dispatch。
 * 异步回调（RCS 回调 → Pickup → Complete）保留在 StepExecutor 中处理。</p>
 */
public interface StepHandler {

    /**
     * 执行本步骤处理逻辑。
     *
     * @param step 当前任务步骤
     * @return true = 继续链中下一个 handler，false = 中断链
     */
    boolean execute(TaskStep step);

    /** Handler 名称，用于日志 */
    default String name() {
        return getClass().getSimpleName();
    }

    /**
     * 链中断时（handler 返回 false），视情况执行回滚。
     * 默认空实现，由需要回滚的 handler 覆盖（如 LockHandler 的 TO 位回滚 FROM 位）。
     */
    default void rollback(TaskStep step) {
    }

    default void logEnter(Logger log, TaskStep step) {
        log.info("--- {}", name());
    }

    default void logExit(Logger log, TaskStep step) {
        log.info("{} 通过 ✓", name());
    }
}
