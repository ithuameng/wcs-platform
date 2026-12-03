package com.warehouse.wcs.service.task.step.runtimeguard;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.orchestration.RuntimeGuardSpec;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.orchestration.graph.GuardExpressionEngine;
import com.warehouse.wcs.service.orchestration.graph.GuardVars;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.service.task.step.StepContext;
import com.warehouse.wcs.service.task.step.StepRuntime;
import com.warehouse.wcs.service.task.step.signal.PlcSignalBridge;
import com.warehouse.wcs.service.task.step.signal.SignalValueNormalizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 运行期条件分支运行时（RUNTIME_GUARD）——任务执行到此处时按<b>实时上下文</b>求值条件，
 * 选中一条分支、把另一条分支上的步骤标记 SKIPPED，实现"检测 NG 走异常处置、
 * OK 继续主线"的运行期分流。与编排期 GUARD（策略 build 时求值、不满足就让位）互补。
 *
 * <p>求值与编排期守卫共用 {@link GuardExpressionEngine} 和 {@link GuardVars}，
 * 字段名/运算符完全一致；差异仅在变量取自任务实时上下文（源/目标位的当前状态、方向、
 * 是否指定目标位），而非编排时的期望状态。</p>
 *
 * <p><b>运行期信号变量</b>：条件可引用 {@code signals['设备码.tag']}，执行到该步时经
 * {@link PlcSignalBridge} 同步读取点位当前值（归一化后比较，{@code true} ≡ {@code 1}）。
 * 仅读取条件中实际引用的点位，PLC 未启用时该键取值为 null，由 onEvalError 兜底。
 * 需要"等信号到位再判分支"时，前一步配 SIGNAL_WAIT 等待触发信号（本步是快照判定，不等待）。</p>
 *
 * <p>跳过分支不做任何物理动作：步骤置 SKIPPED 并持久化，{@link TaskPlan#getReadySteps()}
 * 连续跨过 SKIPPED 段，外壳的完成推进链自然落到选中分支首步；无需改动执行器外壳。</p>
 */
@Component
public class RuntimeGuardRuntime implements StepRuntime {

    private static final Logger log = LoggerFactory.getLogger(RuntimeGuardRuntime.class);

    /** 条件中引用的信号键：{@code signals['设备码.tag']} */
    private static final Pattern SIGNAL_KEY = Pattern.compile("signals\\['([^']*)']");

    private final TaskPlanStore taskPlanStore;
    private final PositionService positionService;
    /** PLC 信号桥接：wcs.plc.enabled=false 时 Bean 不存在，信号变量降级为空映射 */
    private final ObjectProvider<PlcSignalBridge> signalBridgeProvider;

    public RuntimeGuardRuntime(TaskPlanStore taskPlanStore, PositionService positionService,
                               ObjectProvider<PlcSignalBridge> signalBridgeProvider) {
        this.taskPlanStore = taskPlanStore;
        this.positionService = positionService;
        this.signalBridgeProvider = signalBridgeProvider;
    }

    @Override
    public Set<String> supportedKinds() {
        return Collections.singleton(StepKind.RUNTIME_GUARD.name());
    }

    @Override
    public void start(StepContext ctx) {
        decideAndComplete(ctx);
    }

    /**
     * 人工强制完成 / 异常处置入口：运行期分支必须重新求值并跳过未选中分支，
     * 否则默认 forceComplete 会把两条互斥分支都当 PENDING 执行，造成重复动作。
     */
    @Override
    public void forceComplete(StepContext ctx) {
        log.warn("RUNTIME_GUARD 人工放行，按当前实时条件重新择一分支: stepId={}", ctx.step().getStepId());
        decideAndComplete(ctx);
    }

    private void decideAndComplete(StepContext ctx) {
        TaskStep step = ctx.step();
        RuntimeGuardSpec spec;
        try {
            spec = ctx.parseConfig(RuntimeGuardSpec.class);
        } catch (IllegalArgumentException e) {
            ctx.gateway().failStep(step, "RUNTIME_GUARD stepConfig 解析失败: " + e.getMessage());
            return;
        }
        if (spec == null || spec.getCondition() == null || spec.getTrueFirstStepNo() == null
                || spec.getFalseFirstStepNo() == null) {
            ctx.gateway().failStep(step, "RUNTIME_GUARD 缺少条件或分支入口配置");
            return;
        }

        TaskPlan plan = taskPlanStore.getPlan(step.getTaskNo());
        if (plan == null) {
            ctx.gateway().failStep(step, "RUNTIME_GUARD 找不到任务计划: " + step.getTaskNo());
            return;
        }

        boolean matched;
        try {
            matched = GuardExpressionEngine.evaluate(spec.getCondition(), buildVars(plan, step, spec));
        } catch (IllegalArgumentException e) {
            if (!spec.failAsFalse()) {
                ctx.gateway().failStep(step, "运行期分支条件求值失败: " + e.getMessage());
                return;
            }
            log.warn("运行期分支条件求值失败，按不满足分支继续: stepId={}, {}", step.getStepId(), e.getMessage());
            matched = false;
        }

        int selectedFirst = matched ? spec.getTrueFirstStepNo() : spec.getFalseFirstStepNo();
        // 精确跳过未选中分支：只跳该分支 [first,last]，绝不波及另一分支或汇聚后步骤
        int skippedFirst = matched ? spec.getFalseFirstStepNo() : spec.getTrueFirstStepNo();
        Integer skippedLast = matched ? spec.getFalseLastStepNo() : spec.getTrueLastStepNo();
        if (skippedLast == null) {
            skippedLast = spec.getJoinStepNo() != null ? spec.getJoinStepNo() - 1 : Integer.MAX_VALUE;
        }

        int skipped = plan.markSkipped(skippedFirst, skippedLast);
        for (TaskStep s : plan.getAllSteps()) {
            if (s.getStatus() != com.warehouse.wcs.model.StepStatus.SKIPPED) {
                continue;
            }
            if (s.getStepNo() >= skippedFirst && s.getStepNo() <= skippedLast) {
                taskPlanStore.onStepSkipped(s);
            }
        }

        log.info("运行期分支判定: stepId={}, 条件={}, 选中分支首步={}, 跳过 [{},{}] 共 {} 步",
                step.getStepId(), matched ? "满足" : "不满足", selectedFirst,
                skippedFirst, skippedLast, skipped);

        // 人工强制完成 / 重试由外壳统一处理；守卫本身无物理动作，直接走完成出口推进
        ctx.gateway().complete(step);
    }

    /** 由任务实时上下文装配守卫变量（字段语义与编排期 GuardVars 一致） */
    private GuardVars buildVars(TaskPlan plan, TaskStep step, RuntimeGuardSpec spec) {
        GuardVars.PosRef source = posRef(plan.getFromCode());
        GuardVars.PosRef target = posRef(plan.getToCode());
        String direction = directionOf(plan.getTaskType());
        boolean hasTarget = plan.getToCode() != null && !plan.getToCode().trim().isEmpty();
        return new GuardVars(direction, step.getStorageAisleCode(), plan.getTaskType(),
                hasTarget, source, target, readSignals(spec));
    }

    /**
     * 读取条件中引用的 PLC 信号快照：仅读取 {@code signals['设备码.tag']} 声明的点位，
     * 归一化后放入变量空间。桥接不可用 / 读取失败一律留空（键缺失 → SpEL 取 null → onEvalError 兜底）。
     */
    private Map<String, String> readSignals(RuntimeGuardSpec spec) {
        Set<String> keys = collectSignalKeys(spec.getCondition());
        if (keys.isEmpty()) {
            return Collections.emptyMap();
        }
        PlcSignalBridge bridge = signalBridgeProvider.getIfAvailable();
        if (bridge == null || !bridge.isAvailable()) {
            log.warn("运行期分支引用了 PLC 信号但 PLC 桥接不可用，信号按空处理: keys={}", keys);
            return Collections.emptyMap();
        }
        Map<String, String> signals = new LinkedHashMap<>();
        for (String key : keys) {
            int dot = key.indexOf('.');
            if (dot <= 0 || dot == key.length() - 1) {
                log.warn("运行期分支信号键格式应为「设备码.tag」，已跳过: {}", key);
                continue;
            }
            String device = key.substring(0, dot);
            String tag = key.substring(dot + 1);
            String raw = bridge.readSignal(device, tag);
            signals.put(key, SignalValueNormalizer.normalize(raw));
            log.debug("运行期分支读取信号: {} = {} (raw={})", key, signals.get(key), raw);
        }
        return signals;
    }

    /** 从条件 JSON 收集信号键：结构化 rows[].field 与自由表达式 expression 均支持 */
    private static Set<String> collectSignalKeys(JSONObject condition) {
        if (condition == null) {
            return Collections.emptySet();
        }
        Set<String> keys = new LinkedHashSet<>();
        JSONArray rows = condition.getJSONArray("rows");
        if (rows != null) {
            for (Object o : rows) {
                if (o instanceof JSONObject) {
                    collectFromText(((JSONObject) o).getStr("field"), keys);
                }
            }
        }
        collectFromText(condition.getStr("expression"), keys);
        return keys;
    }

    private static void collectFromText(String text, Set<String> out) {
        if (text == null) {
            return;
        }
        Matcher m = SIGNAL_KEY.matcher(text);
        while (m.find()) {
            String key = m.group(1).trim();
            if (!key.isEmpty()) {
                out.add(key);
            }
        }
    }

    private GuardVars.PosRef posRef(String code) {
        if (code == null || code.trim().isEmpty()) {
            return new GuardVars.PosRef(null, null, false, false);
        }
        Position p = positionService.getPosition(code);
        if (p == null) {
            return new GuardVars.PosRef(null, null, false, false);
        }
        String zone = p.getZoneType() != null ? p.getZoneType().name() : p.getZoneCode();
        PositionState state = p.getState();
        String stateName = state != null ? state.name() : null;
        return new GuardVars.PosRef(zone, stateName,
                state == PositionState.HAS_RACK_GOODS,
                "STORAGE".equals(zone));
    }

    /** 任务类型标签 → 方向码（与前端 CONDITION_FIELDS.direction 选项一致） */
    private static String directionOf(String taskType) {
        if (taskType == null) {
            return null;
        }
        if (taskType.contains("入库")) {
            return "INBOUND";
        }
        if (taskType.contains("出库")) {
            return "OUTBOUND";
        }
        if (taskType.contains("补货")) {
            return "REPLENISH";
        }
        if (taskType.contains("移库")) {
            return "MOVE";
        }
        return taskType;
    }
}
