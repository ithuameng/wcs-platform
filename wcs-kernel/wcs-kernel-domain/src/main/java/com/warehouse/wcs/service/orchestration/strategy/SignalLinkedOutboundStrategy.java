package com.warehouse.wcs.service.orchestration.strategy;

import cn.hutool.json.JSONUtil;
import com.warehouse.wcs.kernel.config.WcsKernelProperties;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.StrategyDecisionTrace;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.orchestration.OrchestrationContext;
import com.warehouse.wcs.service.orchestration.OrchestrationStrategy;
import com.warehouse.wcs.service.orchestration.StepBuilder;
import com.warehouse.wcs.service.orchestration.StrategyCapability;
import com.warehouse.wcs.service.orchestration.StrategyMetadata;
import com.warehouse.wcs.service.orchestration.StrategyTaskTypeLabel;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.spi.PositionPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 信号联动出库策略（3 步，覆盖 {@link StepKind} 全部种类）。
 *
 * <p>适用场景：出库口/产线侧由 PLC 控制，AGV 送到出库口后不能立即离开，
 * 必须等外部设备"到位/允许放行"信号，再回写确认指令完成闭环。</p>
 *
 * <p>步骤链（出库方向，源=STORAGE，目标=OUTBOUND_BUFFER）：</p>
 * <ol>
 *   <li>{@code VEHICLE_MOVE}（CARRY）：STORAGE(HAS_RACK_GOODS → FREE) → OUTBOUND_BUFFER(FREE → HAS_RACK_GOODS)</li>
 *   <li>{@code SIGNAL_WAIT}（在出库口原地等待）：等待 PLC 点位等于期望值
 *       （LEVEL 模式，当前值匹配即完成，重启安全；超时 SUSPEND 挂起待人工）</li>
 *   <li>{@code SIGNAL_WRITE}（在出库口原地写入）：写确认/放行指令（可选脉冲回零 + 写后回读校验）</li>
 * </ol>
 *
 * <p>两个非车辆步骤不产生位移、不占车辆，沿用链条当前点位（与
 * {@code MultiSegmentPlanBuilder} 的非车辆段语义一致）。</p>
 *
 * <p>PLC 点位通过 {@code wcs.signal-link.*} 配置项调整（见 {@link WcsKernelProperties.SignalLink}），
 * 信号等待/写入的详细参数契约见 {@code SignalWaitSpec} / {@code SignalWriteSpec}。</p>
 */
@StrategyMetadata(
        name = "SignalLinkedOutbound",
        displayName = "信号联动出库",
        description = "搬运AGV送到出库口后等待PLC信号(SIGNAL_WAIT)并回写放行指令(SIGNAL_WRITE)，"
                + "步骤链覆盖 VEHICLE_MOVE + SIGNAL_WAIT + SIGNAL_WRITE 全部步骤种类",
        group = "builtin"
)
@Component
public class SignalLinkedOutboundStrategy implements OrchestrationStrategy {
    @Autowired
    private StepBuilder stepBuilder = StepBuilder.defaults();


    private static final Logger log = LoggerFactory.getLogger(SignalLinkedOutboundStrategy.class);

    /** PLC 信号源设备编码（t_plc_device.device_code） */
    private String plcDevice;

    /** 信号等待点位：出库口到位/允许信号 */
    private String waitTag;

    /** 信号等待期望值 */
    private String waitExpect;

    /** 信号等待超时（ISO-8601 时长，SIGNAL_WAIT 强制必填） */
    private String waitTimeout;

    /** PLC 写入点位：确认/放行指令 */
    private String writeTag;

    /** PLC 写入值 */
    private String writeValue;

    /** PLC 写入脉冲回零时长（ms），>0 写入后延迟自动回写 "0" */
    private long writePulseMs;

    /** 信号联动参数统一来自 {@code wcs.signal-link.*}。 */
    @Autowired
    void applySignalLinkProperties(WcsKernelProperties properties) {
        WcsKernelProperties.SignalLink cfg = properties.getSignalLink();
        this.plcDevice = cfg.getDevice();
        this.waitTag = cfg.getWaitTag();
        this.waitExpect = cfg.getWaitExpect();
        this.waitTimeout = cfg.getWaitTimeout() != null ? cfg.getWaitTimeout().toString() : "PT1M";
        this.writeTag = cfg.getWriteTag();
        this.writeValue = cfg.getWriteValue();
        this.writePulseMs = cfg.getWritePulseMs();
    }

    @Override
    public StrategyCapability getCapability() {
        return new StrategyCapability("SignalLinkedOutbound", Set.of("CARRY"), false, 3, "OUTBOUND");
    }

