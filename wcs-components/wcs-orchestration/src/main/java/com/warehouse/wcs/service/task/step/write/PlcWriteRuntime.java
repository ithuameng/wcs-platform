package com.warehouse.wcs.service.task.step.write;

import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.orchestration.PlcWriteSpec;
import com.warehouse.wcs.service.task.step.StepContext;
import com.warehouse.wcs.service.task.step.StepRuntime;
import com.warehouse.wcs.service.task.step.signal.PlcSignalBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Set;

/**
 * PLC 写入运行时——向 PLC 点位写入指令值，写成功即步骤完成，不占车辆。
 *
 * <p>执行语义：start 解析 stepConfig → 校验必填 → 经 {@link PlcSignalBridge} 写入
 * （支持脉冲回零）→ 可选回读校验 → 同步完成。写失败 / 校验失败走
 * {@code gateway.failStep}——任务按普通步骤失败处理（异常单 / 重试 / 补偿），
 * 指令类写入天然幂等，断点续做（重新写入同一值）是安全的。</p>
 *
 * <p>重启恢复（rehydrate）：EXECUTING 恢复时<b>不重放写入</b>——写入是同步动作，
 * 能留下 EXECUTING 状态说明写入已在崩溃前完成（只差落库收尾），直接补完成出口。
 * 与接口约定的"有副作用的 kind 应覆写 rehydrate"一致。</p>
 */
@Component
public class PlcWriteRuntime implements StepRuntime {

    private static final Logger log = LoggerFactory.getLogger(PlcWriteRuntime.class);

    private final ObjectProvider<PlcSignalBridge> bridgeProvider;

    public PlcWriteRuntime(ObjectProvider<PlcSignalBridge> bridgeProvider) {
        this.bridgeProvider = bridgeProvider;
    }

    @Override
    public Set<String> supportedKinds() {
        return Collections.singleton(StepKind.PLC_WRITE.name());
    }

    @Override
    public void start(StepContext ctx) {
        TaskStep step = ctx.step();

        PlcWriteSpec spec;
        try {
            spec = ctx.parseConfig(PlcWriteSpec.class);
        } catch (IllegalArgumentException e) {
            ctx.gateway().failStep(step, "PLC_WRITE stepConfig 解析失败: " + e.getMessage());
            return;
        }
        if (spec == null || isBlank(spec.getDevice()) || isBlank(spec.getTag()) || isBlank(spec.getValue())) {
            ctx.gateway().failStep(step, "PLC_WRITE stepConfig 缺少必填项 device/tag/value");
            return;
        }

        PlcSignalBridge bridge = bridgeProvider.getIfAvailable();
        if (bridge == null || !bridge.isAvailable()) {
            ctx.gateway().failStep(step, "PLC 功能未启用或桥接不可用，无法执行 PLC 写入步骤");
            return;
        }

        try {
            bridge.writeSignal(spec.getDevice(), spec.getTag(), spec.getValue(), spec.getPulseMs());
        } catch (Exception e) {
            ctx.gateway().failStep(step, String.format("PLC 写入失败: %s.%s ← %s, 原因=%s",
                    spec.getDevice(), spec.getTag(), spec.getValue(), e.getMessage()));
            return;
        }

        // 可选写后回读校验：writeVar 只代表报文发出，回读走点表工程值，
        // 与写入值按统一归一化比对
        if (spec.effectiveVerify()) {
            String readBack;
            try {
                readBack = bridge.readSignal(spec.getDevice(), spec.getTag());
            } catch (Exception e) {
                ctx.gateway().failStep(step, String.format("PLC 写后回读失败: %s.%s, 原因=%s",
                        spec.getDevice(), spec.getTag(), e.getMessage()));
                return;
            }
            if (readBack == null || !normalize(readBack).equals(normalize(spec.getValue()))) {
                ctx.gateway().failStep(step, String.format(
                        "PLC 写后校验不一致: %s.%s 期望=%s 实际=%s",
                        spec.getDevice(), spec.getTag(), spec.getValue(), readBack));
                return;
            }
        }

        log.info("PLC 写入步骤完成: stepId={}, taskNo={} #{}, device={}, tag={}, value={}, pulseMs={}, verify={}",
                step.getStepId(), step.getTaskNo(), step.getStepNo(),
                spec.getDevice(), spec.getTag(), spec.getValue(), spec.getPulseMs(), spec.effectiveVerify());
        ctx.gateway().complete(step);
    }

    @Override
    public void rehydrate(StepContext ctx) {
        // 有副作用 kind：不重放写入。EXECUTING 恢复说明写入已发出（同步动作只差收尾落库），
        // 直接补完成出口，避免重复触发指令（如二次放行）。
        TaskStep step = ctx.step();
        log.warn("PLC_WRITE 重启恢复（不重放写入，直接完成）: stepId={}, taskNo={} #{}",
                step.getStepId(), step.getTaskNo(), step.getStepNo());
        ctx.gateway().complete(step);
    }

    /**
     * 值归一化比对：布尔语义（true/false ↔ 1/0）与数值尾零归一，
     * 与信号等待（SignalWaitManager）的匹配口径一致。
     */
    private static String normalize(String s) {
        if (s == null) {
            return null;
        }
        String v = s.trim();
        if ("true".equalsIgnoreCase(v)) {
            return "1";
        }
        if ("false".equalsIgnoreCase(v)) {
            return "0";
        }
        try {
            return new BigDecimal(v).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            return v;
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
