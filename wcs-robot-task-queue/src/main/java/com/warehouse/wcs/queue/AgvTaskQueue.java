package com.warehouse.wcs.queue;

import com.warehouse.wcs.config.AgvFleetConfig;
import com.warehouse.wcs.config.AgvFleetConfig.AgvInfo;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * AGV 任务队列（Spring Bean）—— 多 AGV 支持
 *
 * 设计要点：
 *   1. 每种 AGV 类型（潜伏/搬运）共享一个 ConcurrentLinkedDeque 作为任务池
 *   2. 每种类型可配置多台 AGV 实例，每台有自己的忙闲标记和工作线程
 *   3. submit 时选一台空闲 AGV 立即执行；全忙则入共享队列
 *   4. 巷道优先调度 + 防饥饿算法在共享队列上运行（与单台模式逻辑一致）
 *   5. 单台配置（1潜伏+1搬运）行为与旧版完全一致
 */
@Component
public class AgvTaskQueue {

    private static final Logger log = LoggerFactory.getLogger(AgvTaskQueue.class);

    // ── 共享队列（每种类型一个） ──
    private final Map<StepType, ConcurrentLinkedDeque<TaskStep>> sharedQueues = new ConcurrentHashMap<>();

    // ── AGV 槽位（key=agvId） ──
    private final Map<String, AgvSlot> slots = new ConcurrentHashMap<>();

    // ── 类型 → AGV ID 列表（防止每次扫描全表） ──
    private final Map<StepType, List<String>> typeToAgvIds = new ConcurrentHashMap<>();

    // ── 步骤执行回调 ──
    private StepExecutorCallback executor;

    // ── AGV 空闲监听器（蓄单编排器预热用） ──
    private volatile AgvIdleListener agvIdleListener;

    // ── 巷道优先调度配置 ──
    private volatile boolean aislePriorityEnabled;
    private volatile long maxWaitMs;

    public AgvTaskQueue(AgvFleetConfig fleetConfig,
                        @Value("${wcs.aisle-priority.enabled:false}") boolean aislePriorityEnabled,
                        @Value("${wcs.aisle-priority.max-wait-ms:30000}") long maxWaitMs) {
        this.aislePriorityEnabled = aislePriorityEnabled;
        this.maxWaitMs = maxWaitMs;

        // 初始化共享队列
        sharedQueues.put(StepType.LATENT, new ConcurrentLinkedDeque<>());
        sharedQueues.put(StepType.CARRY, new ConcurrentLinkedDeque<>());

        // 为每台 AGV 创建槽位
        initSlots(fleetConfig);

        log.info("AGV任务队列初始化: 潜伏={}台, 搬运={}台, 巷道优先={}, maxWaitMs={}ms",
                getTypeCount(StepType.LATENT), getTypeCount(StepType.CARRY),
                aislePriorityEnabled, maxWaitMs);
    }

    private void initSlots(AgvFleetConfig fleetConfig) {
        for (StepType type : StepType.values()) {
            List<AgvInfo> agvs = fleetConfig.getByType(type);
            List<String> ids = new ArrayList<>();
            for (AgvInfo info : agvs) {
                String agvId = info.getId();
                AgvSlot slot = new AgvSlot(agvId, type);
                slots.put(agvId, slot);
                ids.add(agvId);
                log.info("  AGV槽位: {} (type={}, worker={})", agvId, type.name(), slot.workerName);
            }
            typeToAgvIds.put(type, Collections.unmodifiableList(ids));
        }
    }

    // ── 槽位内部类 ──

    private static class AgvSlot {
        final String agvId;
        final StepType type;
        final AtomicBoolean busy = new AtomicBoolean(false);
        final ExecutorService worker;
        final String workerName;

