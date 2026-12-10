package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepType;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * LIFO 倒库链规划器（P1）
 *
 * <p>输入“最终动作”（出库 / 移库 / 入库），输出带 chainNo / seqNo / stepRole 的步骤链。</p>
 *
 * <p>当前实现约定：</p>
 * <ul>
 *   <li>存储栈以 stackCode + depthIndex 识别，depthIndex 越大越靠外；</li>
 *   <li>接驳位强制与源位同层（layerNo），一层/二层各自闭环，不跨层倒库；</li>
 *   <li>接驳位按 DOCK 栈 depthIndex 从小到大放入，回迁按放入顺序逆序弹出（LIFO）；</li>
 *   <li>一层未显式配置 INBOUND_BUFFER / OUTBOUND_BUFFER 时按混合区处理：
 *       同一时间只允许一个方向的业务任务，规划器不做并发占用，交给上层编排控制；</li>
 *   <li>二层统一按存储区处理。</li>
 * </ul>
 *
 * <p>本类只负责“规划”，不负责任务下发与 AGV 执行。</p>
 */
@Component
public class LifoChainPlanner {

    private static final Logger log = LoggerFactory.getLogger(LifoChainPlanner.class);

    private final PositionService positionService;
    private final OrchestrationFailureContext failureContext;

    public LifoChainPlanner(PositionService positionService,
                            OrchestrationFailureContext failureContext) {
        this.positionService = positionService;
        this.failureContext = failureContext;
    }

    // ==================== 对外入口 ====================

    /**
     * 按方向编码分发规划（P2 建单接入入口）：
     * LIFO_OUTBOUND → planOutbound，LIFO_MOVE → planMove（toCode=目标栈编码），
     * LIFO_INBOUND → planInbound（toCode=目标栈编码）。
     *
     * @return 任务链计划；规划失败返回 null，原因见 {@link #getLastFailureSummary()}
     */
    public TaskPlan planByDirection(String directionCode, String taskNo, String fromCode, String toCode) {
        String code = directionCode == null ? "" : directionCode.trim().toUpperCase();
        switch (code) {
            case DirectionRegistry.LIFO_OUTBOUND:
                return planOutbound(taskNo, fromCode, toCode);
            case DirectionRegistry.LIFO_MOVE:
                return planMove(taskNo, fromCode, toCode);
            case DirectionRegistry.LIFO_INBOUND:
                return planInbound(taskNo, fromCode, toCode);
            default:
                return fail("未知 LIFO 方向: " + directionCode);
        }
    }

    /** 最近一次规划失败的汇总原因（供上层响应报文 / 日志使用） */
    public String getLastFailureSummary() {
        return failureContext.getLastFailureSummary();
    }

    /** 最近一次规划失败的结构化码（无码为 null；资源锁定类失败为 40901） */
    public Integer getLastFailureCode() {
        return failureContext.getLastFailureCode();
    }

