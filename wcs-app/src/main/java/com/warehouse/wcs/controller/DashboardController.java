package com.warehouse.wcs.controller;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.context.UserContext;
import com.warehouse.wcs.model.*;
import com.warehouse.wcs.queue.AgvTaskQueue;
import com.warehouse.wcs.service.position.LocationLockService;
import com.warehouse.wcs.service.position.LocationManageService;
import com.warehouse.wcs.service.position.UnownedLockChecker;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.pool.AccumulationTimer;
import com.warehouse.wcs.service.pool.ActiveChannelManager;
import com.warehouse.wcs.service.pool.OrderPoolService;
import com.warehouse.wcs.service.orchestration.OrderPoolOrchestrator;
import com.warehouse.wcs.service.replenish.AutoReplenishScheduler;
import com.warehouse.wcs.service.task.watchdog.StepTimeoutWatchdog;
import com.warehouse.wcs.service.task.StepExecutor;
import com.warehouse.wcs.service.task.TaskHistoryService;
import com.warehouse.wcs.service.task.TaskPlanStore;
import com.warehouse.wcs.service.task.step.StepKindDescriptor;
import com.warehouse.wcs.service.task.step.StepKindRegistry;
import com.warehouse.wcs.service.task.step.StepOps;
import com.warehouse.wcs.service.wms.ApiLogService;
import com.warehouse.wcs.service.wms.WmsTaskService;
import com.warehouse.wcs.service.wms.WmsCallbackService;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.spi.RcsInstance;
import com.warehouse.wcs.spi.RcsRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 运营监控台 REST 接口 — 供 HTML 前端（无显示服务器）访问。
 *
 * 路径前缀 /api/ops，与现有 /api/wms（WMS对接）、/api/scene（场景配置）等隔离，
 * 不影响任何已有配置页面与其后端接口。
 *
 * 接口清单：
 *   GET  /api/ops/tasks       当前活跃任务快照（含步骤）+ AGV 车队状态（任务监控页）
 *   GET  /api/ops/agv         AGV 车队忙闲 + 队列长度（控制面板）
 *   GET  /api/ops/locations   库位列表（可按区域/状态/巷道筛选 + 内存分页）
 *   GET  /api/ops/order-pool  蓄单池仪表盘快照
 *   GET  /api/ops/history     历史任务查询
 *   GET  /api/ops/logs        接口调用日志
 *   GET  /api/ops/callbacks   WMS 回调记录
 *   GET  /api/ops/control     控制面板状态（补空架开关/阈值/AGV/DB双写失败数）
 *   POST /api/ops/replenish   自动补空架启停开关
 */
@RestController
@RequestMapping("/api/ops")
public class DashboardController {

    private final TaskPlanStore taskPlanStore;
    private final AgvTaskQueue agvTaskQueue;
    private final PositionService positionService;
    private final OrderPoolService orderPoolService;
    private final OrderPoolOrchestrator orderPoolOrchestrator;
    private final AccumulationTimer accumulationTimer;
    private final ActiveChannelManager activeChannelManager;
    private final TaskHistoryService taskHistoryService;
    private final ApiLogService apiLogService;
    private final WmsTaskService wmsTaskService;
    private final WmsCallbackService wmsCallbackService;
    private final AutoReplenishScheduler autoReplenishScheduler;
    private final LocationManageService locationManageService;
    private final StepExecutor stepExecutor;
    private final UnownedLockChecker unownedLockChecker;
    private final StepKindRegistry stepKindRegistry;
    private final StepTimeoutWatchdog stepTimeoutWatchdog;
    private final LocationLockService locationLockService;

    private static final Logger log = LoggerFactory.getLogger(DashboardController.class);

    /** RCS 路由（实例来自 t_rcs_instance）：决定 AGV 车队面板显隐 */
    private final RcsRouter rcsRouter;

    public DashboardController(TaskPlanStore taskPlanStore,
                               AgvTaskQueue agvTaskQueue,
                               PositionService positionService,
                               OrderPoolService orderPoolService,
                               OrderPoolOrchestrator orderPoolOrchestrator,
                               AccumulationTimer accumulationTimer,
                               ActiveChannelManager activeChannelManager,
                               TaskHistoryService taskHistoryService,
                               ApiLogService apiLogService,
                               WmsTaskService wmsTaskService,
                               WmsCallbackService wmsCallbackService,
                               AutoReplenishScheduler autoReplenishScheduler,
                               LocationManageService locationManageService,
                               StepExecutor stepExecutor,
                               UnownedLockChecker unownedLockChecker,
                               StepKindRegistry stepKindRegistry,
                               StepTimeoutWatchdog stepTimeoutWatchdog,
                               LocationLockService locationLockService,
                               RcsRouter rcsRouter) {
        this.taskPlanStore = taskPlanStore;
        this.agvTaskQueue = agvTaskQueue;
        this.positionService = positionService;
        this.orderPoolService = orderPoolService;
        this.orderPoolOrchestrator = orderPoolOrchestrator;
        this.accumulationTimer = accumulationTimer;
        this.activeChannelManager = activeChannelManager;
        this.taskHistoryService = taskHistoryService;
        this.apiLogService = apiLogService;
        this.wmsTaskService = wmsTaskService;
        this.wmsCallbackService = wmsCallbackService;
        this.autoReplenishScheduler = autoReplenishScheduler;
        this.locationManageService = locationManageService;
        this.stepExecutor = stepExecutor;
        this.unownedLockChecker = unownedLockChecker;
        this.stepKindRegistry = stepKindRegistry;
        this.stepTimeoutWatchdog = stepTimeoutWatchdog;
        this.locationLockService = locationLockService;
        this.rcsRouter = rcsRouter;
    }

    /**
     * AGV 车队面板显隐：所有 RCS 实例均由其自主选车时才隐藏面板。
     * 配置源为 t_rcs_instance.rcs_assign（不再读已迁移的 rcs.rcs-assign yml key）。
     * 实例表为空时按 WCS 选车处理（返回 false，保守显示）。
     */
    private boolean resolveRcsAssign() {
        List<RcsInstance> instances = rcsRouter != null ? rcsRouter.instances() : Collections.emptyList();
        if (instances.isEmpty()) {
            return false;
        }
        return instances.stream().allMatch(RcsInstance::isRcsAssign);
    }

