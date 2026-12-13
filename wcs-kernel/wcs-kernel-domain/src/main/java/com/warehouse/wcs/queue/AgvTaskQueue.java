package com.warehouse.wcs.queue;

import com.warehouse.wcs.kernel.concurrent.WcsThreadFactory;
import com.warehouse.wcs.kernel.config.WcsKernelProperties;
import com.warehouse.wcs.kernel.metrics.WcsKernelMetrics;
import com.warehouse.wcs.kernel.port.AgvFleetProvider;
import com.warehouse.wcs.kernel.port.VehicleClassStateProvider;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.spi.RcsInstance;
import com.warehouse.wcs.spi.RcsRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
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
 *   1. 每种车辆品类（vehicleClass，S1 起 String 化，不限 LATENT/CARRY）共享一个 ConcurrentLinkedDeque 作为任务池
 *   2. 每种品类可配置多台 AGV 实例，每台有自己的忙闲标记和工作线程
 *   3. submit 时选一台空闲 AGV 立即执行；全忙则入共享队列
 *   4. 巷道优先调度 + 防饥饿算法在共享队列上运行（与单台模式逻辑一致）
 *   5. 单台配置（1潜伏+1搬运）行为与旧版完全一致
 */
@Component
public class AgvTaskQueue {

    private static final Logger log = LoggerFactory.getLogger(AgvTaskQueue.class);

    // ── 共享队列（每种品类一个，key=vehicleClass 大写） ──
    private final Map<String, ConcurrentLinkedDeque<TaskStep>> sharedQueues = new ConcurrentHashMap<>();

    // ── AGV 槽位（key=agvId） ──
    private final Map<String, AgvSlot> slots = new ConcurrentHashMap<>();

    // ── 品类 → AGV ID 列表（防止每次扫描全表） ──
    private final Map<String, List<String>> typeToAgvIds = new ConcurrentHashMap<>();

    // ── 车辆品类注册表（enabled 校验） ──
    private final VehicleClassStateProvider vehicleClassRegistry;

    // ── RCS 自主分配模式默认值（来自 t_rcs_instance 的 default 实例）── 多 RCS 下按品类经路由器覆盖 ──
    private final boolean rcsAssign;

    // ── RCS 路由器（多 RCS：按品类解析实例/选车模式；无实现时回落全局 rcsAssign） ──
    private final ObjectProvider<RcsRouter> rcsRouterProvider;

    // ── 任务级车辆锁开关（wcs.vehicle-lock.granularity=task；仅 rcs-assign=false 时生效） ──
    private final boolean taskLevelLock;

    // ── 任务级锁注册表：key=vehicleClass#taskNo → agvId ──
    private final Map<String, String> taskVehicleLocks = new ConcurrentHashMap<>();

    // ── 直通下发共用线程池（RCS 自主分配模式使用，替代单台 AGV 的 worker 线程） ──
    private final ExecutorService directExecutor;

    // ── 步骤执行回调 ──
    private StepExecutorCallback executor;

    // ── AGV 空闲监听器（蓄单编排器预热用） ──
    private volatile AgvIdleListener agvIdleListener;

    // ── 巷道优先调度配置 ──
    private volatile boolean aislePriorityEnabled;
    private volatile long maxWaitMs;

    /** 指标门面：宿主未引入 micrometer 时为空实现 */
    private WcsKernelMetrics metrics = WcsKernelMetrics.noop();

    @Autowired(required = false)
    void setMetrics(WcsKernelMetrics metrics) {
        if (metrics != null) {
            this.metrics = metrics;
        }
    }

