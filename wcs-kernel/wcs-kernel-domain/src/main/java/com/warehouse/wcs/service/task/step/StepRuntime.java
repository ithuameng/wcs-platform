package com.warehouse.wcs.service.task.step;

import java.util.Set;

/**
 * 步骤运行时插件——一种 {@link com.warehouse.wcs.model.StepKind} 的执行语义实现。
 *
 * <p>实现类为 Spring {@code @Component}，启动时由 {@link StepKindRegistry} 自动收集；
 * 新增步骤种类 = 新增一个实现类（+ StepKind 枚举值），执行器外壳零改动。</p>
 *
 * <p>S2 约定（职责边界）：</p>
 * <ul>
 *   <li>runtime 负责：步骤的启动执行（含恢复识别）、等待自身外部事件的注册；</li>
 *   <li>外壳集中负责：RCS 异步回调路由、取消（cancelExecutingStep）、重试、
 *       人工强制完成、失败补偿、步骤推进（advance/下一步投递）——
 *       这些路径对"等待外部回调"类 kind 天然通用；</li>
 *   <li>{@link #cancel(StepContext)} 预留给需要自定义清理逻辑的 kind，
 *       默认无条件接受取消。</li>
 * </ul>
 */
public interface StepRuntime {

    /** 本 runtime 处理的步骤种类集合（StepKind.name()） */
    Set<String> supportedKinds();

    /**
     * 开始执行（队列投递入口）。
     * 恢复性步骤（如已带 AGV 指令的 EXECUTING 步骤）由实现内部识别并跳过重复下发，
     * 与老路径 isResume 分支语义一致。
     */
    void start(StepContext ctx);

    /**
     * 重启恢复：status=EXECUTING 的步骤重新接管。
     * 必须幂等——允许与队列恢复路径（TaskPlanStorePort.resumeExecution → 队列 → start）重复触发。
     * 默认委托 start（对"重读当前状态判断"类 kind 天然幂等）；
     * 有副作用的 kind（如写 PLC）应覆写为"只重建等待、不重放副作用"。
     */
    default void rehydrate(StepContext ctx) {
        start(ctx);
    }

    /**
     * 取消执行中步骤的自定义清理；返回 false 表示拒绝取消。
     * 默认无条件接受（取消的通用路径仍由外壳集中处理）。
     */
    default boolean cancel(StepContext ctx) {
        return true;
    }

    /**
     * 人工强制完成 / 人工放行（EXECUTING 挂起恢复、FAILED 兜底）。
     * 默认直接走完成出口（非车辆类 kind 的位置字段为 null，推进链自然跳过位置操作）；
     * 有清理需求的 kind（如信号等待移除注册）应覆写。
     */
    default void forceComplete(StepContext ctx) {
        ctx.gateway().complete(ctx.step());
    }
}