    // ==================== 任务监控 ====================

    @GetMapping("/tasks")
    public Map<String, Object> tasks() {
        List<Map<String, Object>> list = new ArrayList<>();
        Map<String, Optional<String>> owners = new HashMap<>();
        for (TaskPlan plan : taskPlanStore.getAllPlans()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("taskNo", plan.getTaskNo());
            m.put("chainNo", plan.getChainNo());
            m.put("taskType", plan.getTaskType());
            m.put("source", plan.getSource() != null ? plan.getSource().name() : null);
            m.put("fromCode", plan.getFromCode());
            m.put("toCode", plan.getToCode());
            m.put("totalSteps", plan.getTotalSteps());
            m.put("currentStepIndex", plan.getCurrentStepIndex());

            TaskStep current = plan.getCurrentStep();
            m.put("currentStepNo", current != null ? current.getStepNo() : null);

            int done = 0;
            List<Map<String, Object>> steps = new ArrayList<>();
            for (TaskStep s : plan.getAllSteps()) {
                StepStatus status = s.getStatus();
                if (status.isDone()) done++;
                Map<String, Object> sm = new LinkedHashMap<>();
                sm.put("stepNo", s.getStepNo());
                sm.put("stepId", s.getStepId());
                sm.put("chainNo", s.getChainNo());
                sm.put("seqNo", s.getSeqNo());
                sm.put("stepRole", s.getStepRole());
                sm.put("pickupCompleted", stepExecutor.isPickupCompleted(s.getStepId()));
                // S3：kind/vehicleClass 正交字段；stepType 为存量枚举视图（动态品类/非车步骤为 null）
                sm.put("kind", s.getKind().name());
                sm.put("kindDesc", s.getKind().getDesc());
                sm.put("vehicleClass", s.getVehicleClass());
                sm.put("stepType", s.getStepType() != null ? s.getStepType().name() : null);
                sm.put("stepTypeDesc", s.getStepType() != null ? s.getStepType().getDesc()
                        : (s.getVehicleClass() != null ? s.getVehicleClass() : s.getKind().getDesc()));
                sm.put("availableOps", availableOps(s.getKind()));
                sm.put("stepConfig", s.getStepConfig());
                sm.put("status", status.name());
                sm.put("from", s.getFromPosition());
                sm.put("to", s.getToPosition());
                sm.put("assignedAgvId", s.getAssignedAgvId());
                sm.put("storageAisleCode", s.getStorageAisleCode());
                sm.put("palletCode", s.getPalletCode());
                // 并行汇聚视图：同组步骤共享 parallelGroup 并按 branchNo 划分分支；串行步骤 group 为 null
                sm.put("parallelGroup", s.getParallelGroup());
                sm.put("branchNo", s.getBranchNo());
                String failReason = s.getFailReason();
                sm.put("failReason", failReason);
                DispatchBlock.Observation block = status.isBlocked() ? s.dispatchBlock() : null;
                // 重扫写入中或宿主覆写了 check 的返回值时，保留原文，不拼接不一致的证据。
                if (block != null && ("门禁拒绝: " + block.reason().message()).equals(failReason)) {
                    sm.put("dispatchBlock", blockView(block, owners));
                }
                sm.put("requestData", s.getRequestData());
                sm.put("responseData", s.getResponseData());
                // 补偿运行视图：该步骤正在执行反向搬运时非 null（compStepId/from/to/AGV状态）
                sm.put("compensation", stepExecutor.getCompensationView(s.getStepId()));
                steps.add(sm);
            }
            m.put("doneSteps", done);
            m.put("steps", steps);
            m.put("cancelRejectReason", wmsTaskService.getCancelRejectReason(plan));
            list.add(m);
        }
        // 按当前步骤号倒序，正在执行的排前
        list.sort(new Comparator<Map<String, Object>>() {
            public int compare(Map<String, Object> a, Map<String, Object> b) {
                Object ca = a.get("currentStepNo");
                Object cb = b.get("currentStepNo");
                if (ca == null && cb == null) return 0;
                if (ca == null) return 1;
                if (cb == null) return -1;
                return Integer.compare((Integer) cb, (Integer) ca);
            }
        });

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("tasks", list);
        resp.put("agv", buildAgvList());
        resp.put("rcsAssign", resolveRcsAssign());
        resp.put("generatedAt", System.currentTimeMillis());
        return resp;
    }

    /** 同一快照内每个库位只读一次内存持锁方，不重复调用门禁、设备或异常查询。 */
    private Map<String, Object> blockView(DispatchBlock.Observation block, Map<String, Optional<String>> owners) {
        DispatchBlock reason = block.reason();
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("cause", reason.cause().name());
        view.put("resource", reason.resource());
        view.put("since", block.since());
        view.put("checkedAt", block.checkedAt());
        if (reason.cause() == DispatchBlock.Cause.TASK_LOCK) {
            Optional<String> owner = owners.computeIfAbsent(reason.resource(),
                    code -> Optional.ofNullable(positionService.getPosition(code)).map(Position::getLockedByTask));
            view.put("ownerTaskNo", reason.ownerTaskNo());
            view.put("ownerConfirmed", owner.isPresent() && owner.get().equals(reason.ownerTaskNo()));
        }
        return view;
    }

    @GetMapping("/agv")
    public List<Map<String, Object>> agv() {
        return buildAgvList();
    }

    private List<Map<String, Object>> buildAgvList() {
        // 注意：RCS 自主分配模式（rcs-assign=true）下也返回车队配置，供前端点对点任务选车使用
        List<Map<String, Object>> list = new ArrayList<>();
        for (AgvTaskQueue.AgvStatus s : agvTaskQueue.getFleetStatus()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("agvId", s.agvId);
            m.put("type", s.getTypeLabel());
            m.put("busy", s.busy);
            m.put("queueSize", s.sharedQueueSize);
            list.add(m);
        }
        return list;
    }

