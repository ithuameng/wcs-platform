package com.warehouse.wcs.service.task.step.signal;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.kernel.port.ExceptionCommandPort;
import com.warehouse.wcs.service.orchestration.SignalWaitSpec;
import com.warehouse.wcs.service.task.step.StepContext;
import com.warehouse.wcs.service.task.step.StepOps;
import com.warehouse.wcs.service.task.step.StepRuntime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Set;

/**
 * 信号等待运行时——等待外部信号（PLC 点位等）满足期望值后完成，不占车辆（S3）。
 *
 * <p>执行语义：start 解析 stepConfig → 注册到 {@link SignalWaitManager}（注册时立即
 * 读一次当前值，信号已满足则同步完成）；实际完成由 manager 的事件/轮询双驱动回调
 * {@code gateway.complete}。NATURAL 幂等：rehydrate 与 start 同路径（重读当前值判断），
 * 重启不丢信号、不重复放行。</p>
 */
@Component
public class SignalWaitRuntime implements StepRuntime {

    private static final Logger log = LoggerFactory.getLogger(SignalWaitRuntime.class);

    private final SignalWaitManager signalWaitManager;
    private final ExceptionCommandPort exceptionService;

    public SignalWaitRuntime(SignalWaitManager signalWaitManager, ExceptionCommandPort exceptionService) {
        this.signalWaitManager = signalWaitManager;
        this.exceptionService = exceptionService;
    }

    @Override
    public Set<String> supportedKinds() {
        return Collections.singleton(StepKind.SIGNAL_WAIT.name());
    }

    @Override
    public void start(StepContext ctx) {
        doStart(ctx, false);
    }

    /**
     * 重启恢复：与 start 同路径（重新注册 + 重读当前值）——LEVEL NATURAL 幂等；
     * register 按步骤断重（同 stepId 覆盖同 key），队列恢复路径重复触发无副作用。
     * 恢复期 fanout 占用冲突不失败，改由 manager 挂起待人工（恢复顺序随机）。
     */
    @Override
    public void rehydrate(StepContext ctx) {
        log.info("SIGNAL_WAIT rehydrate: stepId={}, taskNo={} #{}", ctx.step().getStepId(),
                ctx.step().getTaskNo(), ctx.step().getStepNo());
        doStart(ctx, true);
    }

    private void doStart(StepContext ctx, boolean recovering) {
        TaskStep step = ctx.step();

        SignalWaitSpec spec;
        try {
            spec = ctx.parseConfig(SignalWaitSpec.class);
        } catch (IllegalArgumentException e) {
            ctx.gateway().failStep(step, "SIGNAL_WAIT stepConfig 解析失败: " + e.getMessage());
            return;
        }
        if (spec == null) {
            ctx.gateway().failStep(step, "SIGNAL_WAIT stepConfig 缺失");
            return;
        }
        // 多条件格式：校验每条 device/tag/expect；单条件格式：校验顶层（存量兼容）
        if (spec.getConditions() != null && !spec.getConditions().isEmpty()) {
            for (int i = 0; i < spec.getConditions().size(); i++) {
                SignalWaitSpec.Condition c = spec.getConditions().get(i);
                if (isBlank(c.getDevice()) || isBlank(c.getTag()) || isBlank(c.getExpect())) {
                    ctx.gateway().failStep(step, "SIGNAL_WAIT conditions[" + i + "] 缺少必填项 device/tag/expect");
                    return;
                }
            }
        } else if (isBlank(spec.getDevice()) || isBlank(spec.getTag()) || isBlank(spec.getExpect())) {
            ctx.gateway().failStep(step, "SIGNAL_WAIT stepConfig 缺少必填项 device/tag/expect");
            return;
        }
        if (isBlank(spec.getTimeout())) {
            // 防永久等待：timeout 必填（计划 7 节风险缓解）
            ctx.gateway().failStep(step, "SIGNAL_WAIT 必须配置 timeout（如 PT10M），onTimeout 默认 SUSPEND");
            return;
        }
        if (spec.getAck() != null && isBlank(spec.getAck().getWriteTag())) {
            ctx.gateway().failStep(step, "SIGNAL_WAIT ack 配置缺少 writeTag");
            return;
        }

        try {
            signalWaitManager.register(step, spec, ctx.gateway(), recovering);
        } catch (IllegalStateException e) {
            // fanout=false 信号被占用等注册期冲突（仅运行期；恢复期冲突由 manager 挂起处理）
            ctx.gateway().failStep(step, "SIGNAL_WAIT 注册失败: " + e.getMessage());
        } catch (Exception e) {
            ctx.gateway().failStep(step, "SIGNAL_WAIT 注册异常: " + e.getMessage());
        }
    }

    @Override
    public boolean cancel(StepContext ctx) {
        signalWaitManager.unregister(ctx.step().getStepId());
        return true;
    }

    @Override
    public void forceComplete(StepContext ctx) {
        // 人工放行：移除等待（含挂起态）后直接完成；
        // 该步骤若因超时挂起落过 TIMEOUT 异常单，随放行自动关闭（对齐补偿完成自动关单口径）
        signalWaitManager.unregister(ctx.step().getStepId());
        log.warn("SIGNAL_WAIT 人工放行: stepId={}, taskNo={} #{}", ctx.step().getStepId(),
                ctx.step().getTaskNo(), ctx.step().getStepNo());
        exceptionService.autoResolveByStep(ctx.step().getTaskNo(), ctx.step().getStepNo(),
                ctx.step().getStepId(), "人工放行自动关闭");
        ctx.gateway().complete(ctx.step());
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
