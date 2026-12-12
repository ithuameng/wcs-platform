package com.warehouse.wcs.service.task.step.conveyor;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.kernel.port.ExceptionCommandPort;
import com.warehouse.wcs.service.orchestration.ConveyorMoveSpec;
import com.warehouse.wcs.service.task.step.StepContext;
import com.warehouse.wcs.service.task.step.StepRuntime;
import com.warehouse.wcs.service.task.step.signal.PlcSignalBridge;
import com.warehouse.wcs.service.task.step.signal.SignalWaitManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Set;

/**
 * 输送线搬运运行时（CONVEYOR_MOVE）——一个步骤内封装「下发启动指令 + 等待到位信号」，
 * 不占车辆。语义等价于 SIGNAL_WRITE（启动）+ SIGNAL_WAIT（到位）的组合，因此：
 * 启动写入复用 {@link PlcSignalBridge}，到位等待直接委托 {@link SignalWaitManager}
 * （超时挂起、重启恢复、事件+轮询双驱动、fanout 全部沿用信号等待的成熟实现，
 * 不重复实现一份等待引擎）。
 *
 * <p>执行语义：start 解析并校验 stepConfig → 写启动指令（支持脉冲）→ 委托 manager
 * 注册"到位等待"，到位即由 manager 回调 {@code gateway.complete} 完成本步骤。</p>
 *
 * <p>重启恢复（rehydrate）：本 kind 有副作用（启动写入），按 {@link StepRuntime} 约定
 * <b>不重放写入</b>——输送线一旦启动即由 PLC 侧独立执行到位动作，WCS 只需重建到位等待；
 * 若崩溃恰发生在写启动之前，则由到位等待超时（onTimeout 默认 SUSPEND）兜底转人工，
 * 符合"安全失败（只挂起不误判）"设计。</p>
 */
@Component
public class ConveyorMoveRuntime implements StepRuntime {

    private static final Logger log = LoggerFactory.getLogger(ConveyorMoveRuntime.class);

    private final ObjectProvider<PlcSignalBridge> bridgeProvider;
    private final SignalWaitManager signalWaitManager;
    private final ExceptionCommandPort exceptionService;

    public ConveyorMoveRuntime(ObjectProvider<PlcSignalBridge> bridgeProvider,
                               SignalWaitManager signalWaitManager,
                               ExceptionCommandPort exceptionService) {
        this.bridgeProvider = bridgeProvider;
        this.signalWaitManager = signalWaitManager;
        this.exceptionService = exceptionService;
    }

    @Override
    public Set<String> supportedKinds() {
        return Collections.singleton(StepKind.CONVEYOR_MOVE.name());
    }

    @Override
    public void start(StepContext ctx) {
        doStart(ctx, false);
    }

    @Override
    public void rehydrate(StepContext ctx) {
        log.info("CONVEYOR_MOVE rehydrate（不重放启动写入，仅重建到位等待）: stepId={}, taskNo={} #{}",
                ctx.step().getStepId(), ctx.step().getTaskNo(), ctx.step().getStepNo());
        doStart(ctx, true);
    }

    private void doStart(StepContext ctx, boolean recovering) {
        TaskStep step = ctx.step();

        ConveyorMoveSpec spec;
        try {
            spec = ctx.parseConfig(ConveyorMoveSpec.class);
        } catch (IllegalArgumentException e) {
            ctx.gateway().failStep(step, "CONVEYOR_MOVE stepConfig 解析失败: " + e.getMessage());
            return;
        }
        if (spec == null) {
            ctx.gateway().failStep(step, "CONVEYOR_MOVE stepConfig 缺失");
            return;
        }
        if (isBlank(spec.getDevice()) || isBlank(spec.getStartTag()) || isBlank(spec.getDoneTag())) {
            ctx.gateway().failStep(step, "CONVEYOR_MOVE stepConfig 缺少必填项 device/startTag/doneTag");
            return;
        }
        if (isBlank(spec.getTimeout())) {
            // 防永久等待：timeout 必填（对齐 SIGNAL_WAIT）
            ctx.gateway().failStep(step, "CONVEYOR_MOVE 必须配置 timeout（如 PT10M），onTimeout 默认 SUSPEND");
            return;
        }

        // 1) 下发启动指令（有副作用；恢复期不重放，见类注释）
        if (!recovering) {
            PlcSignalBridge bridge = bridgeProvider.getIfAvailable();
            if (bridge == null || !bridge.isAvailable()) {
                ctx.gateway().failStep(step, "PLC 功能未启用或桥接不可用，无法执行输送线搬运步骤");
                return;
            }
            try {
                bridge.writeSignal(spec.getDevice(), spec.getStartTag(),
                        spec.effectiveStartValue(), spec.getStartPulseMs());
            } catch (Exception e) {
                ctx.gateway().failStep(step, String.format(
                        "输送线启动写入失败: %s.%s ← %s, 原因=%s",
                        spec.getDevice(), spec.getStartTag(), spec.effectiveStartValue(), e.getMessage()));
                return;
            }
        }

        // 2) 委托信号等待管理器注册"到位等待"（超时/恢复/事件轮询/挂起全部复用）
        try {
            signalWaitManager.register(step, spec.toWaitSpec(), ctx.gateway(), recovering);
        } catch (IllegalStateException e) {
            ctx.gateway().failStep(step, "CONVEYOR_MOVE 到位等待注册失败: " + e.getMessage());
        } catch (Exception e) {
            ctx.gateway().failStep(step, "CONVEYOR_MOVE 到位等待注册异常: " + e.getMessage());
        }
    }

    @Override
    public boolean cancel(StepContext ctx) {
        signalWaitManager.unregister(ctx.step().getStepId());
        return true;
    }

    @Override
    public void forceComplete(StepContext ctx) {
        // 人工放行：移除到位等待（含挂起态）后直接完成；
        // 该步骤若因超时挂起落过 TIMEOUT 异常单，随放行自动关闭（对齐 SIGNAL_WAIT 口径）
        signalWaitManager.unregister(ctx.step().getStepId());
        log.warn("CONVEYOR_MOVE 人工放行: stepId={}, taskNo={} #{}", ctx.step().getStepId(),
                ctx.step().getTaskNo(), ctx.step().getStepNo());
        exceptionService.autoResolveByStep(ctx.step().getTaskNo(), ctx.step().getStepNo(),
                ctx.step().getStepId(), "人工放行自动关闭");
        ctx.gateway().complete(ctx.step());
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