    // ==================== 库位管理 ====================

    @GetMapping("/locations")
    public Map<String, Object> locations(@RequestParam(value = "zone", required = false) String zone,
                                         @RequestParam(value = "state", required = false) String state,
                                         @RequestParam(value = "aisle", required = false) String aisle,
                                         @RequestParam(value = "keyword", required = false) String keyword,
                                         @RequestParam(value = "page", defaultValue = "1") int page,
                                         @RequestParam(value = "size", defaultValue = "300") int size) {
        List<Map<String, Object>> all = buildLocationList(zone, state, aisle, keyword);
        int total = all.size();
        int from = Math.max(0, (page - 1) * size);
        int to = Math.min(total, from + size);
        List<Map<String, Object>> pageData = from < total ? all.subList(from, to) : new ArrayList<Map<String, Object>>();

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("total", total);
        resp.put("page", page);
        resp.put("size", size);
        resp.put("locations", pageData);
        return resp;
    }

    /**
     * 全量库位（不分页），供前端网格视图一次性加载全部库位。
     * 仍支持 zone/state/aisle/keyword 筛选。
     */
    @GetMapping("/locations/all")
    public Map<String, Object> locationsAll(@RequestParam(value = "zone", required = false) String zone,
                                            @RequestParam(value = "state", required = false) String state,
                                            @RequestParam(value = "aisle", required = false) String aisle,
                                            @RequestParam(value = "keyword", required = false) String keyword) {
        List<Map<String, Object>> all = buildLocationList(zone, state, aisle, keyword);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("total", all.size());
        resp.put("locations", all);
        return resp;
    }

    /** 按条件构建排序后的库位列表（分页接口与全量接口共用） */
    private List<Map<String, Object>> buildLocationList(String zone, String state, String aisle, String keyword) {
        List<Map<String, Object>> all = new ArrayList<>();
        for (Position p : positionService.getAllPositions().values()) {
            if (zone != null && !zone.isEmpty() && !zone.equals(p.getZoneCode())) continue;
            if (state != null && !state.isEmpty() && !state.equals(p.getState().name())) continue;
            if (aisle != null && !aisle.isEmpty() && !aisle.equals(p.getAisleCode())) continue;
            if (keyword != null && !keyword.isEmpty()
                    && !p.getPositionCode().contains(keyword)
                    && !(p.getLockedByTask() != null && p.getLockedByTask().contains(keyword))) continue;

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", p.getPositionCode());
            m.put("zone", p.getZoneCode());
            m.put("zoneDesc", p.getZoneType() != null ? p.getZoneType().getDesc() : p.getZoneCode());
            m.put("aisle", p.getAisleCode());
            m.put("row", p.getRowNo());
            m.put("column", p.getColumnNo());
            m.put("layer", p.getLayerNo());
            m.put("laneCode", p.getLaneCode());
            m.put("stackCode", p.getStackCode());
            m.put("depthIndex", p.getDepthIndex());
            m.put("state", p.getState().name());
            m.put("lockedByTask", p.getLockedByTask());
            PositionState preLockState = p.getPreLockState();
            m.put("preLockState", preLockState != null ? preLockState.name() : null);
            m.put("palletCode", p.getPalletCode());
            // 业务锁摘要（P4-3）：前端据此显示"质检扣留/人工挂起"徽章，
            // 与 state 无关 —— 被业务锁的库位状态可能仍是 FREE/HAS_RACK
            m.put("businessLock", p.businessLockSummary());
            all.add(m);
        }
        // 按编码排序
        all.sort(new Comparator<Map<String, Object>>() {
            public int compare(Map<String, Object> a, Map<String, Object> b) {
                return String.valueOf(a.get("code")).compareTo(String.valueOf(b.get("code")));
            }
        });
        return all;
    }

    // ============ 库位管理：批量生成 / 增 / 删 / 改 ============

    @PostMapping("/locations/batch-generate")
    public Map<String, Object> batchGenerateLocations(@RequestBody Map<String, Object> body) {
        try {
            return locationManageService.batchGenerate(body);
        } catch (Exception e) {
            return err("批量生成失败: " + e.getMessage());
        }
    }

    @PostMapping("/locations/batch-generate-preview")
    public Map<String, Object> previewGenerateLocations(@RequestBody Map<String, Object> body) {
        try {
            return locationManageService.previewGenerate(body);
        } catch (Exception e) {
            return err("预览失败: " + e.getMessage());
        }
    }

    @PostMapping("/locations/lifo-batch-generate")
    public Map<String, Object> batchGenerateLifoLocations(@RequestBody Map<String, Object> body) {
        try {
            return locationManageService.batchGenerateLifo(body);
        } catch (Exception e) {
            return err("LIFO 批量生成失败: " + e.getMessage());
        }
    }

    @PostMapping("/locations/lifo-batch-generate-preview")
    public Map<String, Object> previewGenerateLifoLocations(@RequestBody Map<String, Object> body) {
        try {
            return locationManageService.previewGenerateLifo(body);
        } catch (Exception e) {
            return err("LIFO 预览失败: " + e.getMessage());
        }
    }

    @PostMapping("/locations/lifo-repair-grid")
    public Map<String, Object> repairLifoGrid(@RequestBody Map<String, Object> body) {
        try {
            return locationManageService.repairLifoGridCoords(body);
        } catch (Exception e) {
            return err("LIFO 坐标修复失败: " + e.getMessage());
        }
    }

    /** 批量删除库位（锁定/业务锁库位自动跳过，返回删除明细） */
    @PostMapping("/locations/batch-delete")
    public Map<String, Object> batchDeleteLocations(@RequestBody Map<String, Object> body) {
        try {
            return locationManageService.batchDeleteLocations(body);
        } catch (Exception e) {
            return err("批量删除失败: " + e.getMessage());
        }
    }

