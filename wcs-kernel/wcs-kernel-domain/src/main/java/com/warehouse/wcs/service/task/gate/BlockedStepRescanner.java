package com.warehouse.wcs.service.task.gate;

import com.warehouse.wcs.kernel.config.WcsKernelProperties;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskPlanStorePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 阻塞步骤重扫器（P4-2 的恢复半场）。
 *
 * <p>门禁把步骤打成 BLOCKED 后必须有人在条件恢复时把它推回去，否则任务就永远停在那里——
 * 这是"阻塞而不失败"这套设计的唯一代价，也是它必须配套的东西。</p>
 *
 * <p>只扫"就绪步骤"（串行为当前步骤；并行汇聚为各分支的头步），因为阻塞一定发生在下发前：
 * 步骤要么还没开始，要么早就推进过去了。</p>
 */
@Component
public class BlockedStepRescanner {

    private static final Logger log = LoggerFactory.getLogger(BlockedStepRescanner.class);

    private final TaskPlanStorePort taskPlanStore;
    private final StepExecutor stepExecutor;

    /** 重扫总开关，来自 {@code wcs.gate.rescan-enabled} */
    private final boolean enabled;

    public BlockedStepRescanner(TaskPlanStorePort taskPlanStore, StepExecutor stepExecutor,
                                WcsKernelProperties properties) {
        this.taskPlanStore = taskPlanStore;
        this.stepExecutor = stepExecutor;
        this.enabled = properties.getGate().isRescanEnabled();
    }

    @Scheduled(initialDelayString = "${wcs.gate.rescan-initial-delay-ms:60000}",
            fixedDelayString = "${wcs.gate.rescan-interval-ms:30000}")
    public void rescan() {
        if (!enabled) {
            return;
        }
        int resumed = 0;
        int stillBlocked = 0;
        for (TaskPlan plan : taskPlanStore.snapshotPlans()) {
            for (TaskStep step : plan.getReadySteps()) {
                if (!step.getStatus().isBlocked()) {
                    continue;
                }
                try {
                    if (stepExecutor.resumeBlockedStep(step)) {
                        resumed++;
                    } else {
                        stillBlocked++;
                    }
                } catch (Exception e) {
                    // 单个步骤放行异常不能影响整轮重扫，否则一个坏步骤会把所有阻塞任务焊死
                    log.error("[门禁] 重扫放行异常: task={}, stepNo=#{}",
                            step.getTaskNo(), step.getStepNo(), e);
                }
            }
        }
        if (resumed > 0) {
            log.info("[门禁] 重扫完成: 放行={}, 仍阻塞={}", resumed, stillBlocked);
        } else if (stillBlocked > 0) {
            log.debug("[门禁] 重扫完成: 仍阻塞={}", stillBlocked);
        }
    }
}