    public AgvTaskQueue(AgvFleetProvider fleetProvider,
                        VehicleClassStateProvider vehicleClassRegistry,
                        ObjectProvider<RcsRouter> rcsRouterProvider,
                        WcsKernelProperties properties) {
        boolean aislePriorityEnabled = properties.getAislePriority().isEnabled();
        long maxWaitMs = properties.getAislePriority().getMaxWaitMs();
        String vehicleLockGranularity = properties.getVehicleLock().getGranularity();
        RcsRouter router = rcsRouterProvider != null ? rcsRouterProvider.getIfAvailable() : null;
        RcsInstance defaultInstance = router != null ? router.defaultInstance() : null;
        boolean rcsAssign = defaultInstance != null && defaultInstance.isRcsAssign();
        this.vehicleClassRegistry = vehicleClassRegistry;
        this.rcsRouterProvider = rcsRouterProvider;
        this.aislePriorityEnabled = aislePriorityEnabled;
        this.maxWaitMs = maxWaitMs;
        this.rcsAssign = rcsAssign;
        // 任务级车辆锁仅在旧模式（WCS 选车）下生效；RCS 自主分配模式无槽位概念，恒为步骤直通
        this.taskLevelLock = !rcsAssign && "task".equalsIgnoreCase(
                vehicleLockGranularity != null ? vehicleLockGranularity.trim() : "step");

        // 初始化共享队列（按车队配置的品类建池）
        initSlots(fleetProvider);

        // 直通下发共用线程池（RCS 自主分配模式使用，非直通模式不产生线程）
        this.directExecutor = Executors.newCachedThreadPool(WcsThreadFactory.named("agv-direct"));

        log.info("AGV任务队列初始化: 品类={}, 巷道优先={}, maxWaitMs={}ms, RCS自主分配={}, 车辆锁粒度={}",
                typeToAgvIds.keySet(), aislePriorityEnabled, maxWaitMs, rcsAssign,
                taskLevelLock ? "task(任务级)" : "step(步骤级)");
    }

    private void initSlots(AgvFleetProvider fleetProvider) {
        for (Map.Entry<String, List<String>> e : fleetProvider.getFleetByClass().entrySet()) {
            String vehicleClass = e.getKey();
            List<String> ids = new ArrayList<>();
            for (String agvId : e.getValue()) {
                AgvSlot slot = new AgvSlot(agvId, vehicleClass);
                slots.put(agvId, slot);
                ids.add(agvId);
                log.info("  AGV槽位: {} (class={}, worker={})", agvId, vehicleClass, slot.workerName);
            }
            typeToAgvIds.put(vehicleClass, Collections.unmodifiableList(ids));
            sharedQueues.put(vehicleClass, new ConcurrentLinkedDeque<>());
        }
    }

    /** 取品类共享队列，不存在则惰性创建（动态新增品类兜底） */
    private ConcurrentLinkedDeque<TaskStep> queueFor(String vehicleClass) {
        return sharedQueues.computeIfAbsent(vehicleClass, k -> {
            ConcurrentLinkedDeque<TaskStep> queue = new ConcurrentLinkedDeque<>();
            // 队列深度直接读集合大小，不需要额外的计数器
            metrics.gauge("wcs.queue.depth", queue, ConcurrentLinkedDeque::size, "class", k);
            return queue;
        });
    }

    /** 品类显示名：存量枚举给中文描述，动态品类显示编码本身 */
    private static String typeLabel(String vehicleClass) {
        try {
            return StepType.valueOf(vehicleClass).getDesc();
        } catch (Exception e) {
            return vehicleClass;
        }
    }

    // ── 槽位内部类 ──

    private static class AgvSlot {
        final String agvId;
        final String vehicleClass;
        final AtomicBoolean busy = new AtomicBoolean(false);
        final ExecutorService worker;
        final String workerName;