    @PostMapping("/locations")
    public Map<String, Object> createLocation(@RequestBody Map<String, Object> body) {
        try {
            return locationManageService.createLocation(body);
        } catch (Exception e) {
            return err("新增失败: " + e.getMessage());
        }
    }

    @PutMapping("/locations/{code}")
    public Map<String, Object> updateLocation(@PathVariable("code") String code,
                                              @RequestBody Map<String, Object> body) {
        try {
            return locationManageService.updateLocation(code, body);
        } catch (Exception e) {
            return err("修改失败: " + e.getMessage());
        }
    }

    @DeleteMapping("/locations/{code}")
    public Map<String, Object> deleteLocation(@PathVariable("code") String code) {
        try {
            return locationManageService.deleteLocation(code);
        } catch (Exception e) {
            return err("删除失败: " + e.getMessage());
        }
    }

    /** JDK8 兼容的失败结果封装（Map.of 需 JDK9+） */
    private Map<String, Object> err(String message) {
        Map<String, Object> m = new HashMap<>();
        m.put("success", false);
        m.put("message", message);
        return m;
    }

    // ==================== 蓄单池 ====================

    @GetMapping("/order-pool")
    public Map<String, Object> orderPool() {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("currentSize", orderPoolService.getCurrentSize());
        resp.put("totalPooledCount", orderPoolService.getTotalPooledCount());
        resp.put("aisleCount", orderPoolService.getAisleCount());

        resp.put("counting", accumulationTimer.isCounting());
        resp.put("remainingSeconds", accumulationTimer.getRemainingSeconds());
        // 精确倒计时：剩余毫秒（前端据此换算出本地截止时刻，避免秒级取整造成的 ±1s 抖动）
        resp.put("remainingMillis", accumulationTimer.getRemainingMillis());
        resp.put("accumulationSeconds", accumulationTimer.getAccumulationSeconds());
        resp.put("timerEnabled", accumulationTimer.isEnabled());

        resp.put("maxActiveChannels", activeChannelManager.getMaxActiveChannels());
        resp.put("activeChannels", activeChannelManager.getActiveChannels());
        resp.put("silentChannels", activeChannelManager.getSilentChannels());

        // 编排器状态
        resp.put("poolEnabled", orderPoolOrchestrator.isEnabled());
        resp.put("orchestrating", orderPoolOrchestrator.isOrchestrating());
        resp.put("currentAisle", orderPoolOrchestrator.getCurrentAisle());
        // 正在编排的活跃巷道集合（maxActiveChannels>1 时为多个，GUI 展示完整列表）
        resp.put("activeAisles", orderPoolOrchestrator.getActiveAisles());
        resp.put("retryIntervalMs", orderPoolOrchestrator.getRetryIntervalMs());
        // 距下次编排重试的剩余毫秒（重试等待期间的精确倒计时基准，刷新页面不重置）
        resp.put("nextRetryRemainingMs", orderPoolOrchestrator.getNextRetryRemainingMs());
        // 是否处于重试节奏（失败后固定速率重试），前端据此稳定显示"重试中"，避免与"编排中"来回切换
        resp.put("retrying", orderPoolOrchestrator.isRetrying());

        // 巷道预热状态（GUI 展示预热目标巷道）
        resp.put("prewarmEnabled", orderPoolOrchestrator.isPrewarmEnabled());
        resp.put("pendingNextAisle", orderPoolOrchestrator.getPendingNextAisle());

        // 当前巷道活跃任务数（正在执行的 AGV 任务）
        String curAisle = orderPoolOrchestrator.getCurrentAisle();
        resp.put("currentAisleActiveTasks", curAisle != null ? orderPoolOrchestrator.getActiveTaskCount(curAisle) : 0);

        // 上一轮编排统计
        OrderPoolOrchestrator.OrchestrateStats stats = orderPoolOrchestrator.getLastStats();
        Map<String, Object> lastStats = new LinkedHashMap<>();
        lastStats.put("totalCount", stats.totalCount);
        lastStats.put("successCount", stats.successCount);
        lastStats.put("failCount", stats.failCount);
        lastStats.put("remainingCount", stats.remainingCount);
        lastStats.put("durationMs", stats.durationMs);
        resp.put("lastStats", lastStats);

        Map<String, Integer> statusCounts = new LinkedHashMap<>();
        for (Map.Entry<PooledOrder.OrderStatus, Integer> e : orderPoolService.getStatusCounts().entrySet()) {
            statusCounts.put(e.getKey().name(), e.getValue());
        }
        resp.put("statusCounts", statusCounts);

        List<Map<String, Object>> aisles = new ArrayList<>();
        for (Map.Entry<String, Integer> e : orderPoolService.getAisleOrderCounts()) {
            Map<String, Object> am = new LinkedHashMap<>();
            am.put("aisle", e.getKey());
            am.put("count", e.getValue());
            // 该巷道当前活跃任务数
            am.put("activeTasks", orderPoolOrchestrator.getActiveTaskCount(e.getKey()));
            aisles.add(am);
        }
        resp.put("aisles", aisles);

        List<Map<String, Object>> orders = new ArrayList<>();
        for (PooledOrder o : orderPoolService.getAllOrders()) {
            Map<String, Object> om = new LinkedHashMap<>();
            om.put("taskNo", o.getTaskNo());
            om.put("taskType", o.getTaskType());
            om.put("from", o.getFromCode());
            om.put("to", o.getToCode());
            om.put("aisle", o.getStorageAisleCode());
            om.put("priority", o.getPriority());
            om.put("status", o.getStatus().name());
            om.put("createTime", o.getCreateTime());
            om.put("failReason", o.getFailReason());
            orders.add(om);
        }
        resp.put("orders", orders);
        resp.put("generatedAt", System.currentTimeMillis());
        return resp;
    }

    // ==================== 蓄单池操作 ====================

    /** 取消单个订单 */
    @PostMapping("/order-pool/cancel")
    public Map<String, Object> cancelOrder(@RequestParam("taskNo") String taskNo) {
        try {
            // 委托统一取消入口：池内订单走 cancelPooledOrder（含 WMS 取消状态回执）
            return wmsTaskService.cancelTask(taskNo);
        } catch (Exception e) {
            return err("取消失败: " + e.getMessage());
        }
    }