    @Override
    public TaskPlan build(OrchestrationContext ctx) {
        // 策略仅支持出库方向：入库/补空架场景直接让位给策略链上的下一个策略
        if (!ctx.isOutboundFlow()) {
            ctx.addFailureReason("SignalLinkedOutbound",
                    "仅支持出库方向（当前方向=" + ctx.getTaskDirection() + "）");
            return null;
        }

        PositionPort ps = ctx.getPositionService();
        String taskNo = ctx.getTaskNo();
        String storageCode = ctx.getSourceCode();
        String outboundCode = ctx.getTargetCode();
        String storageAisle = ctx.getStorageAisleCode();
        StrategyDecisionTrace trace = ctx.getCurrentStrategyTrace();

        log.info("[信号联动出库] {} → {} (搬运→等信号→写放行，3 步)", storageCode, outboundCode);

        PositionState sourceExpect = ctx.getSourceExpectState();
        PositionState targetExpect = ctx.getTargetExpectState();

        TaskPlan plan = new TaskPlan(taskNo);
        plan.setTaskType(StrategyTaskTypeLabel.of(ctx.getTaskTypeLabel(), "(信号联动)", "出库"));
        plan.setFromCode(storageCode);
        plan.setToCode(outboundCode);

        // ---------- Step1 VEHICLE_MOVE：搬运AGV从存储位送到出库口 ----------
        String moveStepId = StepBuilder.generateStepId();
        plan.addStep(StepBuilder.buildStep(ps, moveStepId, taskNo, 1, StepType.CARRY,
                storageCode, outboundCode,
                sourceExpect, targetExpect,
                PositionState.FREE, PositionState.HAS_RACK_GOODS,
                stepBuilder.buildRequestData(moveStepId, StepType.CARRY,
                        storageCode, outboundCode),
                storageAisle));

        // ---------- Step2 SIGNAL_WAIT：在出库口原地等待外部到位/放行信号 ----------
        // 非车辆步骤：不占车辆（vehicleClass=null）、无状态变更（expect/after 全 null）、
        // 起终点相同（沿用链条当前点位），stepConfig 承载全部参数
        String waitStepId = StepBuilder.generateStepId();
        String waitConfig = JSONUtil.createObj()
                .set("device", plcDevice)
                .set("tag", waitTag)
                .set("expect", waitExpect)
                .set("mode", "LEVEL")          // 当前值匹配即完成，重启安全
                .set("fanout", false)          // 首次匹配即消费，防多任务重复放行
                .set("timeout", waitTimeout)   // 必填，超时 SUSPEND 挂起待人工
                .set("onTimeout", "SUSPEND")
                .toString();
        plan.addStep(new TaskStep(waitStepId, taskNo, 2, StepKind.SIGNAL_WAIT, null, waitConfig,
                outboundCode, outboundCode,
                null, null, null, null,
                null, null, null, null));

        // ---------- Step3 SIGNAL_WRITE：写确认/放行指令（脉冲回零 + 写后回读校验） ----------
        String writeStepId = StepBuilder.generateStepId();
        String writeConfig = JSONUtil.createObj()
                .set("device", plcDevice)
                .set("tag", writeTag)
                .set("value", writeValue)
                .set("pulseMs", writePulseMs)
                .set("verify", true)           // 写后回读校验，不一致整步失败可重试
                .toString();
        plan.addStep(new TaskStep(writeStepId, taskNo, 3, StepKind.SIGNAL_WRITE, null, writeConfig,
                outboundCode, outboundCode,
                null, null, null, null,
                null, null, null, null));

        // ---------- 追踪 ----------
        if (trace != null) {
            trace.setSearchScope("信号联动出库（源=" + storageCode + ", 出库口=" + outboundCode
                    + ", PLC=" + plcDevice + "）");
            List<StrategyDecisionTrace.StepSummary> steps = new ArrayList<>();
            steps.add(new StrategyDecisionTrace.StepSummary(1, "CARRY", storageCode, outboundCode,
                    StepBuilder.stateLabel(sourceExpect) + "→FREE",
                    StepBuilder.stateLabel(targetExpect) + "→HAS_RACK_GOODS"));
            steps.add(new StrategyDecisionTrace.StepSummary(2, "SIGNAL_WAIT", outboundCode, outboundCode,
                    waitTag + "=" + waitExpect, waitTimeout));
            steps.add(new StrategyDecisionTrace.StepSummary(3, "SIGNAL_WRITE", outboundCode, outboundCode,
                    writeTag + "=" + writeValue, "pulse=" + writePulseMs + "ms"));
            ctx.traceSuccess(steps);
        }

        return plan;
    }
}
