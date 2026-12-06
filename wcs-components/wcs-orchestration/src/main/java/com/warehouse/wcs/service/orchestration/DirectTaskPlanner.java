package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.config.AgvFleetConfig;
import com.warehouse.wcs.constant.CommonConst;
import com.warehouse.wcs.model.*;
import com.warehouse.wcs.service.position.PositionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 指定车直连任务编排（Spring Bean）。
 *
 * <p>与策略链业务任务的区别：不经过策略链、不做业务区间校验、直接按 robotId
 * 精确派车，requestData 携带 robotId、不填 robotTags（指定车优先于 RCS
 * 自主分配开关）。</p>
 *
 * <p>包含两类任务：</p>
 * <ul>
 *   <li>点对点（P2P）：任意区域 A → B 单步直达</li>
 *   <li>多点（S4 路线B）：点位序列拆分为 n 段连续 VEHICLE_MOVE，段间同车</li>
 * </ul>
 */
@Component
public class DirectTaskPlanner {

    private static final Logger log = LoggerFactory.getLogger(DirectTaskPlanner.class);

    private final PositionService positionService;
    private final OrchestrationFailureContext failureContext;

    /** 多段编排引擎（P3-1）：逐段车型的多点任务复用同一引擎 */
    private final MultiSegmentPlanBuilder multiSegmentPlanBuilder;

    /** AGV 车队配置（可选注入：点对点指定车任务按 robotId 解析车辆类型） */
    private AgvFleetConfig agvFleetConfig;

    @Autowired(required = false)
    public void setAgvFleetConfig(AgvFleetConfig agvFleetConfig) {
        this.agvFleetConfig = agvFleetConfig;
    }

    @Autowired
    public DirectTaskPlanner(PositionService positionService,
                             OrchestrationFailureContext failureContext,
                             MultiSegmentPlanBuilder multiSegmentPlanBuilder) {
        this.positionService = positionService;
        this.failureContext = failureContext;
        this.multiSegmentPlanBuilder = multiSegmentPlanBuilder;
    }

    // ==================== 点对点指定车编排 ====================