    /** 清空蓄单池（订单 + 倒计时 + 通道管理器），并对 WMS 下发订单回执取消状态 */
    @PostMapping("/order-pool/clear")
    public Map<String, Object> clearPool() {
        try {
            List<PooledOrder> cleared = orderPoolService.clearAll();
            accumulationTimer.clear();
            // 复位编排器（清活跃巷道/任务记录/倒计时信号/通道管理器），立即回到待命状态
            orderPoolOrchestrator.resetForPoolClear();
            int notified = 0;
            for (PooledOrder order : cleared) {
                if (order.getSource() != TaskSource.WMS) {
                    continue; // 仅回执 WMS 下发任务（SYSTEM 来源 WMS 无感知）
                }
                if (taskPlanStore.exists(order.getTaskNo())) {
                    // 已生成任务计划并下发的订单不能直接回执取消，走统一取消链路
                    log.warn("[清空蓄单池] taskNo={} 已下发执行，跳过 CANCELLED 回执，请使用任务取消", order.getTaskNo());
                    continue;
                }
                wmsCallbackService.notifyPooledOrderStatus(
                        order.getTaskNo(), "CANCELLED", order.getSource(),
                        order.getTaskType(), order.getFromCode(), order.getToCode());
                notified++;
            }
            return ok("蓄单池已清空，移除订单 " + cleared.size() + " 条，已回执 WMS " + notified + " 条");
        } catch (Exception e) {
            return err("清空失败: " + e.getMessage());
        }
    }

    /** 立即编排（手动触发蓄单池编排） */
    @PostMapping("/order-pool/force-orchestrate")
    public Map<String, Object> forceOrchestrate() {
        try {
            orderPoolOrchestrator.forceOrchestrate();
            return ok("已触发立即编排");
        } catch (Exception e) {
            return err("立即编排失败: " + e.getMessage());
        }
    }

    // ==================== 历史 / 日志 / 回调 ====================

    @GetMapping("/history")
    public Map<String, Object> history(@RequestParam(value = "taskType", required = false) String taskType,
                                       @RequestParam(value = "status", required = false) String status,
                                       @RequestParam(value = "taskNo", required = false) String taskNo,
                                       @RequestParam(value = "fromCode", required = false) String fromCode,
                                       @RequestParam(value = "toCode", required = false) String toCode,
                                       @RequestParam(value = "startTime", required = false) String startTime,
                                       @RequestParam(value = "endTime", required = false) String endTime,
                                       @RequestParam(value = "limit", defaultValue = "200") int limit,
                                       @RequestParam(value = "includeRunning", defaultValue = "false") boolean includeRunning) {
        List<?> list = taskHistoryService.queryHistory(parseDayStart(startTime), parseDayEnd(endTime),
                taskType != null && !taskType.isEmpty() ? taskType : null,
                status != null && !status.isEmpty() ? status : null,
                taskNo != null && !taskNo.trim().isEmpty() ? taskNo.trim() : null,
                fromCode != null && !fromCode.trim().isEmpty() ? fromCode.trim() : null,
                toCode != null && !toCode.trim().isEmpty() ? toCode.trim() : null,
                limit, includeRunning);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("total", list.size());
        resp.put("history", list);
        return resp;
    }

    /**
     * 解析开始时间：兼容 "yyyy-MM-dd"（补 T00:00:00）与 "yyyy-MM-ddTHH:mm:ss"。
     * 格式非法时忽略该条件，避免前端传入异常值直接 500。
     */
    private static LocalDateTime parseDayStart(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        String v = s.trim();
        if (v.length() == 10) v = v + "T00:00:00";
        try {
            return LocalDateTime.parse(v);
        } catch (Exception e) {
            log.warn("历史任务查询 startTime 格式非法，已忽略: {}", s);
            return null;
        }
    }

    /**
     * 解析结束时间：兼容 "yyyy-MM-dd"（补 T23:59:59）与 "yyyy-MM-ddTHH:mm:ss"。
     */
    private static LocalDateTime parseDayEnd(String s) {
        if (s == null || s.trim().isEmpty()) return null;
        String v = s.trim();
        if (v.length() == 10) v = v + "T23:59:59";
        try {
            return LocalDateTime.parse(v);
        } catch (Exception e) {
            log.warn("历史任务查询 endTime 格式非法，已忽略: {}", s);
            return null;
        }
    }

    @GetMapping("/logs")
    public Map<String, Object> logs(@RequestParam(value = "startTime", required = false) String startTime,
                                    @RequestParam(value = "endTime", required = false) String endTime,
                                    @RequestParam(value = "success", required = false) Integer success,
                                    @RequestParam(value = "keyword", required = false) String keyword,
                                    @RequestParam(value = "apiDesc", required = false) String apiDesc,
                                    @RequestParam(value = "limit", defaultValue = "200") int limit) {
        LocalDateTime start = startTime != null && !startTime.isEmpty() ? LocalDateTime.parse(startTime) : null;
        LocalDateTime end = endTime != null && !endTime.isEmpty() ? LocalDateTime.parse(endTime) : null;
        List<?> list = apiLogService.query(start, end, success,
                keyword != null && !keyword.isEmpty() ? keyword : null,
                apiDesc != null && !apiDesc.isEmpty() ? apiDesc : null,
                limit);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("total", list.size());
        resp.put("logs", list);
        return resp;
    }

    @GetMapping("/callbacks")
    public Map<String, Object> callbacks(@RequestParam(value = "taskNo", required = false) String taskNo,
                                         @RequestParam(value = "status", required = false) String status,
                                         @RequestParam(value = "startTime", required = false) String startTime,
                                         @RequestParam(value = "endTime", required = false) String endTime,
                                         @RequestParam(value = "limit", defaultValue = "200") int limit) {
        LocalDateTime start = startTime != null && !startTime.isEmpty() ? LocalDateTime.parse(startTime) : null;
        LocalDateTime end = endTime != null && !endTime.isEmpty() ? LocalDateTime.parse(endTime) : null;
        List<?> list = wmsCallbackService.queryCallbacks(
                taskNo != null && !taskNo.trim().isEmpty() ? taskNo.trim() : null,
                status != null && !status.isEmpty() ? status : null,
                start, end, limit);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("total", list.size());
        resp.put("callbacks", list);
        return resp;
    }

