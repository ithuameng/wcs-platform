package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.kernel.port.AgvClassResolver;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.model.TaskStep;
import com.warehouse.wcs.spi.PositionPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 多段编排器（P3-1）——把"段模板列表"编译为一个 {@link TaskPlan}。
 *
 * <p><b>为什么需要它</b>：五个业务策略（入库/出库/补空架/移库/直搬）只按固定套路建步，
 * 跨车型链路（潜伏送空架 → 叉车取托盘 → 叉车入库）无处表达。模型层
 * {@code TaskStep.vehicleClass} 本来就是 per-step 字段，缺的只是编排。</p>
 *
 * <p><b>零执行链路改动</b>：本类只产出标准的 {@code TaskStep} 序列（每段一个 stepNo），
 * 段间推进完全复用 {@code StepExecutor} 现有 advance 链
 * （{@code submit(nextStep.getVehicleClass(), nextStep)}），段间失败走 P2 异常治理，
 * 不新增任何旁路。</p>
 *
 * <p><b>链条语义</b>（与现有 {@code buildMultiPointPlan} 一致，只是扩展到逐段车型）：</p>
 * <ul>
 *   <li>承载态由首段起点状态推导（或由 {@link SegmentSpec#getCarryState()} 显式指定），
 *       整条链同一语义；</li>
 *   <li>每段执行完成后源位变 FREE、目标位变承载态 —— 中间点即"交接点"，
 *       混车型正是靠交接点换车（不同品类的车只要都能在该点取放即可）；</li>
 *   <li>非车辆步骤（SIGNAL_WAIT）不产生位移，沿用链条当前点位，只消费 stepConfig；</li>
 *   <li>编排时一次性预锁链条上全部点位（首点=起始态、其余=FREE），
 *       其他任务无法在段间插入（{@code Position.casLock} 可重入，令牌均为 taskNo）。</li>
 * </ul>
 *
 * <p><b>失败即整体回滚</b>：任何一段校验/预锁/构建失败都调用
 * {@code rollbackPositionsByTaskNo(taskNo)} 并返回 {@code null}，
 * 失败原因写入 {@link OrchestrationFailureContext}。</p>
 *
 * @see SegmentSpec
 * @see DirectTaskPlanner#buildMultiPointPlan(String, List, List, String)
 */
@Component
public class MultiSegmentPlanBuilder {
    @Autowired
    private StepBuilder stepBuilder = StepBuilder.defaults();


    private static final Logger log = LoggerFactory.getLogger(MultiSegmentPlanBuilder.class);

    /** 未指定品类时的默认车辆品类（与多点任务一致） */
    public static final String DEFAULT_VEHICLE_CLASS = "CARRY";

    /** 默认任务类型文案 */
    public static final String DEFAULT_TASK_TYPE = "多段搬运";

    private final PositionPort positionService;
    private final OrchestrationFailureContext failureContext;

    /** AGV 车队配置（可选注入：按 robotId 推导车辆品类） */
    private AgvClassResolver agvFleetConfig;

    @Autowired(required = false)
    public void setAgvClassResolver(AgvClassResolver agvFleetConfig) {
        this.agvFleetConfig = agvFleetConfig;
    }

    @Autowired
    public MultiSegmentPlanBuilder(PositionPort positionService,
                                   OrchestrationFailureContext failureContext) {
        this.positionService = positionService;
        this.failureContext = failureContext;
    }

    /** 构建多段计划（默认任务类型） */
    public TaskPlan build(String taskNo, List<SegmentSpec> segments,
                          String defaultVehicleClass, String defaultRobotId) {
        return build(taskNo, DEFAULT_TASK_TYPE, segments, defaultVehicleClass, defaultRobotId);
    }

    /**
     * 构建多段计划。
     *
     * @param taskNo              任务号（同时作为全部点位的预锁令牌）
     * @param taskType            任务类型文案（为空取"多段搬运"）
     * @param segments            段模板列表（≥1，按序执行）
     * @param defaultVehicleClass 段未指定品类时的默认值（为空取 CARRY）
     * @param defaultRobotId      段未指定车辆时的默认车辆（为空则 RCS 按 robotTags 自主选车）
     * @return 任务计划；失败返回 null（原因见 {@code getLastFailureSummary()}）
     */
    public TaskPlan build(String taskNo, String taskType, List<SegmentSpec> segments,
                          String defaultVehicleClass, String defaultRobotId) {
        // ---------- 1. 段模板基础校验 ----------
        if (segments == null || segments.isEmpty()) {
            return fail("多段任务至少需要 1 个段模板");
        }
        int n = segments.size();

        String[] froms = new String[n];
        String[] tos = new String[n];
        StepKind[] kinds = new StepKind[n];
        List<String> points = new ArrayList<>(n + 1);
        String cursor = null;

        for (int i = 0; i < n; i++) {
            SegmentSpec seg = segments.get(i);
            int segNo = i + 1;
            if (seg == null) {
                return fail("第 " + segNo + " 段模板为空");
            }
            StepKind kind = seg.getStepKind() != null ? seg.getStepKind() : StepKind.VEHICLE_MOVE;
            boolean vehicleStep = kind == StepKind.VEHICLE_MOVE;

            String declaredFrom = trimToNull(seg.getFromPosition());
            String declaredTo = trimToNull(seg.getToPosition());

            String from;
            if (i == 0) {
                if (!vehicleStep) {
                    return fail("第 1 段必须为车辆搬运步骤（非车辆步骤需要一个已存在的承载点位）");
                }
                from = declaredFrom;
                if (from == null) {
                    return fail("第 1 段缺少起始位置（fromPosition）");
                }
                points.add(from);
            } else {
                from = declaredFrom != null ? declaredFrom : cursor;
                if (from == null || !from.equals(cursor)) {
                    return fail(String.format("段间不连续: 第 %d 段起点 %s 与第 %d 段终点 %s 不一致",
                            segNo, from, i, cursor));
                }
            }

            String to;
            if (vehicleStep) {
                to = declaredTo;
                if (to == null) {
                    return fail("第 " + segNo + " 段缺少目标位置（toPosition）");
                }
                if (to.equals(from)) {
                    return fail("第 " + segNo + " 段起点与终点相同: " + to);
                }
                if (points.contains(to)) {
                    return fail("多段任务位置点重复: " + to + "（同一点位只允许出现一次）");
                }
                points.add(to);
            } else {
                // 非车辆步骤不产生位移：终点沿用当前点位
                to = declaredTo != null ? declaredTo : from;
                if (!to.equals(from)) {
                    return fail(String.format("第 %d 段为非车辆步骤（%s），不能改变承载点位: %s → %s",
                            segNo, kind, from, to));
                }
            }

            froms[i] = from;
            tos[i] = to;
            kinds[i] = kind;
            cursor = to;
        }

        // ---------- 2. 逐段车辆品类解析：段指定车 > 全局指定车 > 段品类 > 全局品类 > CARRY ----------
        String[] vcs = new String[n];
        String[] robotIds = new String[n];
        for (int i = 0; i < n; i++) {
            SegmentSpec seg = segments.get(i);
            int segNo = i + 1;
            String robotId = trimToNull(seg.getRobotId());
            if (robotId == null) {
                robotId = trimToNull(defaultRobotId);
            }
            if (kinds[i] != StepKind.VEHICLE_MOVE) {
                // 非车辆步骤不占车
                robotIds[i] = null;
                vcs[i] = null;
                continue;
            }
            if (robotId != null) {
                String vc = agvFleetConfig != null ? agvFleetConfig.classOfAgv(robotId) : null;
                if (vc == null) {
                    return fail("第 " + segNo + " 段指定车辆不存在于车队配置: " + robotId);
                }
                robotIds[i] = robotId;
                vcs[i] = vc;
            } else {
                String vc = trimToNull(seg.getVehicleClass());
                if (vc == null) {
                    vc = trimToNull(defaultVehicleClass);
                }
                vcs[i] = vc != null ? vc.toUpperCase() : DEFAULT_VEHICLE_CLASS;
            }
        }

        // ---------- 3. 位置存在性 ----------
        List<Position> posList = new ArrayList<>(points.size());
        for (String code : points) {
            Position pos = positionService.getPosition(code);
            if (pos == null) {
                return fail("位置不存在: " + code);
            }
            posList.add(pos);
        }
        Position startPos = posList.get(0);

        // ---------- 4. 承载态推导（整条链同一语义） ----------
        PositionState startState = startPos.getState();
        PositionState carry = segments.get(0).getCarryState();
        if (carry == null) {
            if (startState == PositionState.HAS_RACK_GOODS) {
                carry = PositionState.HAS_RACK_GOODS;      // 带货搬运
            } else if (startState == PositionState.HAS_RACK) {
                carry = PositionState.HAS_RACK;            // 空架搬运
            } else {
                return fail("起点状态不可搬运: " + points.get(0) + " 当前="
                        + (startState != null ? startState.getDesc() : "未知"));
            }
        } else if (carry != PositionState.HAS_RACK && carry != PositionState.HAS_RACK_GOODS) {
            return fail("承载态非法: " + carry + "（只允许 HAS_RACK / HAS_RACK_GOODS）");
        }

        // ---------- 5. 逐段状态推导 + 区域校验 + 业务锁校验 ----------
        PositionState[] expectFroms = new PositionState[n];
        PositionState[] expectTos = new PositionState[n];
        PositionState[] afterFroms = new PositionState[n];
        PositionState[] afterTos = new PositionState[n];

        for (int i = 0; i < n; i++) {
            SegmentSpec seg = segments.get(i);
            int segNo = i + 1;
            boolean vehicleStep = kinds[i] == StepKind.VEHICLE_MOVE;

            Position fromPos = positionService.getPosition(froms[i]);
            Position toPos = positionService.getPosition(tos[i]);
            if (fromPos == null) {
                return fail("位置不存在: " + froms[i]);
            }
            if (toPos == null) {
                return fail("位置不存在: " + tos[i]);
            }

            PositionState ef = seg.getExpectFromState();
            PositionState et = seg.getExpectToState();
            PositionState af = seg.getAfterFromState();
            PositionState at = seg.getAfterToState();

            if (!vehicleStep) {
                // 非车辆步骤：默认不做任何状态变更（显式声明才落地）
                expectFroms[i] = ef;
                expectTos[i] = et;
                afterFroms[i] = af;
                afterTos[i] = at;
                continue;
            }

            if (ef == null) {
                ef = i == 0 ? startState : carry;
            }
            if (et == null) {
                et = PositionState.FREE;
            }
            if (af == null) {
                af = PositionState.FREE;      // 取走即清空
            }
            if (at == null) {
                at = carry;                   // 放下即承载
            }

            if (!fromPos.isStateAllowed(af)) {
                return fail(String.format("第 %d 段源位区域校验失败: %s(%s) 不允许 after=%s",
                        segNo, froms[i], fromPos.getZoneCode(), af.getDesc()));
            }
            if (!toPos.isStateAllowed(at)) {
                return fail(String.format("第 %d 段目标位区域校验失败: %s(%s) 不允许 after=%s",
                        segNo, tos[i], toPos.getZoneCode(), at.getDesc()));
            }
            if (fromPos.hasBusinessLock()) {
                return fail("第 " + segNo + " 段源位被业务锁占用: " + froms[i]
                        + "（" + fromPos.businessLockSummary() + "），请先释放该库位业务锁");
            }
            if (toPos.hasBusinessLock()) {
                return fail("第 " + segNo + " 段目标位被业务锁占用: " + tos[i]
                        + "（" + toPos.businessLockSummary() + "），请先释放该库位业务锁");
            }

            expectFroms[i] = ef;
            expectTos[i] = et;
            afterFroms[i] = af;
            afterTos[i] = at;
        }

        // ---------- 6. 预锁链条全部点位（首点=起始态、其余=FREE） ----------
        for (int i = 0; i < points.size(); i++) {
            PositionState expect = (i == 0) ? startState : PositionState.FREE;
            if (!positionService.lockPosition(points.get(i), expect, taskNo)) {
                positionService.rollbackPositionsByTaskNo(taskNo);
                Position p = posList.get(i);
                return fail(String.format("点位预锁失败: %s 期望=%s 实际=%s lockedBy=%s",
                        points.get(i), expect != null ? expect.getDesc() : "-",
                        p.getState() != null ? p.getState().getDesc() : "-", p.getLockedByTask()));
            }
        }

        // ---------- 7. 逐段构建标准 TaskStep（构建异常回滚全部预锁） ----------
        try {
            TaskPlan plan = new TaskPlan(taskNo);
            plan.setTaskType(taskType != null && !taskType.trim().isEmpty() ? taskType.trim() : DEFAULT_TASK_TYPE);
            plan.setFromCode(points.get(0));
            plan.setToCode(points.get(points.size() - 1));

            for (int i = 0; i < n; i++) {
                SegmentSpec seg = segments.get(i);
                boolean vehicleStep = kinds[i] == StepKind.VEHICLE_MOVE;
                String stepId = StepBuilder.generateStepId();

                // 车辆步骤才有 RCS 请求体；非车辆步骤由 stepConfig 描述（如 SIGNAL_WAIT）
                String requestData = vehicleStep
                        ? stepBuilder.buildRequestData(stepId, vcs[i], froms[i], tos[i],
                                seg.getMaxHeight(), robotIds[i])
                        : null;

                TaskStep step = new TaskStep(stepId, taskNo, i + 1, kinds[i], vcs[i], seg.getStepConfig(),
                        froms[i], tos[i],
                        expectFroms[i], expectTos[i], afterFroms[i], afterTos[i],
                        requestData, null, null, seg.getStorageAisleCode());
                if (robotIds[i] != null) {
                    step.setAssignedAgvId(robotIds[i]);
                }
                if (seg.getMaxHeight() != null) {
                    step.setMaxHeight(seg.getMaxHeight());
                }
                plan.addStep(step);
            }

            log.info("[多段] 编排成功: taskNo={}, 段数={}, 链条={}, 车型={}, 语义={}",
                    taskNo, n, String.join("→", points), String.join("|", nullSafeVehicleClasses(vcs)),
                    carry == PositionState.HAS_RACK_GOODS ? "带货" : "空架");
            return plan;
        } catch (Exception e) {
            positionService.rollbackPositionsByTaskNo(taskNo);
            log.error("[多段] 任务构建异常，已回滚全部预锁: taskNo={}", taskNo, e);
            return fail("多段任务构建异常: " + e.getMessage());
        }
    }

    private static List<String> nullSafeVehicleClasses(String[] vcs) {
        List<String> list = new ArrayList<>(vcs.length);
        for (String vc : vcs) {
            list.add(vc != null ? vc : "-");
        }
        return list;
    }

    private TaskPlan fail(String reason) {
        failureContext.setSingleFailureReason(reason);
        return null;
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