    /**
     * 出库：源栈位 → 发货位 / 目标位。
     * 若源位外侧存在遮挡，则生成 REHANDLE_OUT → TARGET_MOVE → REHANDLE_BACK。
     */
    public TaskPlan planOutbound(String taskNo, String fromCode, String toCode) {
        Position from = requireLifoPosition(fromCode, "出库源位");
        if (from == null) return null;
        // 源位状态校验：FREE=无货无架无内容可出；LOCKED=被其他任务占用中
        if (from.getState() == PositionState.FREE) {
            return fail("出库源位为空（无货无架），无可出库内容: " + fromCode);
        }
        if (from.getState() == PositionState.LOCKED) {
            return failLocked("出库源位被其他任务锁定: " + fromCode);
        }
        if (toCode == null || toCode.isBlank()) {
            return fail("出库目标不能为空（发货位库位码或目标栈编码）");
        }

        // 目标解析：具体库位码 → 精确落点；栈编码 → 目标栈最外 FREE 空位（发货位同为地堆堆放时）
        String targetCode = resolveOutboundTarget(toCode, from.getStackCode());
        if (targetCode == null) return null;

        // 精确落点校验（栈编码路径在 resolveOutboundTarget 内已保证 FREE 且未锁）：
        // 占用位/锁定位不可作为落点，业务锁位不可占用
        Position resolvedTarget = positionService.getPosition(targetCode);
        if (resolvedTarget != null && resolvedTarget.getState() != PositionState.FREE) {
            return fail("出库目标位不可用（非空闲，当前 " + resolvedTarget.getState() + "）: " + targetCode);
        }
        if (resolvedTarget != null && resolvedTarget.hasBusinessLock()) {
            return fail("出库目标位存在业务锁: " + targetCode);
        }
        // 精确落点同样不允许与源同栈（同栈移动是移库语义）
        if (resolvedTarget != null && resolvedTarget.getStackCode() != null
                && resolvedTarget.getStackCode().equals(from.getStackCode())) {
            return fail("出库目标不能与源位同栈（同栈移动请用地堆移库）: " + targetCode);
        }

        List<Position> blockers = findBlockers(from);
        if (blockers.isEmpty()) {
            TaskPlan plan = newPlan(taskNo, "LIFO出库", fromCode, targetCode);
            TaskStep step = buildStep(taskNo, 1, taskNo, "TARGET_MOVE", StepType.CARRY,
                    fromCode, targetCode,
                    from.getState(), PositionState.FREE,
                    PositionState.FREE,
                    targetAfterState(positionService.getPosition(targetCode), from.getState()),
                    from.getAisleCode());
            plan.addStep(step);
            return plan;
        }

        // 接驳位选取排除目标位：目标是接驳位时，倒出支架绝不能占用即将接收目标货的位
        List<Position> docks = pickTransferPoints(from, blockers.size(), targetCode);
        if (docks.size() < blockers.size()) {
            return fail("同层接驳位不足：楼层=" + from.getLayerNo() + "，需要 "
                    + blockers.size() + " 个，实际 " + docks.size() + " 个");
        }

        List<Position> rehandleTargets = pickRehandleTargets(from, blockers);
        if (rehandleTargets.size() < blockers.size()) {
            return fail("回迁目标不足：栈内可用空位不足");
        }

        TaskPlan plan = newPlan(taskNo, "LIFO出库", fromCode, targetCode);
        int stepNo = 1;

        for (int i = 0; i < blockers.size(); i++) {
            Position blocker = blockers.get(i);
            Position dock = docks.get(i);
            plan.addStep(buildStep(taskNo, stepNo++, taskNo, "REHANDLE_OUT", StepType.CARRY,
                    blocker.getPositionCode(), dock.getPositionCode(),
                    blocker.getState(), PositionState.FREE,
                    PositionState.FREE,
                    blocker.getState(),
                    from.getAisleCode()));
        }

        Position targetPos = positionService.getPosition(targetCode);
        plan.addStep(buildStep(taskNo, stepNo++, taskNo, "TARGET_MOVE", StepType.CARRY,
                fromCode, targetCode,
                from.getState(), targetPos != null ? targetPos.getState() : null,
                PositionState.FREE,
                targetAfterState(targetPos, from.getState()),
                from.getAisleCode()));

        // DOCK 栈 LIFO：最后放入的接驳位先回迁；源栈按 depth 升序压实，两个序列独立推进
        int rehandleIndex = 0;
        for (int i = blockers.size() - 1; i >= 0; i--) {
            Position dock = docks.get(i);
            Position rehandleTarget = rehandleTargets.get(rehandleIndex++);
            plan.addStep(buildStep(taskNo, stepNo++, taskNo, "REHANDLE_BACK", StepType.CARRY,
                    dock.getPositionCode(), rehandleTarget.getPositionCode(),
                    blockerStateAfterMove(blockers.get(i)), PositionState.FREE,
                    PositionState.FREE,
                    // 回迁落点保留原状态：空架回迁仍是空架（HAS_RACK），
                    // 不能把空架归一成 HAS_RACK_GOODS（LIFO 链已显式放行 HAS_RACK）
                    blockerStateAfterMove(blockers.get(i)),
                    from.getAisleCode()));
        }

        return plan;
    }