    @PostMapping("/callbacks/{id}/retry")
    public Map<String, Object> retryCallback(@PathVariable Long id) {
        wmsCallbackService.resetRetry(id);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        return resp;
    }

    // ==================== 控制面板 ====================

    @GetMapping("/control")
    public Map<String, Object> control() {
        Map<String, Object> resp = new LinkedHashMap<>();
        Map<String, Object> replenish = new LinkedHashMap<>();
        replenish.put("enabled", autoReplenishScheduler.isEnabled());
        replenish.put("threshold", autoReplenishScheduler.getThreshold());
        replenish.put("intervalSec", autoReplenishScheduler.getIntervalSec());
        resp.put("replenish", replenish);
        resp.put("agv", buildAgvList());
        return resp;
    }

    @PostMapping("/replenish")
    public Map<String, Object> replenish(@RequestParam("enable") boolean enable) {
        autoReplenishScheduler.setEnabled(enable);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        resp.put("enabled", autoReplenishScheduler.isEnabled());
        return resp;
    }

    // ==================== 步骤手动操作（模拟 RCS 回调，便于无实车联调） ====================

    @PostMapping("/tasks/{stepId}/pickup")
    public Map<String, Object> manualPickup(@PathVariable("stepId") String stepId) {
        try {
            TaskStep step = taskPlanStore.findStepByStepId(stepId);
            if (step != null && step.getKind() != StepKind.VEHICLE_MOVE) {
                return err("非车辆步骤(" + step.getKind().getDesc() + ")无取货概念: " + stepId);
            }
            stepExecutor.handleRcsCallback(stepId, 3, 3);
            return ok("取货完成已提交: " + stepId);
        } catch (Exception e) {
            return err("取货完成失败: " + e.getMessage());
        }
    }

    /**
     * 手动完成步骤。
     * 非车辆步骤（SIGNAL_WAIT 等）：人工放行，走 runtime.forceComplete（挂起恢复/测试模拟）；
     * 车辆步骤 EXECUTING：模拟 RCS 完成回调；
     * 车辆步骤 FAILED：异常兜底，强制按「AGV 已送达」完成并推进任务（重试无效时使用）。
     */
    @PostMapping("/tasks/{stepId}/complete")
    public Map<String, Object> manualComplete(@PathVariable("stepId") String stepId) {
        try {
            TaskStep step = taskPlanStore.findStepByStepId(stepId);
            if (step == null) {
                return err("步骤不存在: " + stepId);
            }
            if (step.getKind() != StepKind.VEHICLE_MOVE) {
                if (!stepExecutor.forceCompleteKindStep(step)) {
                    return err("非车辆步骤人工放行失败: 当前状态=" + step.getStatus().getDesc()
                            + "（仅 EXECUTING/FAILED/SUSPENDED 受理），且需 feature.step-runtime.enabled=true");
                }
                return ok("非车辆步骤已人工放行: " + stepId);
            }
            if (step.getStatus().isFailed()) {
                if (!stepExecutor.forceCompleteFailedStep(step)) {
                    return err("强制完成失败: 步骤状态为 " + step.getStatus() + "，需为 FAILED");
                }
                return ok("异常步骤已强制完成: " + stepId);
            }
            stepExecutor.handleRcsCallback(stepId, 4, 3);
            return ok("手动完成已提交: " + stepId);
        } catch (Exception e) {
            return err("手动完成失败: " + e.getMessage());
        }
    }

    @PostMapping("/tasks/{taskNo}/cancel")
    public Map<String, Object> cancelTask(@PathVariable("taskNo") String taskNo) {
        return wmsTaskService.cancelTask(taskNo);
    }

    /** 重试失败步骤 */
    @PostMapping("/tasks/{stepId}/retry")
    public Map<String, Object> retryStep(@PathVariable("stepId") String stepId) {
        try {
            TaskStep step = taskPlanStore.findStepByStepId(stepId);
            if (step == null) return err("步骤不存在: " + stepId);
            if (!step.getStatus().canRetry()) return err("步骤不是 FAILED/SUSPENDED 状态，无法重试: " + step.getStatus());
            stepExecutor.retryFailedStep(step);
            return ok("重试已提交: " + stepId);
        } catch (Exception e) {
            return err("重试失败: " + e.getMessage());
        }
    }

    /**
     * 人工补偿失败步骤：把 AGV 上的货送到指定落点。
     *
     * @param target ORIGIN=退回原货位（默认） / ABNORMAL_AREA=送异常区
     */
    @PostMapping("/tasks/{stepId}/compensate")
    public Map<String, Object> compensateStep(@PathVariable("stepId") String stepId,
                                              @RequestParam(value = "target", required = false) String target) {
        try {
            TaskStep step = taskPlanStore.findStepByStepId(stepId);
            if (step == null) {
                return err("步骤不存在: " + stepId);
            }
            CompensationTarget t = CompensationTarget.fromOrDefault(target);
            String error = stepExecutor.compensateFailedStep(step, t);
            if (error != null) {
                return err(error);
            }
            return ok("补偿已下发(" + t.getDesc() + "): " + stepId);
        } catch (Exception e) {
            return err("补偿失败: " + e.getMessage());
        }
    }

    /** 人工确认原地待处理：不下发搬运，释放 AGV 并回传 WMS */
    @PostMapping("/tasks/{stepId}/hold")
    public Map<String, Object> holdStep(@PathVariable("stepId") String stepId) {
        try {
            TaskStep step = taskPlanStore.findStepByStepId(stepId);
            if (step == null) {
                return err("步骤不存在: " + stepId);
            }
            String error = stepExecutor.holdFailedStep(step);
            if (error != null) {
                return err(error);
            }
            return ok("已确认原地待处理: " + stepId);
        } catch (Exception e) {
            return err("确认失败: " + e.getMessage());
        }
    }