    /**
     * 构建点对点指定车任务计划（任意区域 A → B，单步直达，指定车辆）。
     *
     * <p>用途：客户通过 WCS 指定某一台 AGV，将位置 A 的货架/货物搬到位置 B，
     * A/B 可为任意区域（STORAGE / 缓存区 / 接驳位 / ...），不受业务区间校验限制。</p>
     *
     * <p>与业务任务的区别：</p>
     * <ul>
     *   <li>不做区间校验：任意区域组合</li>
     *   <li>单步直达：不经过策略链、不选位、不换车接力</li>
     *   <li>指定车辆：由 robotId 决定执行车辆与步骤类型（LATENT/CARRY）</li>
     *   <li>状态推导：按源位当前状态自适应 —— 有货(HAS_RACK_GOODS)按带货搬运，
     *       空架(HAS_RACK)按空架搬运，其余状态拒绝</li>
     *   <li>requestData 直接携带 robotId（指定车优先于 RCS 自主分配开关）</li>
     * </ul>
     *
     * @param taskNo   任务号
     * @param fromCode 起点 A
     * @param toCode   终点 B
     * @param robotId  指定执行车辆 ID（必须存在于车队配置）
     * @return 任务计划；失败返回 null（通过 getLastFailureReasons 查询原因）
     */
    public TaskPlan buildP2PPlan(String taskNo, String fromCode, String toCode, String robotId) {
        // 0. 基础校验
        if (fromCode == null || fromCode.isEmpty() || toCode == null || toCode.isEmpty()) {
            failureContext.setSingleFailureReason("起止位置不能为空");
            return null;
        }
        if (fromCode.equals(toCode)) {
            failureContext.setSingleFailureReason("起点和终点不能相同: " + fromCode);
            return null;
        }
        if (robotId == null || robotId.isEmpty()) {
            failureContext.setSingleFailureReason("未指定执行车辆 robotId");
            return null;
        }

        // 1. 指定车辆存在性 + 车辆品类推导（S1 品类配置化：支持任意品类，不再限定潜伏/搬运）
        String vehicleClass = agvFleetConfig != null ? agvFleetConfig.classOfAgv(robotId) : null;
        if (vehicleClass == null) {
            failureContext.setSingleFailureReason("指定车辆不存在于车队配置: " + robotId);
            return null;
        }

        // 2. 位置存在性
        Position fromPos = positionService.getPosition(fromCode);
        Position toPos = positionService.getPosition(toCode);
        if (fromPos == null || toPos == null) {
            failureContext.setSingleFailureReason("位置不存在: from=" + fromCode + ", to=" + toCode);
            return null;
        }

        // 3. 锁定竞争校验（防两任务同时预锁同一位置）
        if (fromPos.getLockedByTask() != null && !fromPos.getLockedByTask().equals(taskNo)) {
            failureContext.setSingleFailureReason("源位已被其他任务锁定: " + fromCode);
            return null;
        }
        if (toPos.getLockedByTask() != null && !toPos.getLockedByTask().equals(taskNo)) {
            failureContext.setSingleFailureReason("目标位已被其他任务锁定: " + toCode);
            return null;
        }

        // 4. 状态推导（按源位当前状态自适应）
        PositionState srcState = fromPos.getState();
        PositionState expectFrom, afterFrom, afterTo;
        String label;
        if (srcState == PositionState.HAS_RACK_GOODS) {
            // 带货搬运：货架+货物整体搬走，源位变 FREE，目标位放货
            expectFrom = PositionState.HAS_RACK_GOODS;
            afterFrom = PositionState.FREE;
            afterTo = PositionState.HAS_RACK_GOODS;
            label = "点对点搬运(带货)";
        } else if (srcState == PositionState.HAS_RACK) {
            // 空架搬运：空架搬走，源位变 FREE，目标位放空架
            expectFrom = PositionState.HAS_RACK;
            afterFrom = PositionState.FREE;
            afterTo = PositionState.HAS_RACK;
            label = "点对点搬运(空架)";
        } else {
            failureContext.setSingleFailureReason(
                    "源位状态不可搬运: " + fromCode + " 当前=" + (srcState != null ? srcState.getDesc() : "未知"));
            return null;
        }

        // 目标位期望：接收方须为空（FREE）
        PositionState expectTo = PositionState.FREE;
        if (toPos.getState() != expectTo) {
            failureContext.setSingleFailureReason(String.format(
                    "目标位状态不满足: %s 期望=%s 实际=%s",
                    toCode, expectTo.getDesc(), toPos.getState().getDesc()));
            return null;
        }

        // 5. zone-aware 状态合法性校验（如 STORAGE 区默认禁止 HAS_RACK）
        if (!PositionState.isValidForZone(afterFrom, fromPos.getZoneType())) {
            failureContext.setSingleFailureReason(String.format(
                    "源位区域校验失败: %s(%s) 不允许 after=%s",
                    fromCode, fromPos.getZoneCode(), afterFrom.getDesc()));
            return null;
        }
        if (!PositionState.isValidForZone(afterTo, toPos.getZoneType())) {
            failureContext.setSingleFailureReason(String.format(
                    "目标位区域校验失败: %s(%s) 不允许 after=%s",
                    toCode, toPos.getZoneCode(), afterTo.getDesc()));
            return null;
        }

        // 5.5 业务锁校验（P4-3）：业务锁不改变库位状态，casLock 只会报"状态不符"，
        //     预锁前直接拦下并给出可读原因（HOLD 人工挂起 / QC 质检扣留 / ISOLATION 隔离）
        if (fromPos.hasBusinessLock()) {
            failureContext.setSingleFailureReason("源位被业务锁占用: " + fromCode
                    + "（" + fromPos.businessLockSummary() + "），请先释放该库位业务锁");
            return null;
        }
        if (toPos.hasBusinessLock()) {
            failureContext.setSingleFailureReason("目标位被业务锁占用: " + toCode
                    + "（" + toPos.businessLockSummary() + "），请先释放该库位业务锁");
            return null;
        }

        // 6. CAS 预锁源/目标位
        if (!positionService.lockPosition(fromCode, expectFrom, taskNo)) {
            failureContext.setSingleFailureReason("源位预锁失败: " + fromCode + " 期望=" + expectFrom.getDesc());
            return null;
        }
        if (!positionService.lockPosition(toCode, expectTo, taskNo)) {
            positionService.unlockPosition(fromCode, expectFrom, taskNo);
            failureContext.setSingleFailureReason("目标位预锁失败: " + toCode + " 期望=" + expectTo.getDesc());
            return null;
        }

        // 7. 构建单步计划（构建异常时回滚预锁）
        try {
            String stepId = StepBuilder.generateStepId();
            // 指定车：requestData 写入 robotId、不填 robotTags（指定车优先于 rcs-assign 开关，RCS 按 robotId 精确派发）
            // 注意：stepId 必须与 requestData.batchNumber 一致 —— RCS 回调按 batchNumber 匹配，
            //       pendingSteps 按 step.getStepId() 索引，两者不一致将导致回调无法匹配（任务卡 EXECUTING、取消被拒）
            String requestData = StepBuilder.buildRequestData(stepId, vehicleClass, fromCode, toCode, null, robotId);

            TaskStep step = new TaskStep(stepId, taskNo, 1, StepKind.VEHICLE_MOVE, vehicleClass, null,
                    fromCode, toCode,
                    expectFrom, expectTo, afterFrom, afterTo,
                    requestData, null, null, null);
            step.setAssignedAgvId(robotId);

            TaskPlan plan = new TaskPlan(taskNo);
            plan.setTaskType(label);
            plan.setFromCode(fromCode);
            plan.setToCode(toCode);
            plan.addStep(step);

            log.info("[P2P] 点对点指定车任务编排成功: taskNo={}, {} → {}, agv={}, {} → {}",
                    taskNo, fromCode, toCode, robotId, afterFrom.getDesc(), afterTo.getDesc());
            return plan;
        } catch (Exception e) {
            positionService.unlockPosition(fromCode, expectFrom, taskNo);
            positionService.unlockPosition(toCode, expectTo, taskNo);
            log.error("[P2P] 点对点任务构建异常，已回滚预锁: taskNo={}", taskNo, e);
            failureContext.setSingleFailureReason("点对点任务构建异常: " + e.getMessage());
            return null;
        }
    }