        AgvSlot(String agvId, String vehicleClass) {
            this.agvId = agvId;
            this.vehicleClass = vehicleClass;
            this.workerName = "agv-" + agvId.toLowerCase().replace('_', '-');
            this.worker = Executors.newSingleThreadExecutor(WcsThreadFactory.named(workerName));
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
     * 提交步骤到 AGV 队列（按车辆品类）。
     *
     * RCS 自主分配模式（rcsAssign=true）：所有步骤直通下发，
     * 不选车、不排队、不设 assignedAgvId，由 RCS 凭 robotTags 自主调度。
     *
     * 旧模式策略：
     *   1. 遍历该品类所有 AGV，找一台空闲的（CAS busyFlag）
     *   2. 找到 → 设定 assignedAgvId，立即执行
     *   3. 全忙 → 入共享队列，等任意 AGV 完成回调
     */
    public void submit(String vehicleClass, TaskStep step) {
        if (vehicleClass == null || vehicleClass.trim().isEmpty() || step == null) {
            log.error("拒绝提交：vehicleClass 或 step 为空");
            return;
        }
        String vc = vehicleClass.trim().toUpperCase();
        metrics.count("wcs.queue.submit", "class", vc);

        // 品类启用校验（S1：enabled=false 的品类拒绝派发）
        if (vehicleClassRegistry != null && !vehicleClassRegistry.isEnabled(vc)) {
            log.error("拒绝提交：品类 {} 已停用(rcs.vehicle-classes.{}.enabled=false), task={}#{}",
                    vc, vc, step.getTaskNo(), step.getStepNo());
            return;
        }

        // ===== RCS 自主分配模式：直通下发，不经并发控制/队列 =====
        if (isRcsAssign(vc)) {
            submitDirect(step);
            return;
        }

        // ===== 任务级锁：同任务同品类步骤强制复用已锁车辆（不参与空闲选车） =====
        String lockedAgv = taskLockOwner(vc, step.getTaskNo());
        if (lockedAgv != null) {
            AgvSlot lockedSlot = slots.get(lockedAgv);
            if (lockedSlot != null) {
                if (!lockedSlot.busy.get()) {
                    // 理论不该发生（锁存在则槽位应忙），防御性补齐，避免其它任务抢走该车
                    lockedSlot.busy.set(true);
                }
                step.setAssignedAgvId(lockedAgv);
                log.info("{} 任务锁复用车辆, 立即执行: task={}#{}, agv={}",
                        typeLabel(vc), step.getTaskNo(), step.getStepNo(), lockedAgv);
                lockedSlot.worker.execute(() -> executor.executeStep(step));
                return;
            }
            // 锁指向的车辆已不存在（车队配置变更），清锁后走正常选车
            releaseTaskLock(vc, step.getTaskNo());
        }

        List<String> agvIds = typeToAgvIds.get(vc);
        if (agvIds == null || agvIds.isEmpty()) {
            log.error("拒绝提交：品类 {} 无可用 AGV（检查 rcs.fleet 配置）", vc);
            return;
        }

        // 1. 尝试找空闲 AGV
        for (String agvId : agvIds) {
            AgvSlot slot = slots.get(agvId);
            if (slot == null) continue;

            // TODO RCS车辆状态校验：锁车前调用 RCS 的 AGV 状态查询接口，
            //  判断该车能否接任务（故障/低电量/其它异常状态不可下发），
            //  状态不可用则 continue 跳过该车；全部不可用时步骤应留在共享队列等待。
            if (slot.busy.compareAndSet(false, true)) {
                step.setAssignedAgvId(agvId);
                registerTaskLock(vc, step.getTaskNo(), agvId);
                log.info("{} 空闲选中, 立即执行: task={}#{}, agv={}",
                        typeLabel(vc), step.getTaskNo(), step.getStepNo(), agvId);
                doExecute(slot, step);
                return;
            }
        }

        // 2. 全忙 → 入共享队列
        step.setEnqueuedAt(System.currentTimeMillis());
        ConcurrentLinkedDeque<TaskStep> queue = queueFor(vc);
        queue.offer(step);
        metrics.count("wcs.queue.enqueue", "class", vc);
        log.info("{} {}台全部忙碌，步骤入队: task={}#{}, 队列长度={}",
                typeLabel(vc), agvIds.size(), step.getTaskNo(), step.getStepNo(), queue.size());
    }

    /** @deprecated 语义收窄为车辆品类，新代码用 {@link #submit(String, TaskStep)} */
    @Deprecated
    public void submit(StepType agvType, TaskStep step) {
        submit(agvType != null ? agvType.name() : null, step);
    }

    // ── 本改造新增：直通入口 ──

    /**
     * 直通下发：不经过并发控制与队列，立即投递执行。
     * 仅 RCS 自主分配模式（rcsAssign=true）使用；不选车、不设 assignedAgvId。
     */
    public void submitDirect(TaskStep step) {
        if (step == null) {
            return;
        }
        if (executor == null) {
            log.error("executor 未设置！无法直通下发 task={}#{}", step.getTaskNo(), step.getStepNo());
            return;
        }
        log.info("直通下发: task={}#{}, class={}（不经 WCS 并发控制）",
                step.getTaskNo(), step.getStepNo(),
                step.getVehicleClass() != null ? step.getVehicleClass()
                        : (step.getStepType() != null ? step.getStepType().name() : "?"));
        directExecutor.execute(() -> executor.executeStep(step));
    }

    /**
     * 定向提交：指定某台 AGV 执行步骤（点对点指定车任务专用）。
     *
     * <p>与 {@link #submit(String, TaskStep)} 的区别：</p>
     * <ul>
     *   <li>不参与空闲选车，绝不换车</li>
     *   <li>车辆忙碌时排入该车专属工作队列（先来后到），不进入共享队列</li>
     *   <li>强制写入 assignedAgvId，配合 DispatchHandler 注入 robotId</li>
     * </ul>
     *
     * <p>RCS 自主分配模式（rcsAssign=true）下不做 busy 标记（该模式 busy 语义已放弃），
     * 直接投递到该车工作线程。</p>
     *
     * @return false = 车辆不存在 / 品类不匹配 / executor 未设置（调用方需回滚任务）；
     *         true = 已投递（立即执行或排入该车队列）
     */
    public boolean submitTo(String agvId, TaskStep step) {
        if (agvId == null || agvId.isEmpty()) {
            log.error("定向提交失败: agvId 为空");
            return false;
        }
        if (step == null) {
            log.error("定向提交失败: step 为 null");
            return false;
        }
        if (executor == null) {
            log.error("定向提交失败: executor 未设置！task={}#{}", step.getTaskNo(), step.getStepNo());
            return false;
        }

        AgvSlot slot = slots.get(agvId);
        if (slot == null) {
            log.error("定向提交失败: 指定车辆不存在 agvId={}", agvId);
            return false;
        }
        String stepClass = step.getVehicleClass() != null ? step.getVehicleClass().trim().toUpperCase()
                : (step.getStepType() != null ? step.getStepType().name() : null);
        if (!slot.vehicleClass.equals(stepClass)) {
            log.error("定向提交失败: 车辆品类不匹配 agvId={}({}), vehicleClass={}",
                    agvId, typeLabel(slot.vehicleClass), stepClass);
            return false;
        }

        step.setAssignedAgvId(agvId);

        // RCS 自主分配模式：不维护 busy 标记（该模式槽位 busy 语义已放弃），直接投递
        if (isRcsAssign(stepClass)) {
            log.info("定向指定车提交(RCS自主分配模式): agvId={}, task={}#{}, class={}",
                    agvId, step.getTaskNo(), step.getStepNo(), typeLabel(slot.vehicleClass));
            slot.worker.execute(() -> executor.executeStep(step));
            return true;
        }

        // 旧模式：busy 标记控制"空闲选车"；本方法不参与选车，仅标记并投递
        // TODO RCS车辆状态校验：指定车提交前也应调用 RCS 状态接口校验该车能否接任务，
        //  不可用时可返回 false 让调用方回滚（与车辆不存在/品类不匹配同一处理路径）
        boolean queued = !slot.busy.compareAndSet(false, true);
        log.info("定向指定车提交: agvId={}({}), task={}#{}, {}",
                agvId, typeLabel(slot.vehicleClass), step.getTaskNo(), step.getStepNo(),
                queued ? "排入该车专属队列" : "立即执行");
        slot.worker.execute(() -> executor.executeStep(step));
        return true;
    }

    /**
     * 重启恢复提交：RCS 自主分配模式下用直通注册（防 EXECUTING 步骤回调丢失），
     * 旧模式退化为 submit（按槽位选车）。
     *
     * <p>任务级锁模式：按步骤持久化的 assignedAgvId 重建任务锁并补齐 busy 标记，
     * 使重启后同任务后续步骤仍复用原车（assignedAgvId 已随步骤落库，数据基础现成）。</p>
     */
    public void submitForResume(TaskStep step) {
        String vc = step.getVehicleClass() != null ? step.getVehicleClass()
                : (step.getStepType() != null ? step.getStepType().name() : null);
        if (isRcsAssign(vc)) {
            submitDirect(step);
            return;
        }
        String resumeAgv = step.getAssignedAgvId();
        if (taskLevelLock && resumeAgv != null && !resumeAgv.isEmpty()) {
            AgvSlot slot = slots.get(resumeAgv);
            if (slot != null) {
                slot.busy.set(true);
                registerTaskLock(slot.vehicleClass, step.getTaskNo(), resumeAgv);
                log.info("重启恢复重建任务锁: task={}, agv={}", step.getTaskNo(), resumeAgv);
            }
        }
        submit(vc, step);
    }

    /**
     * RCS 自主分配模式是否开启（全局默认值；多 RCS 请用 {@link #isRcsAssign(String)}）。
     */
    public boolean isRcsAssign() {
        return rcsAssign;
    }

    /**
     * 指定品类的选车模式（多 RCS 核心）：按 {@code vehicleClass → RCS 实例} 路由后
     * 取该实例的 {@code rcs_assign}；无路由器实现或品类为空时回落默认实例的 {@code rcs_assign}。
     *
     * <p>队列层（选不选车）与下发层（注入不注入 robotId）必须共用本方法结果，
     * 否则混合车队下会出现"队列按指定车排队、下发却不注入 robotId"。</p>
     */
    public boolean isRcsAssign(String vehicleClass) {
        RcsRouter router = rcsRouterProvider != null ? rcsRouterProvider.getIfAvailable() : null;
        if (router != null && vehicleClass != null && !vehicleClass.trim().isEmpty()) {
            return router.isRcsAssign(vehicleClass);
        }
        return rcsAssign;
    }

    // ── 任务级车辆锁（wcs.vehicle-lock.granularity=task；仅 rcs-assign=false 模式生效） ──

    /**
     * 任务级车辆锁是否启用。
     *
     * <p>启用后同一任务同品类的所有车辆步骤复用第一次选中的 AGV，
     * 任务计划中该品类最后一个车辆步骤完成前不释放槽位 busy。
     * rcs-assign=true（RCS 自主分配）模式恒为 false，不影响直通逻辑。</p>
     */
    public boolean isTaskLevelLock() {
        return taskLevelLock;
    }

    /** 任务锁 key：品类#任务号（同任务 LATENT/CARRY 段各自独立锁车） */
    private static String lockKey(String vehicleClass, String taskNo) {
        return vehicleClass + "#" + taskNo;
    }

    /** 查询任务当前锁定的车辆；未启用任务级锁或未锁返回 null */
    public String taskLockOwner(String vehicleClass, String taskNo) {
        if (!taskLevelLock || taskNo == null) {
            return null;
        }
        return taskVehicleLocks.get(lockKey(vehicleClass, taskNo));
    }

    /** 登记任务锁（未启用任务级锁时为空操作，不产生任何行为差异） */
    public void registerTaskLock(String vehicleClass, String taskNo, String agvId) {
        if (!taskLevelLock || taskNo == null || agvId == null || agvId.isEmpty()) {
            return;
        }
        taskVehicleLocks.put(lockKey(vehicleClass, taskNo), agvId);
        log.info("任务锁登记: task={}, class={}, agv={}（任务级锁，该品类车辆步骤全部完成前不释放）",
                taskNo, vehicleClass, agvId);
    }

    /** 释放任务锁（未启用任务级锁时为空操作） */
    public void releaseTaskLock(String vehicleClass, String taskNo) {
        if (!taskLevelLock || taskNo == null) {
            return;
        }
        String removed = taskVehicleLocks.remove(lockKey(vehicleClass, taskNo));
        if (removed != null) {
            log.info("任务锁释放: task={}, class={}, agv={}", taskNo, vehicleClass, removed);
        }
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
        if (agvId == null) {
            log.warn("onAgvIdle agvId 为 null");
            return;
        }

        AgvSlot slot = slots.get(agvId);
        if (slot == null) {
            log.warn("onAgvIdle 未知 agvId={}", agvId);
            return;
        }

        // ===== RCS 自主分配模式：直通无槽位概念，仅通知空闲监听器（蓄单池预热） =====
        if (isRcsAssign(slot.vehicleClass)) {
            log.debug("RCS自主分配模式，忽略槽位释放: class={}", typeLabel(slot.vehicleClass));
            notifyAgvIdle(slot.vehicleClass);
            return;
        }

        ConcurrentLinkedDeque<TaskStep> queue = queueFor(slot.vehicleClass);

        // TODO RCS车辆状态校验：接下一个任务前同样需要调用 RCS 的 AGV 状态查询接口，
        //  确认这台车当前可接任务（故障/低电量不可派）。状态不可用时不要从队列出队，
        //  直接标记 busy=false 并通知空闲监听器，让任务留给其它可用车。

        // 1. 从共享队列取下一个任务
        TaskStep next = selectNextStep(queue, slot.vehicleClass, justFinishedTaskNo);
        if (next != null) {
            next.setAssignedAgvId(agvId);
            registerTaskLock(slot.vehicleClass, next.getTaskNo(), agvId);
            log.info("{} 取下一个步骤: task={}#{}", typeLabel(slot.vehicleClass),
                    next.getTaskNo(), next.getStepNo());
            doExecute(slot, next);
            return;
        }

        // 2. 队列空 → 标记空闲
        slot.busy.set(false);

        // 3. Double-check（防 Lost Wake-Up）
        next = selectNextStep(queue, slot.vehicleClass, justFinishedTaskNo);
        if (next != null && slot.busy.compareAndSet(false, true)) {
            next.setAssignedAgvId(agvId);
            registerTaskLock(slot.vehicleClass, next.getTaskNo(), agvId);
            log.info("{} double-check 取到步骤: task={}#{}", typeLabel(slot.vehicleClass),
                    next.getTaskNo(), next.getStepNo());
            doExecute(slot, next);
        } else {
            log.debug("{} {} 标记为空闲", typeLabel(slot.vehicleClass), agvId);
            notifyAgvIdle(slot.vehicleClass);
        }
    }

    // ── 本改造新增：类型级空闲回调（StepExecutor 在 RCS 自主分配模式调用） ──

    /**
     * 按品类通知空闲（RCS 自主分配模式下由 StepExecutor 调用）。
     * 直通模式无槽位/队列概念，仅触发空闲监听器（蓄单池预热链路）。
     *
     * <p>注意：与槽位级 {@link #onAgvIdle(String, String)}（参数为 agvId）区分命名，
     * 避免 String 化后签名冲突。</p>
     *
     * @param vehicleClass       车辆品类
     * @param justFinishedTaskNo 刚完成步骤所属任务号（旧模式连续性用，直通模式忽略）
     */
    public void onAgvIdleForClass(String vehicleClass, String justFinishedTaskNo) {
        if (!isRcsAssign(vehicleClass)) {
            log.warn("onAgvIdleForClass 仅用于 RCS自主分配模式: class={}", vehicleClass);
            return;
        }
        notifyAgvIdle(vehicleClass != null ? vehicleClass.trim().toUpperCase() : null);
    }

    /**
     * 通知 AGV 空闲监听器（在 AGV 工作线程中同步调用，监听器应异步处理）
     */
    private void notifyAgvIdle(String vehicleClass) {
        AgvIdleListener listener = agvIdleListener;
        if (listener == null) {
            return;
        }
        try {
            listener.onAgvIdle(vehicleClass);
        } catch (Exception e) {
            log.warn("AGV空闲监听器异常: class={}", vehicleClass, e);
        }
    }

    // ── 巷道优先选择逻辑（与单台模式完全一致） ──

    private TaskStep selectNextStep(ConcurrentLinkedDeque<TaskStep> queue, String vehicleClass, String justFinishedTaskNo) {
        if (!aislePriorityEnabled) {
            // FIFO 模式：任务连续性优先（刚完成任务的同 taskNo 下一步优先）
            if (justFinishedTaskNo != null) {
                for (Iterator<TaskStep> it = queue.iterator(); it.hasNext(); ) {
                    TaskStep s = it.next();
                    if (justFinishedTaskNo.equals(s.getTaskNo())) {
                        it.remove();
                        log.info("{} 任务连续性优先(FIFO): task={}#{}", typeLabel(vehicleClass), s.getTaskNo(), s.getStepNo());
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
                    typeLabel(vehicleClass), starved.getTaskNo(), starved.getStepNo(), maxWait);
            return starved;
        }

        // 2. 任务连续性优先：刚完成任务的 AGV 空闲时，同 taskNo 的等待步骤优先。
        //    仅在同品类队列内生效；队列里同 taskNo 步骤最多一个（步骤严格串行），
        //    故等价于"同任务下一步"，不影响防饥饿与巷道优先的落点逻辑。
        if (justFinishedTaskNo != null) {
            for (TaskStep s : snapshot) {
                if (justFinishedTaskNo.equals(s.getTaskNo())) {
                    queue.remove(s);
                    log.info("{} 任务连续性优先: task={}#{}", typeLabel(vehicleClass), s.getTaskNo(), s.getStepNo());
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
                typeLabel(vehicleClass), bestAisle, maxCount, snapshot.size(), wait,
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
        return isAnyBusy(StepType.LATENT.name());
    }

    /** 搬运AGV 是否有任意一台忙碌 */
    public boolean isCarryBusy() {
        return isAnyBusy(StepType.CARRY.name());
    }

    private boolean isAnyBusy(String vehicleClass) {
        List<String> ids = typeToAgvIds.get(vehicleClass);
        if (ids == null) return false;
        for (String id : ids) {
            AgvSlot slot = slots.get(id);
            if (slot != null && slot.busy.get()) return true;
        }
        return false;
    }

    /** 获取某品类的共享队列长度 */
    public int getQueueSize(String vehicleClass) {
        ConcurrentLinkedDeque<TaskStep> q = vehicleClass != null ? sharedQueues.get(vehicleClass.trim().toUpperCase()) : null;
        return q != null ? q.size() : 0;
    }

    /** @deprecated 语义收窄为品类查询，新代码用 {@link #getQueueSize(String)} */
    @Deprecated
    public int getQueueSize(StepType type) {
        return type != null ? getQueueSize(type.name()) : 0;
    }

    /** 某品类 AGV 数量 */
    public int getTypeCount(String vehicleClass) {
        List<String> ids = vehicleClass != null ? typeToAgvIds.get(vehicleClass.trim().toUpperCase()) : null;
        return ids != null ? ids.size() : 0;
    }

    /** @deprecated 语义收窄为品类查询，新代码用 {@link #getTypeCount(String)} */
    @Deprecated
    public int getTypeCount(StepType type) {
        return type != null ? getTypeCount(type.name()) : 0;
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
        for (Map.Entry<String, List<String>> e : typeToAgvIds.entrySet()) {
            String vehicleClass = e.getKey();
            int qSize = getQueueSize(vehicleClass);
            for (String id : e.getValue()) {
                AgvSlot slot = slots.get(id);
                result.add(new AgvStatus(id, vehicleClass, slot != null && slot.busy.get(), qSize));
            }
        }
        return result;
    }

    /** AGV 状态快照 */
    public static class AgvStatus {
        public final String agvId;
        public final String vehicleClass;
        public final boolean busy;
        public final int sharedQueueSize;

        AgvStatus(String agvId, String vehicleClass, boolean busy, int sharedQueueSize) {
            this.agvId = agvId;
            this.vehicleClass = vehicleClass;
            this.busy = busy;
            this.sharedQueueSize = sharedQueueSize;
        }

        public String getTypeLabel() {
            return typeLabel(vehicleClass);
        }
    }

    // ── 打印队列状态（调试用） ──

    public void printQueueStatus() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, ConcurrentLinkedDeque<TaskStep>> e : sharedQueues.entrySet()) {
            String vehicleClass = e.getKey();
            ConcurrentLinkedDeque<TaskStep> q = e.getValue();
            List<String> ids = typeToAgvIds.get(vehicleClass);
            int busyCount = 0;
            if (ids != null) {
                for (String id : ids) {
                    AgvSlot s = slots.get(id);
                    if (s != null && s.busy.get()) busyCount++;
                }
            }
            sb.append(typeLabel(vehicleClass)).append(": 队列=").append(q.size())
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
        // 任务级锁同步清理：锁释放后把对应槽位归还空闲（busy 可能因门禁阻塞/重试挂起仍为 true）
        if (taskLevelLock && taskNo != null) {
            String suffix = "#" + taskNo;
            for (String key : taskVehicleLocks.keySet()) {
                if (!key.endsWith(suffix)) {
                    continue;
                }
                String agvId = taskVehicleLocks.remove(key);
                if (agvId == null) {
                    continue;
                }
                log.info("任务取消，清理任务锁: taskNo={}, key={}, agv={}", taskNo, key, agvId);
                AgvSlot slot = slots.get(agvId);
                if (slot != null && slot.busy.compareAndSet(true, false)) {
                    onAgvIdle(agvId);
                }
            }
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
        taskVehicleLocks.clear();
        log.info("AGV任务队列已清空，忙闲标记与任务锁已重置");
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
        log.info("AGV强制空闲: {} (class={})", agvId, typeLabel(slot.vehicleClass));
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
        // RCS 自主分配模式：关闭直通下发共用线程池
        if (directExecutor != null) {
            directExecutor.shutdown();
            try {
                if (!directExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                    directExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                directExecutor.shutdownNow();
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
        /** @param vehicleClass 空闲 AGV 所属车辆品类 */
        void onAgvIdle(String vehicleClass);
    }
}