    // ==================== 库位维护操作 ====================

    /** 按 kind 声明下发可用运维操作（前端按钮唯一事实源；未注册种类兜底通用三项） */
    private List<String> availableOps(StepKind kind) {
        StepKindDescriptor d = stepKindRegistry.descriptor(kind);
        Set<StepOps> ops = d != null ? d.availableOps() : null;
        if (ops == null) {
            ops = new LinkedHashSet<>(Arrays.asList(StepOps.RETRY, StepOps.FORCE_COMPLETE, StepOps.CANCEL));
        }
        List<String> out = new ArrayList<>();
        for (StepOps o : ops) {
            out.add(o.name());
        }
        return out;
    }

    /** 强制解锁单个库位 */
    @PostMapping("/locations/{code}/force-unlock")
    public Map<String, Object> forceUnlock(@PathVariable("code") String code) {
        try {
            if (positionService.forceUnlock(code)) return ok("库位已强制解锁: " + code);
            return err("解锁失败: 库位不存在或未锁定: " + code);
        } catch (Exception e) {
            return err("解锁失败: " + e.getMessage());
        }
    }

    // ==================== 库位业务锁（P4-3） ====================

    /** 全部业务锁（锁管理列表，按加锁时间倒序） */
    @GetMapping("/location-locks")
    public Map<String, Object> listLocationLocks() {
        try {
            List<Map<String, Object>> locks = new ArrayList<>();
            for (LocationLock lock : locationLockService.listAll()) {
                locks.add(locationLockService.toView(lock));
            }
            Map<String, Object> resp = ok("共 " + locks.size() + " 条业务锁");
            resp.put("total", locks.size());
            resp.put("locks", locks);
            return resp;
        } catch (Exception e) {
            return err("查询业务锁失败: " + e.getMessage());
        }
    }

    /** 单个库位的业务锁 */
    @GetMapping("/locations/{code}/locks")
    public Map<String, Object> listLocationLocksOf(@PathVariable("code") String code) {
        try {
            List<Map<String, Object>> locks = new ArrayList<>();
            for (LocationLock lock : locationLockService.listByLocation(code)) {
                locks.add(locationLockService.toView(lock));
            }
            Map<String, Object> resp = ok("库位 " + code + " 共 " + locks.size() + " 条业务锁");
            resp.put("code", code);
            resp.put("locks", locks);
            return resp;
        } catch (Exception e) {
            return err("查询业务锁失败: " + e.getMessage());
        }
    }

    /**
     * 加业务锁。
     *
     * <p>body：{@code lockType}(TASK/QC/HOLD/ISOLATION)、{@code lockReason}、
     * {@code releaseMode}(TIME/MANUAL/EVENT)、{@code releaseMinutes} 或 {@code releaseAt}(epoch millis)、
     * {@code lockRef}。</p>
     */
    @PostMapping("/locations/{code}/locks")
    public Map<String, Object> lockLocation(@PathVariable("code") String code,
                                            @RequestBody Map<String, Object> body) {
        try {
            String typeText = body.get("lockType") == null ? null : String.valueOf(body.get("lockType"));
            LocationLockType type = LocationLockType.tryParse(typeText);
            if (type == null) {
                return err("未知锁类型: " + typeText + "（可选 TASK/QC/HOLD/ISOLATION）");
            }
            String modeText = body.get("releaseMode") == null ? null : String.valueOf(body.get("releaseMode"));
            LockReleaseMode mode = (modeText == null || modeText.trim().isEmpty())
                    ? LockReleaseMode.MANUAL : LockReleaseMode.tryParse(modeText);
            if (mode == null) {
                return err("未知释放方式: " + modeText + "（可选 TIME/MANUAL/EVENT）");
            }
            Long releaseAt = parseReleaseAt(body, mode);
            if (mode == LockReleaseMode.TIME && releaseAt == null) {
                return err("释放方式为「到期自动释放」时必须指定 releaseMinutes 或 releaseAt");
            }
            LocationLock lock = locationLockService.lock(code, type,
                    body.get("lockReason") == null ? null : String.valueOf(body.get("lockReason")),
                    mode, releaseAt,
                    body.get("lockRef") == null ? null : String.valueOf(body.get("lockRef")),
                    UserContext.get());
            Map<String, Object> resp = ok("已为库位 " + code + " 加业务锁: " + type.getDesc());
            resp.put("lock", locationLockService.toView(lock));
            return resp;
        } catch (IllegalArgumentException e) {
            return err(e.getMessage());
        } catch (Exception e) {
            return err("加锁失败: " + e.getMessage());
        }
    }

    /** 按 lockId 解除业务锁 */
    @PostMapping("/location-locks/{lockId}/release")
    public Map<String, Object> releaseLocationLock(@PathVariable("lockId") String lockId) {
        try {
            boolean released = locationLockService.release(lockId, UserContext.get());
            return released ? ok("业务锁已解除: " + lockId) : err("业务锁不存在或已解除: " + lockId);
        } catch (Exception e) {
            return err("解除失败: " + e.getMessage());
        }
    }

    /** 按库位解除业务锁（lockType 可选，缺省解全部） */
    @PostMapping("/locations/{code}/locks/release")
    public Map<String, Object> releaseLocationLocks(@PathVariable("code") String code,
                                                    @RequestParam(value = "lockType", required = false) String lockType) {
        try {
            boolean specified = lockType != null && !lockType.trim().isEmpty();
            LocationLockType type = specified ? LocationLockType.tryParse(lockType) : null;
            if (specified && type == null) {
                return err("未知锁类型: " + lockType);
            }
            int released = locationLockService.releaseByLocation(code, type, UserContext.get());
            return ok("已解除 " + released + " 条业务锁: " + code);
        } catch (Exception e) {
            return err("解除失败: " + e.getMessage());
        }
    }