    // ==================== 多点任务（S4 路线B：WCS 侧拆分下发） ====================

    /**
     * 构建多点任务计划（S4 路线B）：
     * 点位序列 P0→P1→…→Pn 拆分为 n 段连续 VEHICLE_MOVE 步骤（每段一次真实搬运，
     * 中间点段间落地再取起），同属一个 TaskPlan，前段完成由现有 advance 链自动投递下段。
     *
     * <p>设计要点：</p>
     * <ul>
     *   <li>段=标准 VEHICLE_MOVE 步骤：重试/强制完成/取消/断点恢复/历史展示全部复用
     *       现有机制，零新增运行时语义</li>
     *   <li>编排时预锁全部点位（起点=携带态、其余=FREE）：段间中间点保持被本任务锁定，
     *       其他任务无法抢占（Position.casLock 可重入，lockToken 均为 taskNo）</li>
     *   <li>携带态自适应起点状态：HAS_RACK_GOODS=带货 / HAS_RACK=空架，整条链同一语义</li>
     *   <li>robotId 可选：指定车时每段 requestData 携带 robotId，RCS 段间派同一台车；
     *       不指定则每段由 RCS 按品类自主选车（B 路线固有限制：段间可能换车）</li>
     * </ul>
     *
     * @param vehicleClass 车辆品类（大小写不敏感）；robotId 非空时以车队配置推导为准，
     *                     两者均空时默认 CARRY
     * @return 任务计划；失败返回 null（通过 getLastFailureReasons 查询原因）
     */
    public TaskPlan buildMultiPointPlan(String taskNo, List<String> waypoints,
                                        String vehicleClass, String robotId) {
        // 1. 入参校验
        if (waypoints == null || waypoints.size() < 2) {
            failureContext.setSingleFailureReason("多点任务至少需要 2 个位置点");
            return null;
        }
        List<String> points = new ArrayList<>();
        for (String p : waypoints) {
            if (p == null || p.trim().isEmpty()) {
                failureContext.setSingleFailureReason("多点任务存在空位置点");
                return null;
            }
            String code = p.trim();
            if (points.contains(code)) {
                failureContext.setSingleFailureReason(
                        "多点任务位置点重复: " + code + "（同一点位只允许出现一次）");
                return null;
            }
            points.add(code);
        }

        // 2. 车辆品类推导：指定车 > 显式品类 > 默认 CARRY
        String vc;
        if (robotId != null && !robotId.isEmpty()) {
            vc = agvFleetConfig != null ? agvFleetConfig.classOfAgv(robotId) : null;
            if (vc == null) {
                failureContext.setSingleFailureReason("指定车辆不存在于车队配置: " + robotId);
                return null;
            }
        } else {
            vc = (vehicleClass != null && !vehicleClass.trim().isEmpty())
                    ? vehicleClass.trim().toUpperCase() : "CARRY";
        }

        // 3. 位置存在性 + 携带态推导（自适应起点状态，整条链同一语义）
        List<Position> posList = new ArrayList<>(points.size());
        for (String code : points) {
            Position pos = positionService.getPosition(code);
            if (pos == null) {
                failureContext.setSingleFailureReason("位置不存在: " + code);
                return null;
            }
            posList.add(pos);
        }

        PositionState srcState = posList.get(0).getState();
        final PositionState carry;
        if (srcState == PositionState.HAS_RACK_GOODS) {
            carry = PositionState.HAS_RACK_GOODS;   // 带货搬运
        } else if (srcState == PositionState.HAS_RACK) {
            carry = PositionState.HAS_RACK;         // 空架搬运
        } else {
            failureContext.setSingleFailureReason(
                    "起点状态不可搬运: " + points.get(0) + " 当前="
                            + (srcState != null ? srcState.getDesc() : "未知"));
            return null;
        }

        // 4. zone 合法性校验（after 状态 × 点位区域）：起点变 FREE，其余点段间承载携带态
        for (int i = 0; i < points.size(); i++) {
            PositionState after = (i == 0) ? PositionState.FREE : carry;
            if (!PositionState.isValidForZone(after, posList.get(i).getZoneType())) {
                failureContext.setSingleFailureReason(String.format(
                        "点位区域校验失败: %s(%s) 不允许 after=%s（多点链该点段间需承载 %s）",
                        points.get(i), posList.get(i).getZoneCode(), after.getDesc(), carry.getDesc()));
                return null;
            }
        }

        // 5. 预锁全部点位：起点=srcState，其余=FREE（CAS 失败即整体失败，按 taskNo 回滚）
        for (int i = 0; i < points.size(); i++) {
            PositionState expect = (i == 0) ? srcState : PositionState.FREE;
            if (!positionService.lockPosition(points.get(i), expect, taskNo)) {
                positionService.rollbackPositionsByTaskNo(taskNo);
                failureContext.setSingleFailureReason(String.format(
                        "点位预锁失败: %s 期望=%s 实际=%s lockedBy=%s",
                        points.get(i), expect.getDesc(),
                        posList.get(i).getState().getDesc(), posList.get(i).getLockedByTask()));
                return null;
            }
        }

        // 6. 拆分构建 n-1 段 VEHICLE_MOVE（构建异常回滚全部预锁）
        try {
            TaskPlan plan = new TaskPlan(taskNo);
            plan.setTaskType("多点搬运");
            plan.setFromCode(points.get(0));
            plan.setToCode(points.get(points.size() - 1));

            int segments = points.size() - 1;
            for (int j = 1; j <= segments; j++) {
                String from = points.get(j - 1);
                String to = points.get(j);
                // 段语义：起点段取走（expect=srcState→after FREE），中间段接力
                // （from 段间已承载 carry），末段落定 carry
                PositionState expectFrom = (j == 1) ? srcState : carry;
                PositionState expectTo = PositionState.FREE;
                PositionState afterFrom = PositionState.FREE;
                PositionState afterTo = carry;

                String stepId = StepBuilder.generateStepId();
                // 指定车：每段 requestData 携带 robotId（RCS 段间派同一台车）；
                // stepId 与 requestData.batchNumber 一致（RCS 回调按 batchNumber 匹配，同 P2P 约束）
                String requestData = StepBuilder.buildRequestData(stepId, vc, from, to, null, robotId);

                TaskStep step = new TaskStep(stepId, taskNo, j, StepKind.VEHICLE_MOVE, vc, null,
                        from, to,
                        expectFrom, expectTo, afterFrom, afterTo,
                        requestData, null, null, null);
                if (robotId != null && !robotId.isEmpty()) {
                    step.setAssignedAgvId(robotId);
                }
                plan.addStep(step);
            }

            log.info("[多点] 任务编排成功: taskNo={}, 点位={}, 拆分 {} 段, 品类={}, robotId={}, 语义={}",
                    taskNo, String.join("→", points), segments, vc,
                    robotId != null ? robotId : "(RCS 自主)", carry == PositionState.HAS_RACK_GOODS ? "带货" : "空架");
            return plan;
        } catch (Exception e) {
            positionService.rollbackPositionsByTaskNo(taskNo);
            log.error("[多点] 任务构建异常，已回滚全部预锁: taskNo={}", taskNo, e);
            failureContext.setSingleFailureReason("多点任务构建异常: " + e.getMessage());
            return null;
        }
    }

