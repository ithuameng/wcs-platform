package com.warehouse.wcs.service.task.step.signal;

import com.warehouse.wcs.entity.TaskStepRuntimeEntity;
import com.warehouse.wcs.model.ExceptionType;
import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.exception.ExceptionService;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.service.task.TaskStepRuntimeStore;
import com.warehouse.wcs.service.task.step.StepCompletionGateway;
import com.warehouse.wcs.service.orchestration.SignalWaitSpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 信号等待管理器——SIGNAL_WAIT 步骤的等待注册表，事件驱动 + 秒级轮询双驱动。
 *
 * <p><b>驱动一（事件）</b>：桥接适配器把 PLC 变量变更事件推给 {@link #onSignal}，
 * 实时匹配；<b>驱动二（轮询）</b>：{@link #sweep()} 每秒兜底重读信号当前值 +
 * 检查超时——事件丢失、重启 reconcile、设备瞬时断连都由轮询兜住。</p>
 *
 * <p><b>LEVEL 模式 NATURAL 幂等</b>：register / onSignal / sweep 三条路径统一为
 * "读当前值判断"，重启不丢信号；EDGE 模式依赖 {@code lastValue} 内存游标，
 * 重启后从当前值重新起算（计划 4.4：EDGE 需持久化游标，当前版本重启期间
 * 重启前未跳变的信号由 LEVEL 兜底重读，已跳变且回落的信号会漏——SUSPEND 超时兜底）。</p>
 *
 * <p>fanout=false 时信号首次匹配即消费（防止满盘信号同时放行多个任务）；
 * fanout=true 时信号共享，所有等待该信号的步骤同时完成。</p>
 */
@Component
public class SignalWaitManager {

    private static final Logger log = LoggerFactory.getLogger(SignalWaitManager.class);

    private final ObjectProvider<PlcSignalBridge> bridgeProvider;
    private final TaskPlanStore taskPlanStore;
    private final ExceptionService exceptionService;
    /** 步骤运行态：SIGNAL_WAIT deadline 持久化，重启恢复沿用原超时点 */
    private final TaskStepRuntimeStore runtimeStore;

    /** stepId → 等待项 */
    private final Map<String, Waiter> waiters = new ConcurrentHashMap<>();

    public SignalWaitManager(ObjectProvider<PlcSignalBridge> bridgeProvider, TaskPlanStore taskPlanStore,
                             ExceptionService exceptionService, TaskStepRuntimeStore runtimeStore) {
        this.bridgeProvider = bridgeProvider;
        this.taskPlanStore = taskPlanStore;
        this.exceptionService = exceptionService;
        this.runtimeStore = runtimeStore;
    }

    /** 等待项 */
    static final class Waiter {
        final TaskStep step;
        final SignalWaitSpec spec;
        final StepCompletionGateway gateway;
        final long deadline;                    // 0 = 无超时
        final List<CondState> conditions;       // 生效条件运行态（≥1，单条件为长度 1）

        /**
         * 条件运行态：期望值/匹配模式注册时定死；满足状态动态维护。
         * LEVEL：satisfied=当前值匹配（动态，值回落取消）；EDGE：satisfied=捕获过匹配跳变（粘性）。
         */
        static final class CondState {
            final SignalWaitSpec.Condition cond;
            final String effectiveMode;
            volatile String lastValue;          // EDGE 游标（内存级）
            volatile boolean satisfied;

            CondState(SignalWaitSpec.Condition cond, String effectiveMode) {
                this.cond = cond;
                this.effectiveMode = effectiveMode;
            }
        }

        Waiter(TaskStep step, SignalWaitSpec spec, StepCompletionGateway gateway, long deadline) {
            this.step = step;
            this.spec = spec;
            this.gateway = gateway;
            this.deadline = deadline;
            List<CondState> list = new ArrayList<>();
            for (SignalWaitSpec.Condition c : spec.effectiveConditions()) {
                String mode = c.getMode() != null && !c.getMode().isEmpty()
                        ? ("EDGE".equalsIgnoreCase(c.getMode()) ? "EDGE" : "LEVEL")
                        : spec.effectiveMode();
                list.add(new CondState(c, mode));
            }
            this.conditions = list;
        }

        /** 本 waiter 监听的全部信号 key */
        java.util.Set<String> keys() {
            java.util.Set<String> set = new java.util.HashSet<>();
            for (CondState c : conditions) {
                set.add(signalKey(c.cond.getDevice(), c.cond.getTag()));
            }
            return set;
        }
    }

    // ==================== 注册 / 注销（runtime 调用） ====================

    /**
     * 注册等待。注册后立即读一次每个条件的当前值（LEVEL 立即判定，重启 reconcile 同路径；
     * 多条件 ALL 组注册即全部满足会同步完成）。多条件注册瞬间同时监听全部信号——
     * EDGE 跳变乱序安全（谁先到都接得住）。
     *
     * @throws IllegalStateException fanout=false 且某条件信号已被其他任务占用
     */
    public void register(TaskStep step, SignalWaitSpec spec, StepCompletionGateway gateway) {
        register(step, spec, gateway, false);
    }

    /**
     * 注册等待（带恢复语义）。
     *
     * @param recovering true=重启恢复路径（rehydrate）：fanout 冲突不抛出、不打 FAILED，
     *                   改为步骤挂起待人工——恢复顺序取决于 planMap 迭代序，输赢随机，
     *                   恢复期把 EXECUTING 步骤打成 FAILED 属于无谓失败，交人工裁决
     */
    public void register(TaskStep step, SignalWaitSpec spec, StepCompletionGateway gateway, boolean recovering) {
        long deadline = 0;
        // 恢复路径沿用持久化的绝对 deadline（重启不重新计时）；首次注册计算后落库
        TaskStepRuntimeEntity runtime = recovering ? runtimeStore.get(step.getStepId()) : null;
        if (recovering && runtime != null && runtime.getWaitDeadline() != null) {
            deadline = runtime.getWaitDeadline();
        } else if (spec.getTimeout() != null && !spec.getTimeout().isEmpty()) {
            deadline = System.currentTimeMillis() + Duration.parse(spec.getTimeout()).toMillis();
            runtimeStore.update(step.getStepId(), deadline, null, null);
        }
        Waiter waiter = new Waiter(step, spec, gateway, deadline);
        // fanout 占用检查：新 waiter 的每个条件 key 不得与现有 waiter 冲突（同步骤除外——
        // start/队列恢复双路径重复触发时按同 stepId 覆盖，自幂等）
        if (!spec.effectiveFanout()) {
            for (Waiter w : waiters.values()) {
                if (step.getStepId() != null && step.getStepId().equals(w.step.getStepId())) {
                    continue;
                }
                for (String key : waiter.keys()) {
                    if (w.keys().contains(key)) {
                        if (recovering) {
                            suspendOnRehydrateConflict(step, key, w.step.getTaskNo());
                            return;
                        }
                        throw new IllegalStateException("信号已被任务占用(fanout=false): key=" + key
                                + ", 占用任务=" + w.step.getTaskNo());
                    }
                }
            }
        }
        waiters.put(step.getStepId(), waiter);
        log.info("信号等待注册: stepId={}, taskNo={} #{}, conditions={}, logic={}, fanout={}, timeout={}, onTimeout={}",
                step.getStepId(), step.getTaskNo(), step.getStepNo(),
                describeConditions(waiter), spec.effectiveLogic(), spec.effectiveFanout(),
                spec.getTimeout(), spec.effectiveOnTimeout());

        // 立即读一次每个条件的当前值：LEVEL 已满足则置位（NATURAL，重启 reconcile 同路径）；
        // EDGE 仅设游标起点，跳变须由后续事件/轮询的 prev→value 捕获
        for (Waiter.CondState c : waiter.conditions) {
            String current = readQuietly(c.cond.getDevice(), c.cond.getTag());
            if (current == null) {
                continue;
            }
            c.lastValue = current;
            if ("EDGE".equals(c.effectiveMode)) {
                continue;
            }
            c.satisfied = expectEquals(c, current);
        }
        evaluate(waiter, "register", null);
    }

    /** 注销等待（取消/强制完成/重复注册防护）；返回是否确有注销 */
    public boolean unregister(String stepId) {
        return waiters.remove(stepId) != null;
    }

    /**
     * 按任务号取消全部等待步骤（外壳 cancelExecutingStep 的非车辆分支调用）：
     * 移除等待 + 步骤置 CANCELLED + 持久化。
     *
     * @return 取消的步骤数
     */
    public int cancelByTask(String taskNo) {
        int count = 0;
        for (Waiter w : new ArrayList<>(waiters.values())) {
            if (!taskNo.equals(w.step.getTaskNo())) {
                continue;
            }
            if (waiters.remove(w.step.getStepId()) != null) {
                w.step.setAgvStatus(5);
                w.step.setFailReason("任务已取消");
                w.step.setStatus(StepStatus.CANCELLED);
                taskPlanStore.onStepCancelled(w.step);
                log.info("信号等待步骤已取消: stepId={}, taskNo={} #{}", w.step.getStepId(), taskNo, w.step.getStepNo());
                count++;
            }
        }
        return count;
    }

    public int waitingCount() {
        return waiters.size();
    }

    // ==================== 驱动一：事件 ====================

    /** ApplicationReady 后向桥接注册事件监听（plc 未启用时桥接 Bean 不存在，跳过） */
    @EventListener(ApplicationReadyEvent.class)
    @Order(3)
    public void attachBridgeListener() {
        PlcSignalBridge bridge = bridgeProvider.getIfAvailable();
        if (bridge == null || !bridge.isAvailable()) {
            log.info("PlcSignalBridge 不可用，信号等待仅轮询路径失效（运行时未启用 SIGNAL_WAIT 时无影响）");
            return;
        }
        bridge.registerListener(this::onSignal);
        log.info("信号等待事件监听已挂接 PlcSignalBridge");
    }

    /** 桥接事件入口（PLC 轮询线程回调，须快速返回、不抛异常） */
    public void onSignal(String device, String tag, String value, String previousValue) {
        try {
            matchAll(device, tag, value, previousValue, "event");
        } catch (Exception e) {
            log.error("信号事件处理异常: device={}, tag={}, value={}", device, tag, value, e);
        }
    }

    // ==================== 驱动二：轮询兜底 ====================

    /** 每秒兜底：超时检查 + 信号重读对账（事件丢失/重启 reconcile 由本路径兜住） */
    @Scheduled(fixedDelayString = "${wcs.signal-wait.poll-interval-ms:1000}")
    public void sweep() {
        if (waiters.isEmpty()) {
            return;
        }
        PlcSignalBridge bridge = bridgeProvider.getIfAvailable();
        if (bridge == null || !bridge.isAvailable()) {
            return;
        }
        long now = System.currentTimeMillis();

        // 1. 超时检查
        for (Waiter w : new ArrayList<>(waiters.values())) {
            if (w.deadline > 0 && now >= w.deadline) {
                handleTimeout(w);
            }
        }

        // 2. 信号重读对账（按 waiter 的每个条件 key 归并，同一 device+tag 只读一次）
        Map<String, String[]> byKey = new ConcurrentHashMap<>();
        for (Waiter w : waiters.values()) {
            for (Waiter.CondState c : w.conditions) {
                byKey.computeIfAbsent(signalKey(c.cond.getDevice(), c.cond.getTag()),
                        k -> new String[]{c.cond.getDevice(), c.cond.getTag()});
            }
        }
        for (Map.Entry<String, String[]> e : byKey.entrySet()) {
            String device = e.getValue()[0];
            String tag = e.getValue()[1];
            String value = readQuietly(device, tag);
            if (value == null) {
                continue;
            }
            try {
                matchAll(device, tag, value, null, "poll");
            } catch (Exception ex) {
                log.error("信号轮询处理异常: device={}, tag={}", device, tag, ex);
            }
        }
    }

    // ==================== 匹配与消费 ====================

    private void matchAll(String device, String tag, String value, String previousValue, String source) {
        // 快路径：无等待者直接返回
        if (waiters.isEmpty()) {
            return;
        }
        for (Waiter w : new ArrayList<>(waiters.values())) {
            Waiter.CondState target = null;
            for (Waiter.CondState c : w.conditions) {
                if (c.cond.getDevice().equals(device) && c.cond.getTag().equals(tag)) {
                    target = c;
                    break;
                }
            }
            if (target == null) {
                continue;
            }
            // EDGE 游标：先取旧值作 previous（事件未带 previousValue 时用本地游标），再推进
            String prev = previousValue != null ? previousValue : target.lastValue;
            target.lastValue = value;
            // LEVEL：当前值匹配即满足（动态，可回退）；EDGE：构成一次"非期望→期望"跳变才置位（粘性）
            if ("EDGE".equals(target.effectiveMode)) {
                if (prev != null && !expectEquals(target, prev) && expectEquals(target, value)) {
                    target.satisfied = true;
                }
            } else {
                target.satisfied = expectEquals(target, value);
            }
            // 更新后评估整组（ALL 全满足 / ANY 任一满足 → 消费完成）
            evaluate(w, source, device + "." + tag + "=" + value);
        }
    }

    /**
     * 整组满足评估：ALL=全部条件 satisfied；ANY=任一条件 satisfied。
     * 单条件 waiter（存量格式）退化为"该条件 satisfied 即完成"，与原行为一致。
     */
    private void evaluate(Waiter w, String source, String lastChange) {
        if (!waiters.containsKey(w.step.getStepId())) {
            return; // 已被消费/取消
        }
        int hit = 0;
        for (Waiter.CondState c : w.conditions) {
            if (c.satisfied) {
                hit++;
            }
        }
        boolean done = "ANY".equals(w.spec.effectiveLogic())
                ? hit >= 1
                : hit == w.conditions.size();
        if (done) {
            consume(w, lastChange != null ? lastChange : "conditions", source);
        }
    }

    private boolean expectEquals(Waiter.CondState c, String value) {
        if (c.cond.getExpect() == null || value == null) {
            return false;
        }
        return normalize(c.cond.getExpect()).equals(normalize(value));
    }

    /**
     * 期望值/信号值归一化：
     * PLC 侧 BOOL 变量读出的是 Java Boolean，桥接 stringify 后为 "true"/"false"，
     * 而业务侧 expect 习惯写 "1"/"0"（如 SignalWaitSpec 注释示例）——统一归一后比较；
     * 数值型再做等值兜底（1 == 1.0）。字符串型信号归一后仍是精确比较。
     */
    private static String normalize(String v) {
        String s = v == null ? null : v.trim();
        if (s == null || s.isEmpty()) {
            return s;
        }
        if ("true".equalsIgnoreCase(s)) {
            return "1";
        }
        if ("false".equalsIgnoreCase(s)) {
            return "0";
        }
        try {
            return new java.math.BigDecimal(s).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            return s;
        }
    }

    /** 消费：移除注册 → ACK 回写（尽力而为）→ 完成步骤（推进链） */
    private void consume(Waiter w, String value, String source) {
        waiters.remove(w.step.getStepId());
        runtimeStore.clearWaitDeadline(w.step.getStepId());
        log.info("信号匹配，步骤完成: stepId={}, taskNo={} #{}, conditions=[{}], lastChange={}, source={}",
                w.step.getStepId(), w.step.getTaskNo(), w.step.getStepNo(),
                describeConditions(w), value, source);

        writeAckQuietly(w);

        // 对齐人工放行（SignalWaitRuntime.forceComplete）口径：曾因超时挂起落过 TIMEOUT
        // 异常单的步骤（看门狗/超时置 SUSPENDED 后信号迟到仍会走到这里），自动完成时随单关闭，
        // 否则 OPEN 单会持续触发派单门禁（DispatchGate）拦住该任务的后续步骤
        exceptionService.autoResolveByStep(w.step.getTaskNo(), w.step.getStepNo(),
                w.step.getStepId(), "信号满足自动完成，自动关闭");

        try {
            w.gateway.complete(w.step);
        } catch (Exception e) {
            log.error("信号完成回调异常: stepId={}", w.step.getStepId(), e);
        }
    }

    private void handleTimeout(Waiter w) {
        waiters.remove(w.step.getStepId());
        runtimeStore.clearWaitDeadline(w.step.getStepId());
        StringBuilder sb = new StringBuilder("信号等待超时(").append(w.spec.getTimeout()).append("): ");
        for (int i = 0; i < w.conditions.size(); i++) {
            Waiter.CondState c = w.conditions.get(i);
            sb.append(c.cond.getDevice()).append("/").append(c.cond.getTag())
                    .append(" expect=").append(c.cond.getExpect())
                    .append(c.satisfied ? "[已满足]" : "[未满足]");
            if (i < w.conditions.size() - 1) {
                sb.append(" ").append(w.spec.effectiveLogic()).append(" ");
            }
        }
        String detail = sb.toString();
        if ("FAIL".equals(w.spec.effectiveOnTimeout())) {
            log.error("SIGNAL_WAIT 超时→FAIL: stepId={}, {}", w.step.getStepId(), detail);
            try {
                w.gateway.failStep(w.step, detail);
            } catch (Exception e) {
                log.error("信号超时失败回调异常: stepId={}", w.step.getStepId(), e);
            }
        } else {
            // SUSPEND：移出自动等待（信号再来不再自动放行），挂起待人工——
            // 人工放行走 /tasks/{stepId}/complete → runtime.forceComplete；
            // 异常中心处置走 resume（断点续做 → 重新武装等待）。
            //
            // 对齐 VEHICLE_MOVE 看门狗模板：置 SUSPENDED + 持久化 + 落 TIMEOUT 异常单
            // （report 幂等：同 stepId 已有 OPEN 单不重复建）。
            w.step.setStatus(StepStatus.SUSPENDED);
            w.step.setFailReason(detail + "，已挂起待人工处理");
            taskPlanStore.onStepSuspended(w.step);
            exceptionService.report(ExceptionType.TIMEOUT, w.step.getTaskNo(), w.step.getStepNo(),
                    w.step.getStepId(), w.step.getToPosition(), w.step.getFromPosition(), w.step.getToPosition(),
                    detail + "，已挂起待人工处理");
            log.warn("SIGNAL_WAIT 超时→SUSPEND(挂起待人工): stepId={}, taskNo={} #{}",
                    w.step.getStepId(), w.step.getTaskNo(), w.step.getStepNo());
        }
    }

    /**
     * 重启恢复期 fanout 占用冲突：步骤挂起待人工（对齐超时 SUSPEND 模板），等待者不注册。
     * 占用者（先完成恢复注册的步骤）保留；人工处置完占用任务后，可在异常中心对本步骤
     * 执行 resume（断点续做 → 重新武装等待）或直接手动完成。
     */
    private void suspendOnRehydrateConflict(TaskStep step, String key, String ownerTaskNo) {
        String detail = "重启恢复时信号被其他任务占用(fanout=false): key=" + key
                + ", 占用任务=" + ownerTaskNo + "，已挂起待人工处理";
        step.setStatus(StepStatus.SUSPENDED);
        step.setFailReason(detail);
        taskPlanStore.onStepSuspended(step);
        exceptionService.report(ExceptionType.MANUAL, step.getTaskNo(), step.getStepNo(),
                step.getStepId(), null, step.getFromPosition(), step.getToPosition(), detail);
        log.warn("SIGNAL_WAIT 恢复冲突→SUSPEND(挂起待人工): stepId={}, taskNo={} #{}, 占用任务={}",
                step.getStepId(), step.getTaskNo(), step.getStepNo(), ownerTaskNo);
    }

    private String readQuietly(String device, String tag) {
        PlcSignalBridge bridge = bridgeProvider.getIfAvailable();
        if (bridge == null || !bridge.isAvailable()) {
            return null;
        }
        try {
            return bridge.readSignal(device, tag);
        } catch (Exception e) {
            log.warn("信号读取失败(忽略，等下次轮询): device={}, tag={}, err={}", device, tag, e.getMessage());
            return null;
        }
    }

    private void writeAckQuietly(Waiter w) {
        SignalWaitSpec.Ack ack = w.spec.getAck();
        if (ack == null || ack.getWriteTag() == null || ack.getWriteTag().isEmpty()) {
            return;
        }
        PlcSignalBridge bridge = bridgeProvider.getIfAvailable();
        if (bridge == null || !bridge.isAvailable()) {
            log.warn("ACK 回写跳过(桥接不可用): stepId={}, device={}", w.step.getStepId(), w.spec.getDevice());
            return;
        }
        try {
            bridge.writeSignal(w.spec.getDevice(), ack.getWriteTag(), ack.getValue(), ack.getPulseMs());
            log.info("ACK 已回写: stepId={}, device={}, tag={}, value={}, pulseMs={}",
                    w.step.getStepId(), w.spec.getDevice(), ack.getWriteTag(), ack.getValue(), ack.getPulseMs());
        } catch (Exception e) {
            log.error("ACK 回写失败(不阻塞完成): stepId={}, device={}, tag={}, err={}",
                    w.step.getStepId(), w.spec.getDevice(), ack.getWriteTag(), e.getMessage());
        }
    }

    private static String signalKey(String device, String tag) {
        return (device == null ? "" : device.trim().toUpperCase()) + "@" + (tag == null ? "" : tag.trim());
    }

    /** 运维观测：等待明细摘要（日志用） */
    public String describeWaiters() {
        StringBuilder sb = new StringBuilder();
        for (Iterator<Waiter> it = waiters.values().iterator(); it.hasNext(); ) {
            Waiter w = it.next();
            sb.append(w.step.getTaskNo()).append("#").append(w.step.getStepNo())
                    .append("(").append(describeConditions(w)).append(")");
            if (it.hasNext()) {
                sb.append(", ");
            }
        }
        return sb.toString();
    }

    /** 条件组描述：device/tag expect=x [已满足|未满足]，多条件以 logic 连接 */
    private static String describeConditions(Waiter w) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < w.conditions.size(); i++) {
            Waiter.CondState c = w.conditions.get(i);
            sb.append(c.cond.getDevice()).append("/").append(c.cond.getTag())
                    .append(" expect=").append(c.cond.getExpect());
            if (w.conditions.size() > 1) {
                sb.append(c.satisfied ? "[已满足]" : "[未满足]");
            }
            if (i < w.conditions.size() - 1) {
                sb.append(" ").append(w.spec.effectiveLogic()).append(" ");
            }
        }
        return sb.toString();
    }
}