    /** 解析释放时间：releaseAt(epoch millis) 优先，其次 releaseMinutes（分钟数） */
    private Long parseReleaseAt(Map<String, Object> body, LockReleaseMode mode) {
        if (mode != LockReleaseMode.TIME) {
            return null;
        }
        Object at = body.get("releaseAt");
        if (at != null && !String.valueOf(at).trim().isEmpty()) {
            try {
                return Long.parseLong(String.valueOf(at).trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        Object minutes = body.get("releaseMinutes");
        if (minutes != null && !String.valueOf(minutes).trim().isEmpty()) {
            try {
                long m = Long.parseLong(String.valueOf(minutes).trim());
                return m > 0 ? System.currentTimeMillis() + m * 60_000L : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    // ==================== 无主锁巡检（运维开关） ====================

    /**
     * 无主锁巡检状态：开关配置 + 当前检测到的无主锁明细。
     *
     * 无主锁 = 状态 LOCKED 但 locked_by_task 为 NULL（无任务持有）。
     * 该状态下任何任务的 casLock 都拿不到它、任务回滚也清不掉它，会静默卡死编排。
     */
    @GetMapping("/unowned-lock-check/status")
    public Map<String, Object> unownedLockCheckStatus() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("enabled", unownedLockChecker.isEnabled());
        data.put("intervalSec", unownedLockChecker.getIntervalSec());
        data.put("autoRecover", unownedLockChecker.isAutoRecover());
        data.put("recoverOnlyWhenBlocked", unownedLockChecker.isRecoverOnlyWhenBlocked());
        data.put("blockWindowMin", unownedLockChecker.getBlockWindowMin());
        data.put("confirmCycles", unownedLockChecker.getConfirmCycles());
        data.put("pending", unownedLockChecker.getPending());

        List<Map<String, Object>> unowned = new ArrayList<>();
        for (Position pos : positionService.findUnownedLocks()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", pos.getPositionCode());
            m.put("zone", pos.getZoneCode());
            m.put("state", pos.getState().name());
            m.put("lockedBy", pos.getLockedByTask());
            m.put("lockedAt", pos.getLockedAt());
            m.put("preLockState", pos.getPreLockState() != null ? pos.getPreLockState().name() : null);
            m.put("palletCode", pos.getPalletCode());
            unowned.add(m);
        }
        data.put("unownedCount", unowned.size());
        data.put("unownedLocks", unowned);

        Map<String, Object> resp = ok("无主锁巡检状态");
        resp.put("data", data);
        return resp;
    }

    /** 开启 / 关闭无主锁巡检 */
    @PostMapping("/unowned-lock-check/toggle")
    public Map<String, Object> toggleUnownedLockCheck(@RequestParam("enabled") boolean enabled) {
        unownedLockChecker.setEnabled(enabled);
        return ok("无主锁巡检已" + (enabled ? "开启" : "关闭"));
    }

    /** 手动触发一次无主锁巡检（不受 enabled 开关限制） */
    @PostMapping("/unowned-lock-check/scan")
    public Map<String, Object> scanUnownedLockNow() {
        unownedLockChecker.scanNow();
        return ok("已手动触发一次无主锁巡检，结果详见日志");
    }

    // ==================== 步骤超时看门狗（运维开关） ====================

    /** 看门狗状态：开关 + 超时阈值 + 扫描间隔 */
    @GetMapping("/watchdog/status")
    public Map<String, Object> watchdogStatus() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("enabled", stepTimeoutWatchdog.isEnabled());
        data.put("stepTimeoutMinutes", stepTimeoutWatchdog.getStepTimeoutMinutes());
        data.put("scanIntervalSec", stepTimeoutWatchdog.getScanIntervalSec());

        Map<String, Object> resp = ok("步骤超时看门狗状态");
        resp.put("data", data);
        return resp;
    }

    /** 开启 / 关闭步骤超时看门狗 */
    @PostMapping("/watchdog/toggle")
    public Map<String, Object> toggleWatchdog(@RequestParam("enabled") boolean enabled) {
        stepTimeoutWatchdog.setEnabled(enabled);
        return ok("步骤超时看门狗已" + (enabled ? "开启" : "关闭"));
    }

    /** 热更新超时阈值（分钟）：下一轮扫描生效，无需重启 */
    @PostMapping("/watchdog/timeout")
    public Map<String, Object> updateWatchdogTimeout(@RequestParam("minutes") int minutes) {
        if (minutes <= 0) {
            return err("超时阈值必须大于 0 分钟");
        }
        stepTimeoutWatchdog.setStepTimeoutMinutes(minutes);
        return ok("超时阈值已更新为 " + minutes + " 分钟，下一轮扫描生效");
    }

    /** 手动触发一次超时巡检（不受 enabled 开关限制） */
    @PostMapping("/watchdog/scan")
    public Map<String, Object> scanWatchdogNow() {
        stepTimeoutWatchdog.scanNow();
        return ok("已手动触发一次步骤超时巡检，结果详见日志");
    }

    /** 一键初始化全部库位（危险操作） */
    @PostMapping("/locations/initialize")
    public Map<String, Object> initializeAll() {
        try {
            int count = positionService.initializeAllPositions();
            // 全部库位被重建，业务锁必须重新挂载，否则所有业务锁在内存中失效
            locationLockService.rebindAll();
            return ok("已初始化 " + count + " 个库位");
        } catch (Exception e) {
            return err("初始化失败: " + e.getMessage());
        }
    }

    /** 批量导入 CSV 库位数据（新建或更新，LOCKED 跳过保护） */
    @PostMapping("/locations/import")
    public Map<String, Object> importLocations(@RequestBody Map<String, String> body) {
        String csv = body.get("csv");
        if (csv == null || csv.trim().isEmpty()) {
            return err("CSV 内容为空");
        }
        return locationManageService.importLocations(csv);
    }

    /** 成功结果封装 */
    private Map<String, Object> ok(String message) {
        Map<String, Object> m = new HashMap<>();
        m.put("success", true);
        m.put("message", message);
        return m;
    }
}