    /**
     * 构建多点任务计划（P3-2：逐段车型扩展）。
     *
     * <p>与 {@link #buildMultiPointPlan(String, List, String, String)} 语义完全一致
     * （同样的点位校验、承载态推导、预锁与拆段规则），区别只在于每段可以指定不同
     * 车辆品类 —— 用于"潜伏段 + 叉车段"这类混车型多点链路。</p>
     *
     * <p>{@code segmentVehicleClasses} 支持两种长度：</p>
     * <ul>
     *   <li>空 / 长度为 1：所有段统一使用该品类（等价于旧签名）；</li>
     *   <li>长度 = 段数（waypoints.size() - 1）：逐段指定。</li>
     * </ul>
     * <p>全空品类回落到 CARRY；{@code robotId} 非空时按车队配置推导品类（指定车优先）。</p>
     */
    public TaskPlan buildMultiPointPlan(String taskNo, List<String> waypoints,
                                        List<String> segmentVehicleClasses, String robotId) {
        if (waypoints == null || waypoints.size() < 2) {
            failureContext.setSingleFailureReason("多点任务至少需要 2 个位置点");
            return null;
        }
        int segCount = waypoints.size() - 1;
        List<String> vcList = segmentVehicleClasses != null ? segmentVehicleClasses : Collections.emptyList();
        if (!vcList.isEmpty() && vcList.size() != 1 && vcList.size() != segCount) {
            failureContext.setSingleFailureReason(String.format(
                    "逐段车型数量非法: 需要 1 或 %d 个（对应 %d 个点位），实际 %d 个",
                    segCount, waypoints.size(), vcList.size()));
            return null;
        }

        List<SegmentSpec> segments = new ArrayList<>(segCount);
        for (int j = 0; j < segCount; j++) {
            String vc = null;
            if (!vcList.isEmpty()) {
                vc = vcList.size() == 1 ? vcList.get(0) : vcList.get(j);
            }
            segments.add(SegmentSpec.move(vc, waypoints.get(j), waypoints.get(j + 1)));
        }
        return multiSegmentPlanBuilder.build(taskNo, "多点搬运", segments, "CARRY", robotId);
    }