    /**
     * 移库：源栈位 → 目标栈位。
     * 源端按出库规则解阻；目标端选择目标栈下一个可用空位。
     */
    public TaskPlan planMove(String taskNo, String fromCode, String toStackCode) {
        Position from = requireLifoPosition(fromCode, "移库源位");
        if (from == null) return null;
        // 源位状态校验：FREE=无货无架；LOCKED=被其他任务占用中
        if (from.getState() == PositionState.FREE) {
            return fail("移库源位为空（无货无架），无可移内容: " + fromCode);
        }
        if (from.getState() == PositionState.LOCKED) {
            return failLocked("移库源位被其他任务锁定: " + fromCode);
        }
        if (toStackCode == null || toStackCode.isBlank()) {
            return fail("移库目标栈不能为空");
        }
        if (toStackCode.equals(from.getStackCode())) {
            return fail("同栈移库暂不支持");
        }

        Position target = pickNextFreeDepth(toStackCode, fromCode);
        if (target == null) {
            return fail("目标栈无可入库位: " + toStackCode);
        }

        List<Position> blockers = findBlockers(from);
        if (blockers.isEmpty()) {
            TaskPlan plan = newPlan(taskNo, "LIFO移库", fromCode, target.getPositionCode());
            plan.addStep(buildStep(taskNo, 1, taskNo, "MOVE", StepType.CARRY,
                    fromCode, target.getPositionCode(),
                    from.getState(), PositionState.FREE,
                    PositionState.FREE,
                    payloadStateAfterMove(from.getState()),
                    from.getAisleCode()));
            return plan;
        }

        List<Position> docks = pickTransferPoints(from, blockers.size());
        if (docks.size() < blockers.size()) {
            return fail("同层接驳位不足：楼层=" + from.getLayerNo() + "，需要 "
                    + blockers.size() + " 个，实际 " + docks.size() + " 个");
        }
        List<Position> rehandleTargets = pickRehandleTargets(from, blockers);
        if (rehandleTargets.size() < blockers.size()) {
            return fail("回迁目标不足：栈内可用空位不足");
        }

        TaskPlan plan = newPlan(taskNo, "LIFO移库", fromCode, target.getPositionCode());
        int stepNo = 1;
        for (int i = 0; i < blockers.size(); i++) {
            Position blocker = blockers.get(i);
            Position dock = docks.get(i);
            plan.addStep(buildStep(taskNo, stepNo++, taskNo, "REHANDLE_OUT", StepType.CARRY,
                    blocker.getPositionCode(), dock.getPositionCode(),
                    blocker.getState(), PositionState.FREE,
                    PositionState.FREE,
                    blocker.getState(),
                    from.getAisleCode()));
        }

        plan.addStep(buildStep(taskNo, stepNo++, taskNo, "MOVE", StepType.CARRY,
                fromCode, target.getPositionCode(),
                from.getState(), PositionState.FREE,
                PositionState.FREE,
                payloadStateAfterMove(from.getState()),
                from.getAisleCode()));

        // DOCK 栈 LIFO：最后放入的接驳位先回迁；源栈按 depth 升序压实，两个序列独立推进
        int rehandleIndex = 0;
        for (int i = blockers.size() - 1; i >= 0; i--) {
            Position dock = docks.get(i);
            Position rehandleTarget = rehandleTargets.get(rehandleIndex++);
            plan.addStep(buildStep(taskNo, stepNo++, taskNo, "REHANDLE_BACK", StepType.CARRY,
                    dock.getPositionCode(), rehandleTarget.getPositionCode(),
                    blockerStateAfterMove(blockers.get(i)), PositionState.FREE,
                    PositionState.FREE,
                    // 回迁落点保留原状态：空架回迁仍是空架（HAS_RACK），
                    // 不能把空架归一成 HAS_RACK_GOODS（LIFO 链已显式放行 HAS_RACK）
                    blockerStateAfterMove(blockers.get(i)),
                    from.getAisleCode()));
        }
        return plan;
    }

