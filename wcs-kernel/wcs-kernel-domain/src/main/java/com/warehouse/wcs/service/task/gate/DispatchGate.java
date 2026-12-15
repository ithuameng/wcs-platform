package com.warehouse.wcs.service.task.gate;

import com.warehouse.wcs.kernel.config.WcsKernelProperties;
import com.warehouse.wcs.model.DispatchBlock;
import com.warehouse.wcs.model.DispatchBlock.Cause;
import com.warehouse.wcs.model.LocationLock;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.kernel.port.ExceptionCommandPort;
import com.warehouse.wcs.kernel.port.LocationLockProvider;
import com.warehouse.wcs.spi.PositionPort;
import com.warehouse.wcs.spi.DeviceOnlineProvider;
import com.warehouse.wcs.spi.DispatchGuardContext;
import com.warehouse.wcs.spi.DispatchGuardProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 派单门禁（P4-2/P4-3）：下发 AGV 前做六证校验，不通过则阻塞而非失败。
 *
 * <p>为什么独立于 {@code ValidateHandler}：ValidateHandler 管的是"这一步配得对不对"
 * （位置不存在、zone 非法 → 该 FAILED，人工改配置），门禁管的是"现在能不能发"
 * （车离线、库位被占、账没平 → 该 BLOCKED，等条件恢复自动继续）。
 * 两者判错方向的代价完全不同：把可自愈的情况判成 FAILED 会白烧一次重试并落异常单，
 * 把配置错误判成 BLOCKED 会让任务永远挂着。</p>
 *
 * <p>六证：</p>
 * <ol>
 *   <li>设备在线 —— 依赖 {@link DeviceOnlineProvider}，无实现则视为在线；</li>
 *   <li>库位无他人占用 —— 源位/目标位不得被其他任务锁住；</li>
 *   <li>库位无业务锁 —— 质检扣留/人工挂起/隔离中的库位一律不派（P4-3）；</li>
 *   <li>前置条件满足 —— 期望状态暂时不符（上游任务还没做完）也算阻塞；</li>
 *   <li>无未关闭异常单 —— 该位置还有账没平，先处置再派；</li>
 *   <li>就绪守卫 —— 依赖 {@link DispatchGuardProvider}（可选 SPI），
 *       判“现场设备现在能不能接活”（输送线运行中/接驳位有货/端部无货等），无实现则跳过。</li>
 * </ol>
 */
@Component
public class DispatchGate {

    private static final Logger log = LoggerFactory.getLogger(DispatchGate.class);

    private final PositionPort positionService;
    private final ExceptionCommandPort exceptionService;
    private final LocationLockProvider locationLockService;
    private final ObjectProvider<DeviceOnlineProvider> deviceOnlineProvider;
    private final ObjectProvider<DispatchGuardProvider> guardProvider;

    /** 总开关：现场联调时可一键关掉门禁，回到"只按 ValidateHandler 校验"的老行为 */
    private boolean enabled = true;

    /** 门禁开关来自 {@code wcs.gate.enabled}。 */
    @Autowired
    void applyGateProperties(WcsKernelProperties properties) {
        this.enabled = properties.getGate().isEnabled();
    }

    public DispatchGate(PositionPort positionService,
                        ExceptionCommandPort exceptionService,
                        LocationLockProvider locationLockService,
                        ObjectProvider<DeviceOnlineProvider> deviceOnlineProvider,
                        ObjectProvider<DispatchGuardProvider> guardProvider) {
        this.positionService = positionService;
        this.exceptionService = exceptionService;
        this.locationLockService = locationLockService;
        this.deviceOnlineProvider = deviceOnlineProvider;
        this.guardProvider = guardProvider;
    }

    /**
     * 派单前校验。只附加本次拒绝的内存观测，状态切换及持久化仍由执行器负责。
     *
     * @return {@code null}=放行；非 null=阻塞原因（调用方据此置 BLOCKED 并原样展示）
     */
    public String check(TaskStep step) {
        DispatchBlock block = evaluate(step);
        if (block == null) return null;
        step.observeBlock(block, System.currentTimeMillis());
        return block.message();
    }

