package com.warehouse.wcs.service.task.step.signal;

import com.warehouse.wcs.model.StepStatus;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.service.task.TaskPlanStore;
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

    /** stepId → 等待项 */
    private final Map<String, Waiter> waiters = new ConcurrentHashMap<>();

    public SignalWaitManager(ObjectProvider<PlcSignalBridge> bridgeProvider, TaskPlanStore taskPlanStore) {
        this.bridgeProvider = bridgeProvider;
        this.taskPlanStore = taskPlanStore;
    }

    /** 等待项 */
    static final class Waiter {
        final TaskStep step;
        final SignalWaitSpec spec;
        final StepCompletionGateway gateway;
        final long deadline;          // 0 = 无超时
        volatile String lastValue;    // EDGE 游标（内存级）

        Waiter(TaskStep step, SignalWaitSpec spec, StepCompletionGateway gateway, long deadline) {
            this.step = step;
            this.spec = spec;
            this.gateway = gateway;
            this.deadline = deadline;
        }
    }

    // ==================== 注册 / 注销（runtime 调用） ====================

    /**
     * 注册等待。注册后立即读一次当前值（LEVEL 立即判定，重启 reconcile 同路径）。
     *
     * @throws IllegalStateException fanout=false 且该信号已被其他任务占用
     */
    public void register(TaskStep step, SignalWaitSpec spec, StepCompletionGateway gateway) {
        String key = signalKey(spec.getDevice(), spec.getTag());
        if (!spec.effectiveFanout()) {
            for (Waiter w : waiters.values()) {
                if (signalKey(w.spec.getDevice(), w.spec.getTag()).equals(key)) {
                    throw new IllegalStateException("信号已被任务占用(fanout=false): device=" + spec.getDevice()
                            + ", tag=" + spec.getTag() + ", 占用任务=" + w.step.getTaskNo());
                }
            }
        }
        long deadline = 0;
        if (spec.getTimeout() != null && !spec.getTimeout().isEmpty()) {
            deadline = System.currentTimeMillis() + Duration.parse(spec.getTimeout()).toMillis();
        }
        Waiter waiter = new Waiter(step, spec, gateway, deadline);
        waiters.put(step.getStepId(), waiter);
        log.info("信号等待注册: stepId={}, taskNo={} #{}, device={}, tag={}, expect={}, mode={}, timeout={}, onTimeout={}",
                step.getStepId(), step.getTaskNo(), step.getStepNo(),
                spec.getDevice(), spec.getTag(), spec.getExpect(),
                spec.effectiveMode(), spec.getTimeout(), spec.effectiveOnTimeout());

        // 立即读一次当前值：LEVEL 模式信号已满足则立即完成（NATURAL，重启 reconcile 同路径）
        String current = readQuietly(spec.getDevice(), spec.getTag());
        if (current != null) {
            waiter.lastValue = current;
            if (matches(waiter, current, null)) {
                consume(waiter, current, "register");
            }
        }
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

        // 2. 信号重读对账（同一 device+tag 只读一次）
        Map<String, List<Waiter>> byKey = new ConcurrentHashMap<>();
        for (Waiter w : waiters.values()) {
            byKey.computeIfAbsent(signalKey(w.spec.getDevice(), w.spec.getTag()),
                    k -> new ArrayList<>()).add(w);
        }
        for (Map.Entry<String, List<Waiter>> e : byKey.entrySet()) {
            List<Waiter> list = e.getValue();
            String device = list.get(0).spec.getDevice();
            String tag = list.get(0).spec.getTag();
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
            if (!w.spec.getDevice().equals(device) || !w.spec.getTag().equals(tag)) {
                continue;
            }
            // EDGE 游标：先取旧值作 previous（事件未带 previousValue 时用本地游标），再推进
            String prev = previousValue != null ? previousValue : w.lastValue;
            w.lastValue = value;
            if (matches(w, value, prev)) {
                consume(w, value, source);
                if (!w.spec.effectiveFanout()) {
                    return; // 首次匹配消费
                }
            }
        }
    }

    /** LEVEL：当前值匹配即完成；EDGE：previous→value 构成一次"非期望→期望"跳变才算 */
    private boolean matches(Waiter w, String value, String previousValue) {
        boolean now = expectEquals(w, value);
        if ("EDGE".equals(w.spec.effectiveMode())) {
            return previousValue != null && !expectEquals(w, previousValue) && now;
        }
        return now; // LEVEL
    }

    private boolean expectEquals(Waiter w, String value) {
        if (w.spec.getExpect() == null || value == null) {
            return false;
        }
        return normalize(w.spec.getExpect()).equals(normalize(value));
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

    /** 消费：fanout=false 移除注册 → ACK 回写（尽力而为）→ 完成步骤（推进链） */
    private void consume(Waiter w, String value, String source) {
        waiters.remove(w.step.getStepId());
        log.info("信号匹配，步骤完成: stepId={}, taskNo={} #{}, device={}, tag={}, value={}, source={}",
                w.step.getStepId(), w.step.getTaskNo(), w.step.getStepNo(),
                w.spec.getDevice(), w.spec.getTag(), value, source);

        writeAckQuietly(w);

        try {
            w.gateway.complete(w.step);
        } catch (Exception e) {
            log.error("信号完成回调异常: stepId={}", w.step.getStepId(), e);
        }
    }

    private void handleTimeout(Waiter w) {
        waiters.remove(w.step.getStepId());
        String detail = "信号等待超时(" + w.spec.getTimeout() + "): device=" + w.spec.getDevice()
                + ", tag=" + w.spec.getTag() + ", expect=" + w.spec.getExpect();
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
            // 保持 EXECUTING + failReason 提示，重启后 rehydrate 会重新武装等待（超时窗口重置）
            w.step.setFailReason(detail + "，已挂起待人工处理");
            log.warn("SIGNAL_WAIT 超时→SUSPEND(挂起待人工): stepId={}, taskNo={} #{}",
                    w.step.getStepId(), w.step.getTaskNo(), w.step.getStepNo());
        }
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
                    .append("(").append(w.spec.getDevice()).append("/").append(w.spec.getTag())
                    .append(" expect=").append(w.spec.getExpect()).append(")");
            if (it.hasNext()) {
                sb.append(", ");
            }
        }
        return sb.toString();
    }
}