    /**
     * 入库：来源位 → 目标栈下一个可用空位。
     */
    public TaskPlan planInbound(String taskNo, String fromCode, String toStackCode) {
        Position from = positionService.getPosition(fromCode);
        if (from == null) {
            return fail("入库来源位不存在: " + fromCode);
        }
        // 来源位被其他任务锁定：不可再从它取货（FREE 允许——支持"提前建单"，货物稍后到场）
        if (from.getState() == PositionState.LOCKED) {
            return failLocked("入库来源位被其他任务锁定: " + fromCode);
        }
        if (toStackCode == null || toStackCode.isBlank()) {
            return fail("入库目标栈不能为空");
        }
        // 来源位属于目标栈 = 同栈移动，入库语义不覆盖
        if (from.getStackCode() != null && from.getStackCode().equals(toStackCode)) {
            return fail("入库目标栈与来源位同栈（同栈移动请用地堆移库）: " + toStackCode);
        }

        Position target = pickNextFreeDepth(toStackCode, fromCode);
        if (target == null) {
            return fail("目标栈无可入库位: " + toStackCode);
        }

        List<Position> blockers = from.getStackCode() != null ? findBlockers(from) : List.of();
        TaskPlan plan = newPlan(taskNo, "LIFO入库", fromCode, target.getPositionCode());
        int stepNo = 1;

        if (blockers.isEmpty()) {
            plan.addStep(buildStep(taskNo, stepNo++, taskNo, "INBOUND", StepType.CARRY,
                    fromCode, target.getPositionCode(),
                    from.getState(), PositionState.FREE,
                    PositionState.FREE,
                    // 入库语义固定：货物进入存储区 = 有货。不能用源位账面状态推导——
                    // 提前建单场景（货物稍后到一层收货位）源位是 FREE，推导会错落 FREE
                    PositionState.HAS_RACK_GOODS,
                    from.getAisleCode()));
            return plan;
        }

        // 来源位（一层收货/发货栈位）外侧有遮挡：与出库/移库对称，先倒出遮挡再入库、完成后回迁
        List<Position> docks = pickTransferPoints(from, blockers.size());
        if (docks.size() < blockers.size()) {
            return fail("同层接驳位不足：楼层=" + from.getLayerNo() + "，需要 "
                    + blockers.size() + " 个，实际 " + docks.size() + " 个");
        }
        List<Position> rehandleTargets = pickRehandleTargets(from, blockers);
        if (rehandleTargets.size() < blockers.size()) {
            return fail("回迁目标不足：栈内可用空位不足");
        }

        for (int i = 0; i < blockers.size(); i++) {
            Position blocker = blockers.get(i);
            Position dock = docks.get(i);
            plan.addStep(buildStep(taskNo, stepNo++, taskNo, "REHANDLE_OUT", StepType.CARRY,
                    blocker.getPositionCode(), dock.getPositionCode(),
                    blocker.getState(), PositionState.FREE,
                    PositionState.FREE,
                    blocker.getState(),
                    from.getAisleCode()));
        }

        plan.addStep(buildStep(taskNo, stepNo++, taskNo, "INBOUND", StepType.CARRY,
                fromCode, target.getPositionCode(),
                from.getState(), PositionState.FREE,
                PositionState.FREE,
                PositionState.HAS_RACK_GOODS,
                from.getAisleCode()));

        // DOCK 栈 LIFO：最后放入的接驳位先回迁；源栈按 depth 升序压实，两个序列独立推进
        int rehandleIndex = 0;
        for (int i = blockers.size() - 1; i >= 0; i--) {
            Position dock = docks.get(i);
            Position rehandleTarget = rehandleTargets.get(rehandleIndex++);
            plan.addStep(buildStep(taskNo, stepNo++, taskNo, "REHANDLE_BACK", StepType.CARRY,
                    dock.getPositionCode(), rehandleTarget.getPositionCode(),
                    blockerStateAfterMove(blockers.get(i)), PositionState.FREE,
                    PositionState.FREE,
                    // 回迁落点保留原状态：空架回迁仍是空架（HAS_RACK）
                    blockerStateAfterMove(blockers.get(i)),
                    from.getAisleCode()));
        }
        return plan;
    }