    /** 只求值，不写观测。返回命中的第一条拒绝原因，放行时为 null。 */
    public DispatchBlock evaluate(TaskStep step) {
        if (!enabled || step == null) {
            return null;
        }
        // 只管"待发/已阻塞"的步骤：执行中/终态一律放行（重启恢复路径不能被门禁二次拦截），
        // 已阻塞的要继续检查，否则重扫线程放行时会误判为"无需校验"
        if (!step.getStatus().isPending() && !step.getStatus().isBlocked()) {
            return null;
        }

        String from = step.getFromPosition();
        String to = step.getToPosition();

        // 证 1：设备在线
        String device = step.getAssignedAgvId();
        if (device != null && !device.isEmpty()) {
            DeviceOnlineProvider provider = deviceOnlineProvider.getIfAvailable();
            if (provider != null && !provider.isOnline(device)) {
                return new DispatchBlock(Cause.DEVICE_OFFLINE, device, null, "设备离线: " + device);
            }
        }

        // 证 2：无他人占用（本任务自己的预锁放行）
        DispatchBlock conflict = lockConflict(from, step.getTaskNo(), "源位");
        if (conflict != null) {
            return conflict;
        }
        conflict = lockConflict(to, step.getTaskNo(), "目标位");
        if (conflict != null) {
            return conflict;
        }

        // 证 3：无业务锁（质检扣留 / 人工挂起 / 隔离）
        // 放在状态判定之前：业务锁的库位状态可能完全正常（FREE/HAS_RACK），
        // 状态位看不出任何问题，只能靠这条拦截
        DispatchBlock bizLock = businessLockConflict(from, "源位");
        if (bizLock != null) {
            return bizLock;
        }
        bizLock = businessLockConflict(to, "目标位");
        if (bizLock != null) {
            return bizLock;
        }

        // 证 4：前置条件（期望状态）；不符只可能"还没轮到"，因此按阻塞处理
        DispatchBlock precondition = preconditionMismatch(step, from, to);
        if (precondition != null) {
            return precondition;
        }

        // 证 5：无未关闭异常单
        if (exceptionService.hasOpenByPosition(from)) {
            return new DispatchBlock(Cause.OPEN_EXCEPTION, from, null, "源位存在未关闭异常单: " + from);
        }
        if (exceptionService.hasOpenByPosition(to)) {
            return new DispatchBlock(Cause.OPEN_EXCEPTION, to, null, "目标位存在未关闭异常单: " + to);
        }

        // 证 6：项目自定义就绪守卫（可选 SPI，无实现则跳过）
        // 承载“库位状态表达不了”的运行期条件：输送线运行中、接驳位有货、端部无货等
        DispatchGuardProvider guard = guardProvider.getIfAvailable();
        if (guard != null) {
            Position fromPos = (from == null || from.isEmpty()) ? null : positionService.getPosition(from);
            Position toPos = (to == null || to.isEmpty()) ? null : positionService.getPosition(to);
            String guardReason = guard.check(new DispatchGuardContext(step, fromPos, toPos));
            if (guardReason != null && !guardReason.trim().isEmpty()) {
                return new DispatchBlock(Cause.GUARD, null, null, guardReason);
            }
        }

        return null;
    }

    /** 库位被其他任务锁住 → 阻塞原因；不存在/未锁/被本任务锁 → null */
    private DispatchBlock lockConflict(String positionCode, String taskNo, String role) {
        if (positionCode == null || positionCode.isEmpty()) {
            return null;
        }
        Position pos = positionService.getPosition(positionCode);
        if (pos == null) {
            // 位置不存在属于配置错误，交给 ValidateHandler 判 FAILED，门禁不抢这个判断
            return null;
        }
        String lockedBy = pos.getLockedByTask();
        if (lockedBy != null && !lockedBy.isEmpty() && !lockedBy.equals(taskNo)) {
            return new DispatchBlock(Cause.TASK_LOCK, positionCode, lockedBy,
                    role + "被其他任务占用: " + positionCode + " (lockedBy=" + lockedBy + ")");
        }
        return null;
    }

    /**
     * 库位存在业务锁 → 阻塞原因；无锁 → null。
     *
     * <p>不做"本任务自己的锁放行"：业务锁不是任务加的性质锁，
     * 即便锁是同一个任务链路里加的（如质检扣留），也不该继续往里派 ——
     * 否则「库位无业务锁」这条证就形同虚设。</p>
     */
    private DispatchBlock businessLockConflict(String positionCode, String role) {
        if (positionCode == null || positionCode.isEmpty()) {
            return null;
        }
        if (!locationLockService.hasLock(positionCode)) {
            return null;
        }
        String summary = locationLockService.summary(positionCode);
        List<LocationLock> locks = locationLockService.listByLocation(positionCode);
        String release = locks.isEmpty() ? "待人工处置" : locks.get(0).releaseDesc();
        return new DispatchBlock(Cause.BUSINESS_LOCK, positionCode, null,
                String.format("%s被业务锁占用: %s（%s，%s）", role, positionCode, summary, release));
    }

    /** 期望状态暂时不匹配 → 阻塞原因；匹配或可重入 → null */
    private DispatchBlock preconditionMismatch(TaskStep step, String from, String to) {
        DispatchBlock r = stateMismatch(positionService.getPosition(from), step.getExpectFromState(),
                from, "源位", step.getTaskNo());
        if (r != null) {
            return r;
        }
        return stateMismatch(positionService.getPosition(to), step.getExpectToState(),
                to, "目标位", step.getTaskNo());
    }

    private DispatchBlock stateMismatch(Position pos, PositionState expect, String code,
                                        String role, String taskNo) {
        if (pos == null || expect == null) {
            return null;
        }
        PositionState actual = pos.getState();
        if (actual == expect) {
            return null;
        }
        // 已被本任务预锁（编排阶段加锁）视为满足：锁住的原状态才是真正的期望状态
        if (actual == PositionState.LOCKED && taskNo != null && taskNo.equals(pos.getLockedByTask())) {
            return null;
        }
        return new DispatchBlock(Cause.STATE_MISMATCH, code, null,
                String.format("%s状态暂不满足: %s 期望=%s 实际=%s",
                        role, code, expect.getDesc(), actual.getDesc()));
    }

    public boolean isEnabled() {
        return enabled;
    }
}