        AgvSlot(String agvId, StepType type) {
            this.agvId = agvId;
            this.type = type;
            this.workerName = "agv-" + agvId.toLowerCase().replace('_', '-');
            this.worker = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, workerName);
                t.setDaemon(true);
                return t;
            });
        }
    }

    // ── 回调注册 ──

    public void setExecutor(StepExecutorCallback executor) {
        this.executor = executor;
    }

    /**
     * 注册 AGV 空闲监听器。
     * AGV 真正进入空闲（队列空且未抢到新任务）时回调，供蓄单编排器触发巷道预热。
     */
    public void setAgvIdleListener(AgvIdleListener listener) {
        this.agvIdleListener = listener;
    }

    // ── 核心入口：提交任务步骤 ──

    /**
     * 提交步骤到 AGV 队列。
     *
     * 策略：
     *   1. 遍历该类型所有 AGV，找一台空闲的（CAS busyFlag）
     *   2. 找到 → 设定 assignedAgvId，立即执行
     *   3. 全忙 → 入共享队列，等任意 AGV 完成回调
     */
    public void submit(StepType agvType, TaskStep step) {
        if (agvType == null || step == null) {
            log.error("拒绝提交：agvType 或 step 为 null");
            return;
        }

        List<String> agvIds = typeToAgvIds.get(agvType);
        if (agvIds == null || agvIds.isEmpty()) {
            log.error("拒绝提交：{} 类型无可用 AGV", agvType.getDesc());
            return;
        }

        // 1. 尝试找空闲 AGV
        for (String agvId : agvIds) {
            AgvSlot slot = slots.get(agvId);
            if (slot == null) continue;

            if (slot.busy.compareAndSet(false, true)) {
                step.setAssignedAgvId(agvId);
                log.info("{} 空闲选中, 立即执行: task={}#{}, agv={}",
                        agvType.getDesc(), step.getTaskNo(), step.getStepNo(), agvId);
                doExecute(slot, step);
                return;
            }
        }

        // 2. 全忙 → 入共享队列
        step.setEnqueuedAt(System.currentTimeMillis());
        ConcurrentLinkedDeque<TaskStep> queue = sharedQueues.get(agvType);
        queue.offer(step);
        log.info("{} {}台全部忙碌，步骤入队: task={}#{}, 队列长度={}",
                agvType.getDesc(), agvIds.size(), step.getTaskNo(), step.getStepNo(), queue.size());
    }

    // ── 执行步骤（异步） ──

    private void doExecute(AgvSlot slot, TaskStep step) {
        if (executor == null) {
            log.error("executor 未设置！");
            slot.busy.set(false);
            return;
        }
        slot.worker.execute(() -> executor.executeStep(step));
    }

    // ── AGV 空闲回调（由 StepExecutor 调用） ──

    /**
     * AGV 完成当前任务后回调，从共享队列智能选择下一个任务。
     *
     * @param agvId 空闲的 AGV ID
     */
    public void onAgvIdle(String agvId) {
        onAgvIdle(agvId, null);
    }

    /**
     * AGV 完成当前任务后回调，从共享队列智能选择下一个任务。
     *
     * @param agvId              空闲的 AGV ID
     * @param justFinishedTaskNo 刚完成步骤所属的任务号（用于任务连续性优先）；无连续性诉求时传 null
     */
    public void onAgvIdle(String agvId, String justFinishedTaskNo) {
        AgvSlot slot = slots.get(agvId);
        if (slot == null) {
            log.warn("onAgvIdle 未知 agvId={}", agvId);
            return;
        }

        ConcurrentLinkedDeque<TaskStep> queue = sharedQueues.get(slot.type);

        // 1. 从共享队列取下一个任务
        TaskStep next = selectNextStep(queue, slot.type, justFinishedTaskNo);
        if (next != null) {
            next.setAssignedAgvId(agvId);
            log.info("{} 取下一个步骤: task={}#{}", slot.type.getDesc(),
                    next.getTaskNo(), next.getStepNo());
            doExecute(slot, next);
            return;
        }

        // 2. 队列空 → 标记空闲
        slot.busy.set(false);

        // 3. Double-check（防 Lost Wake-Up）
        next = selectNextStep(queue, slot.type, justFinishedTaskNo);
        if (next != null && slot.busy.compareAndSet(false, true)) {
            next.setAssignedAgvId(agvId);
            log.info("{} double-check 取到步骤: task={}#{}", slot.type.getDesc(),
                    next.getTaskNo(), next.getStepNo());
            doExecute(slot, next);
        } else {
            log.debug("{} {} 标记为空闲", slot.type.getDesc(), agvId);
            notifyAgvIdle(slot.type);
        }
    }

    /**
     * 通知 AGV 空闲监听器（在 AGV 工作线程中同步调用，监听器应异步处理）
     */
    private void notifyAgvIdle(StepType agvType) {
        AgvIdleListener listener = agvIdleListener;
        if (listener == null) {
            return;
        }
        try {
            listener.onAgvIdle(agvType);
        } catch (Exception e) {
            log.warn("AGV空闲监听器异常: type={}", agvType, e);
        }
    }

    // ── 巷道优先选择逻辑（与单台模式完全一致） ──

    private TaskStep selectNextStep(ConcurrentLinkedDeque<TaskStep> queue, StepType agvType, String justFinishedTaskNo) {
        if (!aislePriorityEnabled) {
            // FIFO 模式：任务连续性优先（刚完成任务的同 taskNo 下一步优先）
            if (justFinishedTaskNo != null) {
                for (Iterator<TaskStep> it = queue.iterator(); it.hasNext(); ) {
                    TaskStep s = it.next();
                    if (justFinishedTaskNo.equals(s.getTaskNo())) {
                        it.remove();
                        log.info("{} 任务连续性优先(FIFO): task={}#{}", agvType.getDesc(), s.getTaskNo(), s.getStepNo());
                        return s;
                    }
                }
            }
            return queue.poll();
        }

        List<TaskStep> snapshot = new ArrayList<>();
        for (TaskStep s : queue) {
            snapshot.add(s);
        }
        if (snapshot.isEmpty()) {
            return null;
        }

        long now = System.currentTimeMillis();

        // 1. 防饥饿（最高优先级，原逻辑不动）
        TaskStep starved = null;
        long maxWait = 0;
        for (TaskStep s : snapshot) {
            long wait = now - s.getEnqueuedAt();
            if (wait > maxWaitMs && wait > maxWait) {
                maxWait = wait;
                starved = s;
            }
        }
        if (starved != null) {
            queue.remove(starved);
            log.info("{} 防饥饿: task={}#{} 等待{}ms，强制出队",
                    agvType.getDesc(), starved.getTaskNo(), starved.getStepNo(), maxWait);
            return starved;
        }

        // 2. 任务连续性优先：刚完成任务的 AGV 空闲时，同 taskNo 的等待步骤优先。
        //    仅在同类型队列内生效；队列里同 taskNo 步骤最多一个（步骤严格串行），
        //    故等价于"同任务下一步"，不影响防饥饿与巷道优先的落点逻辑。
        if (justFinishedTaskNo != null) {
            for (TaskStep s : snapshot) {
                if (justFinishedTaskNo.equals(s.getTaskNo())) {
                    queue.remove(s);
                    log.info("{} 任务连续性优先: task={}#{}", agvType.getDesc(), s.getTaskNo(), s.getStepNo());
                    return s;
                }
            }
        }

        // 3. 按巷道分组计数
        Map<String, List<TaskStep>> byAisle = new LinkedHashMap<>();
        for (TaskStep s : snapshot) {
            String aisle = s.getStorageAisleCode() != null ? s.getStorageAisleCode() : "_UNKNOWN_";
            byAisle.computeIfAbsent(aisle, k -> new ArrayList<>()).add(s);
        }

        // 4. 选任务数最多的巷道
        String bestAisle = null;
        int maxCount = 0;
        for (Map.Entry<String, List<TaskStep>> e : byAisle.entrySet()) {
            if (e.getValue().size() > maxCount) {
                maxCount = e.getValue().size();
                bestAisle = e.getKey();
            }
        }

        // 5. 该巷道中最早入队的步骤
        TaskStep selected = byAisle.get(bestAisle).get(0);
        queue.remove(selected);
        long wait = now - selected.getEnqueuedAt();
        log.info("{} 巷道优先: 巷道={}, 该巷道排队={}, 总排队={}, 等待{}ms, task={}#{}",
                agvType.getDesc(), bestAisle, maxCount, snapshot.size(), wait,
                selected.getTaskNo(), selected.getStepNo());
        return selected;
    }

    // ── 查询单个 AGV 是否忙碌 ──

    public boolean isBusy(String agvId) {
        AgvSlot slot = slots.get(agvId);
        return slot != null && slot.busy.get();
    }

    // ── 兼容旧 API（单台模式用） ──

    /** 潜伏AGV 是否有任意一台忙碌 */
    public boolean isLatentBusy() {
        return isAnyBusy(StepType.LATENT);
    }

    /** 搬运AGV 是否有任意一台忙碌 */
    public boolean isCarryBusy() {
        return isAnyBusy(StepType.CARRY);
    }

    private boolean isAnyBusy(StepType type) {
        List<String> ids = typeToAgvIds.get(type);
        if (ids == null) return false;
        for (String id : ids) {
            AgvSlot slot = slots.get(id);
            if (slot != null && slot.busy.get()) return true;
        }
        return false;
    }

    /** 获取某类型的共享队列长度 */
    public int getQueueSize(StepType type) {
        ConcurrentLinkedDeque<TaskStep> q = sharedQueues.get(type);
        return q != null ? q.size() : 0;
    }

    /** 某类型 AGV 数量 */
    public int getTypeCount(StepType type) {
        List<String> ids = typeToAgvIds.get(type);
        return ids != null ? ids.size() : 0;
    }

    // ── 热更新（由 SceneConfigService 同步场景配置） ──

    /**
     * 热更新巷道优先开关
     */
    public void setAislePriorityEnabled(boolean enabled) {
        this.aislePriorityEnabled = enabled;
        log.info("AGV队列巷道优先开关已更新: {}", enabled);
    }

    /**
     * 热更新防饥饿最大等待毫秒
     */
    public void setAislePriorityMaxWaitMs(long maxWaitMs) {
        this.maxWaitMs = maxWaitMs;
        log.info("AGV队列防饥饿maxWaitMs已更新: {}ms", maxWaitMs);
    }

    // ── 车队状态（供 GUI 刷新） ──

    /**
     * 获取所有 AGV 的忙闲状态快照。
     */
    public List<AgvStatus> getFleetStatus() {
        List<AgvStatus> result = new ArrayList<>();
        for (StepType type : StepType.values()) {
            List<String> ids = typeToAgvIds.get(type);
            if (ids == null) continue;
            int qSize = getQueueSize(type);
            for (String id : ids) {
                AgvSlot slot = slots.get(id);
                result.add(new AgvStatus(id, type, slot != null && slot.busy.get(), qSize));
            }
        }
        return result;
    }

    /** AGV 状态快照 */
    public static class AgvStatus {
        public final String agvId;
        public final StepType type;
        public final boolean busy;
        public final int sharedQueueSize;

        AgvStatus(String agvId, StepType type, boolean busy, int sharedQueueSize) {
            this.agvId = agvId;
            this.type = type;
            this.busy = busy;
            this.sharedQueueSize = sharedQueueSize;
        }

        public String getTypeLabel() {
            return type.getDesc();
        }
    }

    // ── 打印队列状态（调试用） ──

    public void printQueueStatus() {
        StringBuilder sb = new StringBuilder();
        for (StepType type : StepType.values()) {
            ConcurrentLinkedDeque<TaskStep> q = sharedQueues.get(type);
            if (q == null) continue;
            List<String> ids = typeToAgvIds.get(type);
            int busyCount = 0;
            if (ids != null) {
                for (String id : ids) {
                    AgvSlot s = slots.get(id);
                    if (s != null && s.busy.get()) busyCount++;
                }
            }
            sb.append(type.getDesc()).append(": 队列=").append(q.size())
                    .append(", 忙碌=").append(busyCount).append("/").append(ids != null ? ids.size() : 0);
            if (q.size() > 0) {
                appendAisleSummary(sb, q);
            }
            sb.append(" | ");
        }
        if (sb.length() > 3) sb.setLength(sb.length() - 3);
        log.info(sb.toString());
    }

    private void appendAisleSummary(StringBuilder sb, ConcurrentLinkedDeque<TaskStep> queue) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (TaskStep s : queue) {
            String aisle = s.getStorageAisleCode() != null ? s.getStorageAisleCode() : "?";
            counts.merge(aisle, 1, Integer::sum);
        }
        sb.append(" [巷道:");
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            sb.append(e.getKey()).append("=").append(e.getValue()).append(" ");
        }
        sb.setLength(sb.length() - 1);
        sb.append("]");
    }

    // ── 任务取消：移除队列中的 PENDING 步骤 ──

    public int removeByTaskNo(String taskNo) {
        int removed = 0;
        for (ConcurrentLinkedDeque<TaskStep> queue : sharedQueues.values()) {
            Iterator<TaskStep> it = queue.iterator();
            while (it.hasNext()) {
                if (taskNo.equals(it.next().getTaskNo())) {
                    it.remove();
                    removed++;
                }
            }
        }
        if (removed > 0) {
            log.info("从AGV队列移除 {} 个 PENDING 步骤: taskNo={}", removed, taskNo);
        }
        return removed;
    }

    // ── 清空所有队列 ──

    public void clearAll() {
        for (ConcurrentLinkedDeque<TaskStep> q : sharedQueues.values()) {
            q.clear();
        }
        for (AgvSlot slot : slots.values()) {
            slot.busy.set(false);
        }
        log.info("AGV任务队列已清空，忙闲标记已重置");
    }

    // ── 强制空闲（AI/运维干预） ──

    /**
     * 强制标记指定 AGV 为空闲（清除忙碌标记）。
     * 适用于 AGV 卡住时的人工恢复。
     */
    public boolean forceIdle(String agvId) {
        AgvSlot slot = slots.get(agvId);
        if (slot == null) {
            log.warn("forceIdle: 未知 agvId={}", agvId);
            return false;
        }
        slot.busy.set(false);
        log.info("AGV强制空闲: {} (type={})", agvId, slot.type.getDesc());
        return true;
    }

    /**
     * 强制标记所有 AGV 为空闲。
     * 适用于系统级重置场景。
     */
    public int forceIdleAll() {
        int count = 0;
        for (AgvSlot slot : slots.values()) {
            if (slot.busy.get()) {
                slot.busy.set(false);
                count++;
            }
        }
        log.info("AGV全部强制空闲: {} 台", count);
        return count;
    }

    // ── 优雅关闭 ──

    @PreDestroy
    public void destroy() {
        log.info("AgvTaskQueue 正在关闭工作线程...");
        for (AgvSlot slot : slots.values()) {
            slot.worker.shutdown();
        }
        for (AgvSlot slot : slots.values()) {
            try {
                if (!slot.worker.awaitTermination(5, TimeUnit.SECONDS)) {
                    slot.worker.shutdownNow();
                }
            } catch (InterruptedException e) {
                slot.worker.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        log.info("AgvTaskQueue 已关闭");
    }

    // ── 回调接口（兼容旧版，去掉 agvType 参数） ──

    public interface StepExecutorCallback {
        void executeStep(TaskStep step);
    }

    // ── AGV 空闲监听接口 ──

    public interface AgvIdleListener {
        void onAgvIdle(StepType agvType);
    }
}