    // ==================== 规划辅助 ====================

    /** 同栈内目标位外侧的非空库位（depthIndex 更大），按 depth DESC 排序。 */
    public List<Position> findBlockers(Position from) {
        if (from == null || from.getStackCode() == null || from.getDepthIndex() == null) {
            return List.of();
        }
        return positionsInStack(from.getStackCode()).stream()
                .filter(p -> p.getDepthIndex() != null)
                .filter(p -> p.getDepthIndex() > from.getDepthIndex())
                .filter(p -> p.getState() != PositionState.FREE)
                .sorted(Comparator.comparing(Position::getDepthIndex).reversed())
                .collect(Collectors.toList());
    }

    /** 选择同层接驳位：同层 DOCK 栈按 depthIndex 从小到大分配（不排除任何位）。 */
    public List<Position> pickTransferPoints(Position from, int count) {
        return pickTransferPoints(from, count, null);
    }

    /**
     * 选择同层接驳位（可排除指定位）：一层遮挡只用一层 DOCK，二层遮挡只用二层 DOCK。
     *
     * <p>同层内按栈分组，先同 lane、再按 stackCode 稳定排序；每个栈从最外可用深度
     * 由内向外连续取位，返回的列表就是支架放入顺序，回迁时必须逆序使用。</p>
     *
     * <p>{@code excludeCode} 用于出库目标就是接驳位的场景：该位按“已占用”参与深度计算，
     * 不会被倒出支架占用。</p>
     */
    public List<Position> pickTransferPoints(Position from, int count, String excludeCode) {
        if (from == null || count <= 0) return List.of();

        Map<String, List<Position>> dockStacks = new LinkedHashMap<>();
        for (Position p : positionService.getAllPositions().values()) {
            if (p.getZoneType() != ZoneType.DOCK) continue;
            // 源位楼层已知时强制同层；楼层未知（历史数据/null）才退化为全 DOCK 池
            if (from.getLayerNo() != null && !Objects.equals(p.getLayerNo(), from.getLayerNo())) continue;
            dockStacks.computeIfAbsent(dockStackKey(p), k -> new ArrayList<>()).add(p);
        }

        Comparator<Position> stackOrder = Comparator
                .comparing((Position p) -> !Objects.equals(p.getLayerNo(), from.getLayerNo()))
                .thenComparing(p -> !Objects.equals(p.getLaneCode(), from.getLaneCode()))
                .thenComparing(p -> p.getStackCode() == null || p.getStackCode().isBlank()
                        ? p.getPositionCode() : p.getStackCode());

        List<Position> result = new ArrayList<>();
        dockStacks.values().stream()
                .sorted((g1, g2) -> stackOrder.compare(g1.get(0), g2.get(0)))
                .forEach(group -> {
                    if (result.size() >= count) return;
                    int maxOccupied = 0;
                    for (Position p : group) {
                        // 占用/业务锁/目标位都视为已压货，决定本栈从哪个深度开始可用
                        if (p.getState() != PositionState.FREE || p.hasBusinessLock()
                                || p.getLockedByTask() != null || p.getPositionCode().equals(excludeCode)) {
                            maxOccupied = Math.max(maxOccupied, dockDepth(p));
                        }
                    }
                    final int firstAvailableDepth = maxOccupied + 1;
                    group.stream()
                            .filter(p -> p.getState() == PositionState.FREE)
                            .filter(p -> !p.hasBusinessLock())
                            .filter(p -> p.getLockedByTask() == null)
                            .filter(p -> !p.getPositionCode().equals(excludeCode))
                            .filter(p -> dockDepth(p) >= firstAvailableDepth)
                            .sorted(Comparator.comparingInt(LifoChainPlanner::dockDepth))
                            .forEach(p -> {
                                if (result.size() < count) result.add(p);
                            });
                });
        return result;
    }