    // ==================== 原语任务编排（AGV_MOVE / AGV_LOAD / AGV_UNLOAD） ====================

    /**
     * 构建原语任务计划：单步下发 RCS 原语动作（MOVE 移动 / LOAD 取货 / UNLOAD 卸货）。
     *
     * <p>与 P2P 的区别：requestData 不带 sourceCode（RCS 原语动作无起点语义），
     * 且 robotId 必填（原语动作必须指定车辆，不走 robotTags 自主选车）。</p>
     *
     * <p>三种语义的库位记账：</p>
     * <ul>
     *   <li><b>MOVE（空车移动）</b>：纯车辆指令，不动任何库位账（无预锁、无状态变化），
     *       目标可以是任意点位（含非库位编码，如充电桩）；</li>
     *   <li><b>LOAD（到位取货）</b>：目标位须存在且有货（HAS_RACK / HAS_RACK_GOODS），
     *       CAS 预锁目标位；内部建模为 fromPosition=目标位 的单边步骤——复用取货链路
     *       （托盘码暂存到步骤、完成后目标位 → FREE 并清托盘码）；</li>
     *   <li><b>UNLOAD（车上卸货）</b>：目标位须存在且空闲，CAS 预锁；落架状态可选
     *       HAS_RACK（空架）/ HAS_RACK_GOODS（带货，可附 palletCode 记录托盘归属）。</li>
     * </ul>
     *
     * @param rcsType     RCS 原语类型（MOVE/LOAD/UNLOAD，大小写不敏感）
     * @param targetCode  目标点位（移动目的地 / 取货位 / 卸货位）
     * @param robotId     指定执行车辆 ID（必填）
     * @param unloadState 卸货落架状态（仅 UNLOAD 有效：HAS_RACK/HAS_RACK_GOODS，默认 HAS_RACK_GOODS）
     * @param palletCode  卸货托盘码（仅 UNLOAD + HAS_RACK_GOODS 有效，可选）
     * @return 任务计划；失败返回 null（通过 getLastFailureReasons 查询原因）
     */
    public TaskPlan buildPrimitivePlan(String taskNo, String rcsType, String targetCode,
                                       String robotId, String unloadState, String palletCode) {
        // 1. 原语类型校验
        String type = rcsType == null ? "" : rcsType.trim().toUpperCase(Locale.ROOT);
        boolean isMove = CommonConst.RCS_TYPE.MOVE.equals(type);
        boolean isLoad = CommonConst.RCS_TYPE.LOAD.equals(type);
        boolean isUnload = CommonConst.RCS_TYPE.UNLOAD.equals(type);
        if (!isMove && !isLoad && !isUnload) {
            failureContext.setSingleFailureReason(
                    "不支持的原语任务类型: " + rcsType + "（可选 MOVE/LOAD/UNLOAD）");
            return null;
        }

        // 2. robotId 必填 + 车辆存在性（品类推导同 P2P）
        if (robotId == null || robotId.isEmpty()) {
            failureContext.setSingleFailureReason("原语任务必须指定 robotId");
            return null;
        }
        String vehicleClass = agvFleetConfig != null ? agvFleetConfig.classOfAgv(robotId) : null;
        if (vehicleClass == null) {
            failureContext.setSingleFailureReason("指定车辆不存在于车队配置: " + robotId);
            return null;
        }

        // 3. 目标点位校验（MOVE 允许任意点位编码；LOAD/UNLOAD 必须是真实库位）
        if (targetCode == null || targetCode.trim().isEmpty()) {
            failureContext.setSingleFailureReason("目标位置不能为空");
            return null;
        }
        String target = targetCode.trim();
        Position targetPos = positionService.getPosition(target);

        try {
            String stepId = StepBuilder.generateStepId();
            // 原语请求体：batchNumber=stepId、type=原语类型、targetCode=目标点、
            // robotId 必填、无 sourceCode、无 robotTags（RCS 原语动作契约）
            String requestData = StepBuilder.buildPrimitiveRequestData(stepId, type, target, robotId);

            TaskStep step;
            String label;
            if (isMove) {
                // —— MOVE：纯车辆指令，不动库位账（expect/after 全空，完成链路自动跳过记账） ——
                // from/to 双写 target：t_task_step 两列 NOT NULL（SIGNAL_WAIT 同款先例）
                step = new TaskStep(stepId, taskNo, 1, StepKind.VEHICLE_MOVE, vehicleClass, null,
                        target, target, null, null, null, null,
                        requestData, null, null, null);
                label = "移动";
            } else if (isLoad) {
                // —— LOAD：目标位须有货，预锁后按取货链路收口（→FREE，托盘码暂存到步骤） ——
                if (targetPos == null) {
                    failureContext.setSingleFailureReason("目标位置不存在: " + target);
                    return null;
                }
                if (targetPos.hasBusinessLock()) {
                    failureContext.setSingleFailureReason("目标位被业务锁占用: " + target
                            + "（" + targetPos.businessLockSummary() + "），请先释放该库位业务锁");
                    return null;
                }
                PositionState cur = targetPos.getState();
                if (cur != PositionState.HAS_RACK && cur != PositionState.HAS_RACK_GOODS) {
                    failureContext.setSingleFailureReason(String.format(
                            "目标位状态不可取货: %s 期望=有货 实际=%s", target,
                            cur != null ? cur.getDesc() : "未知"));
                    return null;
                }
                if (!positionService.lockPosition(target, cur, taskNo)) {
                    failureContext.setSingleFailureReason("目标位预锁失败: " + target
                            + " 期望=" + cur.getDesc() + " lockedBy=" + targetPos.getLockedByTask());
                    return null;
                }
                // 内部建模为单边取货步骤：fromPosition=目标位（expectFrom=当前态 → afterFrom=FREE）；
                // to 双写 target：t_task_step 两列 NOT NULL（SIGNAL_WAIT 同款先例），
                // 记账安全——TO 释放块以 afterToState != null 为守卫，此处 afterTo=null 自动跳过
                step = new TaskStep(stepId, taskNo, 1, StepKind.VEHICLE_MOVE, vehicleClass, null,
                        target, target, cur, null, PositionState.FREE, null,
                        requestData, null, null, null);
                label = "取货";
            } else {
                // —— UNLOAD：目标位须空闲，预锁后按落架状态记账 ——
                if (targetPos == null) {
                    failureContext.setSingleFailureReason("目标位置不存在: " + target);
                    return null;
                }
                if (targetPos.hasBusinessLock()) {
                    failureContext.setSingleFailureReason("目标位被业务锁占用: " + target
                            + "（" + targetPos.businessLockSummary() + "），请先释放该库位业务锁");
                    return null;
                }
                if (targetPos.getState() != PositionState.FREE) {
                    failureContext.setSingleFailureReason(String.format(
                            "目标位状态不可卸货: %s 期望=空闲 实际=%s",
                            target, targetPos.getState().getDesc()));
                    return null;
                }
                PositionState afterTo = PositionState.HAS_RACK_GOODS;
                if (unloadState != null && !unloadState.trim().isEmpty()) {
                    try {
                        afterTo = PositionState.valueOf(unloadState.trim().toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException e) {
                        failureContext.setSingleFailureReason(
                                "卸货落架状态非法: " + unloadState + "（可选 HAS_RACK/HAS_RACK_GOODS）");
                        return null;
                    }
                }
                if (afterTo != PositionState.HAS_RACK && afterTo != PositionState.HAS_RACK_GOODS) {
                    failureContext.setSingleFailureReason(
                            "卸货落架状态只能是 HAS_RACK（空架）或 HAS_RACK_GOODS（带货）");
                    return null;
                }
                if (!PositionState.isValidForZone(afterTo, targetPos.getZoneType())) {
                    failureContext.setSingleFailureReason(String.format(
                            "目标位区域校验失败: %s(%s) 不允许 after=%s",
                            target, targetPos.getZoneCode(), afterTo.getDesc()));
                    return null;
                }
                if (!positionService.lockPosition(target, PositionState.FREE, taskNo)) {
                    failureContext.setSingleFailureReason("目标位预锁失败: " + target
                            + " 期望=空闲 lockedBy=" + targetPos.getLockedByTask());
                    return null;
                }
                // 单边列兜底：t_task_step.from/to_position 均为 NOT NULL（SIGNAL_WAIT 同款先例），
                // from 侧填 target 占位；记账安全——FROM 释放块以 afterFromState != null 为守卫，
                // 此处 afterFrom=null 自动跳过，不会触碰目标位账目
                step = new TaskStep(stepId, taskNo, 1, StepKind.VEHICLE_MOVE, vehicleClass, null,
                        target, target, null, PositionState.FREE, null, afterTo,
                        requestData, null, null, null);
                // 托盘码：completion 阶段 transferPalletCode 按 step.palletCode 直接写入目标位
                if (palletCode != null && !palletCode.trim().isEmpty()
                        && afterTo == PositionState.HAS_RACK_GOODS) {
                    step.setPalletCode(palletCode.trim());
                }
                label = "卸货";
            }
            step.setAssignedAgvId(robotId);

            TaskPlan plan = new TaskPlan(taskNo);
            plan.setTaskType(label);
            plan.setFromCode(isLoad ? target : null);
            plan.setToCode(target);
            plan.addStep(step);

            log.info("[原语] 任务编排成功: taskNo={}, type={}, target={}, agv={}, class={}",
                    taskNo, type, target, robotId, vehicleClass);
            return plan;
        } catch (Exception e) {
            // 构建异常：按 taskNo 回滚已预锁的位置（MOVE 无预锁，回滚为空操作）
            positionService.rollbackPositionsByTaskNo(taskNo);
            log.error("[原语] 任务构建异常，已回滚预锁: taskNo={}, type={}", taskNo, type, e);
            failureContext.setSingleFailureReason("原语任务构建异常: " + e.getMessage());
            return null;
        }
    }
}
