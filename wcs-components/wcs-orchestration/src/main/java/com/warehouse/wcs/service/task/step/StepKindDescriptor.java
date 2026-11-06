package com.warehouse.wcs.service.task.step;

/**
 * 步骤种类元信息——一种 {@link com.warehouse.wcs.model.StepKind} 的静态描述。
 *
 * <p>与 {@link StepRuntime}（动态执行语义）配对：Descriptor 回答"这个 kind 是什么、
 * 要不要车"，Runtime 回答"这个 kind 怎么跑"。实现类为 Spring {@code @Component}，
 * 启动时由 {@link StepKindRegistry} 自动收集。</p>
 */
public interface StepKindDescriptor {

    /** 对应 StepKind.name() */
    String kind();

    /** 展示名（日志/前端徽章） */
    String displayName();

    /** 是否占用车辆资源（决定 vehicleClass 是否必填、能否进入车辆队列） */
    boolean requiresVehicle();

    /**
     * 前端可用的运维操作声明（任务监控页按钮唯一事实源）。
     * 默认：取消/重试/强制完成（无取货——取货是车辆专属概念）。
     */
    default java.util.Set<StepOps> availableOps() {
        return StepOps.of(StepOps.CANCEL, StepOps.RETRY, StepOps.FORCE_COMPLETE);
    }
}