    /** 无栈 DOCK 位退化为单槽位栈，保证老数据仍可用；有栈则按真实 stackCode 分组。 */
    private static String dockStackKey(Position p) {
        return p.getStackCode() == null || p.getStackCode().isBlank()
                ? "POSITION:" + p.getPositionCode() : p.getStackCode();
    }

    private static int dockDepth(Position p) {
        return p.getDepthIndex() == null ? 1 : p.getDepthIndex();
    }

    /**
     * 选择回迁落点：源栈按 depthIndex 从小到大压实，优先填满目标位腾出的最里层空位。
     *
     * <p>候选包含本次目标位（目标动作完成后腾空）、遮挡物原位置以及原有 FREE 空位；
     * 业务锁和他人任务锁定位跳过。返回顺序就是回迁落点的压实顺序（最里层优先）。</p>
     */
    public List<Position> pickRehandleTargets(Position from, List<Position> blockers) {
        if (from == null || from.getStackCode() == null || blockers.isEmpty()) {
            return List.of();
        }
        Set<String> blockerCodes = blockers.stream()
                .map(Position::getPositionCode)
                .collect(Collectors.toSet());

        return positionsInStack(from.getStackCode()).stream()
                .filter(p -> !p.hasBusinessLock())
                .filter(p -> p.getPositionCode().equals(from.getPositionCode())
                        || blockerCodes.contains(p.getPositionCode())
                        || (p.getState() == PositionState.FREE && p.getLockedByTask() == null))
                .sorted(Comparator.comparing(Position::getDepthIndex))
                .limit(blockers.size())
                .collect(Collectors.toList());
    }

    /** 目标栈“下一个可用空位”：从最深占用位向外找第一个 FREE。 */
    public Position pickNextFreeDepth(String stackCode, String excludeCode) {
        if (stackCode == null || stackCode.isBlank()) return null;
        List<Position> positions = positionsInStack(stackCode);
        if (positions.isEmpty()) return null;

        int maxOccupied = positions.stream()
                .filter(p -> p.getState() != PositionState.FREE)
                .filter(p -> !p.getPositionCode().equals(excludeCode))
                .mapToInt(Position::getDepthIndex)
                .max()
                .orElse(0);

        return positions.stream()
                .filter(p -> p.getState() == PositionState.FREE)
                .filter(p -> !p.hasBusinessLock())
                .filter(p -> !p.getPositionCode().equals(excludeCode))
                .filter(p -> p.getDepthIndex() > maxOccupied)
                .min(Comparator.comparing(Position::getDepthIndex))
                .orElse(null);
    }

    private List<Position> positionsInStack(String stackCode) {
        return positionService.getAllPositions().values().stream()
                .filter(p -> stackCode.equals(p.getStackCode()))
                .filter(p -> p.getDepthIndex() != null)
                .collect(Collectors.toList());
    }

    /**
     * 出库目标解析（发货位同为地堆堆放时支持栈编码）：
     * <ul>
     *   <li>{@code toCode} 是已存在的库位码 → 精确落点原样使用（保持既有语义）；</li>
     *   <li>否则视为目标栈编码 → 选栈内最外 FREE 且未锁定的空位。
     *       最外空位永远可达，不遮挡栈内已有支架，也不会被后续堆放埋住。</li>
     * </ul>
     *
     * @param fromStackCode 源位所属栈（目标不允许与源同栈，同栈移动是移库语义）
     * @return 目标库位码；解析失败返回 null（原因已写入 failureContext）
     */
    private String resolveOutboundTarget(String toCode, String fromStackCode) {
        if (positionService.getPosition(toCode) != null) {
            return toCode;
        }
        Position slot = positionsInStack(toCode).stream()
                .filter(p -> p.getState() == PositionState.FREE)
                .filter(p -> p.getLockedByTask() == null)
                .filter(p -> !p.hasBusinessLock())
                .max(Comparator.comparing(Position::getDepthIndex))
                .orElse(null);
        if (slot == null) {
            fail("出库目标栈不存在或无可用空位: " + toCode);
            return null;
        }
        if (slot.getStackCode().equals(fromStackCode)) {
            fail("出库目标不能与源位同栈（同栈移动请用地堆移库）: " + toCode);
            return null;
        }
        log.info("[LIFO规划] 出库目标按栈解析: {} → {} (栈={} depth={})",
                toCode, slot.getPositionCode(), slot.getStackCode(), slot.getDepthIndex());
        return slot.getPositionCode();
    }

    private Position requireLifoPosition(String code, String label) {
        Position pos = positionService.getPosition(code);
        if (pos == null) {
            fail(label + "不存在: " + code);
            return null;
        }
        if (pos.getStackCode() == null || pos.getDepthIndex() == null) {
            fail(label + "不是 LIFO 栈位: " + code);
            return null;
        }
        // 栈完整性：同一栈内 depthIndex 必须唯一（遮挡/回迁排序依赖深度严格可比较）
        Set<Integer> seen = new java.util.HashSet<>();
        for (Position p : positionsInStack(pos.getStackCode())) {
            if (!seen.add(p.getDepthIndex())) {
                fail("栈内深度重复，库位数据异常: stack=" + pos.getStackCode()
                        + ", depth=" + p.getDepthIndex());
                return null;
            }
        }
        return pos;
    }

    private TaskPlan newPlan(String taskNo, String taskType, String fromCode, String toCode) {
        TaskPlan plan = new TaskPlan(taskNo);
        plan.setChainNo(taskNo);
        plan.setTaskType(taskType);
        plan.setSource(TaskSource.SYSTEM);
        plan.setFromCode(fromCode);
        plan.setToCode(toCode);
        return plan;
    }

    private TaskStep buildStep(String taskNo, int stepNo, String chainNo, String stepRole,
                               StepType vehicleClass,
                               String from, String to,
                               PositionState expectFrom, PositionState expectTo,
                               PositionState afterFrom, PositionState afterTo,
                               String storageAisle) {
        String stepId = StepBuilder.generateStepId();
        // LIFO 链是 STORAGE 区 HAS_RACK 的唯一合法入口：显式放行，不改全局区域规则
        TaskStep step = StepBuilder.buildStep(positionService, stepId, taskNo, stepNo,
                vehicleClass, from, to,
                expectFrom, expectTo,
                afterFrom, afterTo,
                StepBuilder.buildRequestData(stepId, vehicleClass.name(), from, to),
                storageAisle, true);
        step.setChainNo(chainNo);
        step.setSeqNo(stepNo);
        step.setStepRole(stepRole);
        return step;
    }

    /**
     * 搬运后的载荷状态：空架保持 HAS_RACK，有货保持 HAS_RACK_GOODS。
     * LIFO 链显式放行 HAS_RACK，不能再把空架归一成“有货”。
     */
    private PositionState payloadStateAfterMove(PositionState sourceState) {
        if (sourceState == null || sourceState == PositionState.FREE) {
            return PositionState.FREE;
        }
        return sourceState;
    }

    private PositionState blockerStateAfterMove(Position blocker) {
        if (blocker == null || blocker.getState() == null) return PositionState.FREE;
        return blocker.getState();
    }

    private PositionState targetAfterState(Position targetPos, PositionState sourceState) {
        if (targetPos != null && targetPos.getZoneType() == ZoneType.STORAGE) {
            return payloadStateAfterMove(sourceState);
        }
        if (sourceState == null) return PositionState.FREE;
        return sourceState;
    }

    private TaskPlan fail(String reason) {
        log.warn("[LIFO规划] {}", reason);
        failureContext.setSingleFailureReason(reason);
        return null;
    }

    /**
     * 带结构化码的失败：资源被其他在途任务锁定（源位/目标位/入库来源位 LOCKED）。
     * <p>这类失败是"暂时不可用"而非永久失败，WMS 侧可据码自动重试而非人工干预。</p>
     */
    private TaskPlan failLocked(String reason) {
        log.warn("[LIFO规划] {}", reason);
        failureContext.setSingleFailure(reason, OrchestrationFailureContext.CODE_RESOURCE_LOCKED);
        return null;
    }
}
