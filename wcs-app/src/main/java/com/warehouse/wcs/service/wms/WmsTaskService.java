package com.warehouse.wcs.service.wms;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.task.TaskCommandService;
import com.warehouse.wcs.service.task.TaskCreateService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * WMS 任务服务（宿主薄壳）。
 *
 * <p>业务编排/取消/腾位逻辑已下沉至框架模块 wcs-accumulation-pool 的
 * {@link TaskCommandService}（由 wcs-orchestration 自动配置扫描注册），
 * 本类仅保留方法签名委托，保证 Controller 调用方零改动。</p>
 */
@Service
public class WmsTaskService {

    private static final Logger log = LoggerFactory.getLogger(WmsTaskService.class);

    /** 默认优先级（数值越小越优先），与 TaskCommandService 默认一致 */
    private static final int DEFAULT_PRIORITY = 99;

    private final TaskCommandService taskCommandService;
    private final WmsTaskTypeResolver taskTypeResolver;
    private final TaskCreateService taskCreateService;

    public WmsTaskService(TaskCommandService taskCommandService,
                          WmsTaskTypeResolver taskTypeResolver,
                          TaskCreateService taskCreateService) {
        this.taskCommandService = taskCommandService;
        this.taskTypeResolver = taskTypeResolver;
        this.taskCreateService = taskCreateService;
        log.debug("[WMS-Task] 薄壳初始化，建单统一委托 TaskCreateService");
    }

    // ================= 任务接收 =================

    /**
     * 统一任务入口：根据 fromCode/toCode 所属区域自动判定任务类型并分发。
     *
     * <p>判定基于场景配置的任务流向规则（兼容自定义库区），无需调用方指定 taskType：
     * 非法流向直接抛 {@link IllegalArgumentException} 拒绝。</p>
     *
     * @param taskNo   任务号
     * @param fromCode 源位置编码
     * @param toCode   目标位置编码（可选；出库不传则系统自动分配）
     * @param maxHeight 最大堆高（可选）
     * @return 任务下发结果
     */
    public Map<String, Object> processTask(String taskNo, String fromCode, String toCode, Integer maxHeight) {
        return processTask(taskNo, fromCode, toCode, maxHeight, DEFAULT_PRIORITY);
    }

    /**
     * 统一任务入口（指定优先级）：蓄单池启用时按 priority 参与池内排序。
     */
    public Map<String, Object> processTask(String taskNo, String fromCode, String toCode, Integer maxHeight, int priority) {
        WmsTaskTypeResolver.Resolution resolution = taskTypeResolver.resolve(fromCode, toCode);
        if (!resolution.isAllowed()) {
            log.warn("[WMS-统一入口] 流向校验拒绝: taskNo={}, reason={}", taskNo, resolution.getReason());
            throw new IllegalArgumentException("流向校验失败: " + resolution.getReason());
        }
        log.info("[WMS-统一入口] 判定为{} taskNo={}, from={}, to={}, maxHeight={}, priority={}",
                DirectionRegistry.get(resolution.getDirectionCode()) != null
                        ? DirectionRegistry.get(resolution.getDirectionCode()).getDisplayName()
                        : resolution.getDirectionCode(),
                taskNo, fromCode, toCode, maxHeight, priority);
        return processDirectionTask(resolution.getDirectionCode(), taskNo, fromCode, toCode, maxHeight, priority, TaskSource.WMS);
    }

    /**
     * 按方向编码分发建单（processTask 统一入口与 OpsTaskController 手工建单共用）。
     *
     * @throws IllegalArgumentException 方向未注册建单处理器
     */
    public Map<String, Object> processDirectionTask(String directionCode, String taskNo, String fromCode,
                                                    String toCode, Integer maxHeight, TaskSource source) {
        return processDirectionTask(directionCode, taskNo, fromCode, toCode, maxHeight, DEFAULT_PRIORITY, source);
    }

    public Map<String, Object> processDirectionTask(String directionCode, String taskNo, String fromCode,
                                                    String toCode, Integer maxHeight, int priority, TaskSource source) {
        // LIFO 倒库链方向：不走通用编排器/蓄单池，直连 LifoChainPlanner（toCode 语义见 processLifoTask）
        if (directionCode != null && directionCode.trim().toUpperCase(java.util.Locale.ROOT)
                .startsWith("LIFO_")) {
            return processLifoTask(directionCode, taskNo, fromCode, toCode, source);
        }
        return taskCreateService.create(directionCode, taskNo, fromCode, toCode,
                maxHeight, priority, source, false);
    }

    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode) {
        return taskCommandService.processInbound(taskNo, fromCode, toCode);
    }

    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode, Integer maxHeight) {
        return taskCommandService.processInbound(taskNo, fromCode, toCode, maxHeight);
    }

    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode, Integer maxHeight, int priority) {
        return taskCommandService.processInbound(taskNo, fromCode, toCode, maxHeight, priority, TaskSource.WMS);
    }

    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode, Integer maxHeight, TaskSource source) {
        return taskCommandService.processInbound(taskNo, fromCode, toCode, maxHeight, DEFAULT_PRIORITY, source);
    }

    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode, Integer maxHeight,
                                              int priority, TaskSource source) {
        return taskCommandService.processInbound(taskNo, fromCode, toCode, maxHeight, priority, source);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode) {
        return taskCommandService.processOutbound(taskNo, fromCode);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode, String toCode) {
        return taskCommandService.processOutbound(taskNo, fromCode, toCode);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode, String toCode, int priority) {
        return taskCommandService.processOutbound(taskNo, fromCode, toCode, priority, TaskSource.WMS);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode, TaskSource source) {
        return taskCommandService.processOutbound(taskNo, fromCode, source);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode, String toCode, TaskSource source) {
        return taskCommandService.processOutbound(taskNo, fromCode, toCode, DEFAULT_PRIORITY, source);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode, String toCode, int priority, TaskSource source) {
        return taskCommandService.processOutbound(taskNo, fromCode, toCode, priority, source);
    }

    public Map<String, Object> processMove(String taskNo, String fromCode, String toCode, Integer maxHeight) {
        return taskCommandService.processMove(taskNo, fromCode, toCode, maxHeight);
    }

    public Map<String, Object> processMove(String taskNo, String fromCode, String toCode, Integer maxHeight, TaskSource source) {
        return taskCommandService.processMove(taskNo, fromCode, toCode, maxHeight, source);
    }

    /**
     * 点对点指定车任务：指定某台 AGV 从 A 搬运到 B（任意区域，单步直达）。
     *
     * @param robotId 指定执行车辆 ID（必填）
     */
    public Map<String, Object> processP2P(String taskNo, String fromCode, String toCode, String robotId) {
        return taskCommandService.processP2P(taskNo, fromCode, toCode, robotId, TaskSource.WMS);
    }

    public Map<String, Object> processP2P(String taskNo, String fromCode, String toCode, String robotId, TaskSource source) {
        return taskCommandService.processP2P(taskNo, fromCode, toCode, robotId, source);
    }

    /**
     * 原语任务：单步下发 RCS 原语动作（MOVE 移动 / LOAD 取货 / UNLOAD 卸货）。
     *
     * @param rcsType     RCS 原语类型（MOVE/LOAD/UNLOAD）
     * @param targetCode  目标点位
     * @param robotId     指定执行车辆 ID（必填）
     * @param unloadState 卸货落架状态（仅 UNLOAD 有效，可空）
     * @param palletCode  卸货托盘码（仅 UNLOAD + HAS_RACK_GOODS 有效，可空）
     */
    public Map<String, Object> processPrimitive(String taskNo, String rcsType, String targetCode,
                                                String robotId, String unloadState, String palletCode,
                                                TaskSource source) {
        return taskCommandService.processPrimitive(taskNo, rcsType, targetCode, robotId,
                unloadState, palletCode, source);
    }

    /**
     * 多点任务（S4 路线B）：点位序列拆分为连续 VEHICLE_MOVE 步骤下发。
     *
     * @param waypoints    点位序列（≥2 个）
     * @param vehicleClass 车辆品类（可空，默认 CARRY）
     * @param robotId      指定执行车辆（可空）
     */
    public Map<String, Object> processMultiPoint(String taskNo, java.util.List<String> waypoints,
                                                 String vehicleClass, String robotId) {
        return taskCommandService.processMultiPoint(taskNo, waypoints, vehicleClass, robotId, TaskSource.SYSTEM);
    }

    /**
     * 多点任务（P3-2：逐段车型）——点位序列不变，每段可换车型。
     *
     * @param segmentVehicleClasses 逐段车型（空/1 个=统一，长度=点数-1=逐段）
     * @param robotId               指定执行车辆（可空）
     */
    public Map<String, Object> processMultiPoint(String taskNo, java.util.List<String> waypoints,
                                                 java.util.List<String> segmentVehicleClasses, String robotId) {
        return taskCommandService.processMultiPoint(taskNo, waypoints, segmentVehicleClasses, robotId,
                TaskSource.SYSTEM);
    }

    /**
     * 多段任务（P3-1）：调用方以段模板描述每段的车型/车辆/步骤种类，编译为多步计划下发。
     *
     * @param segments            段模板列表（≥1，第一段必须为车辆步骤）
     * @param defaultVehicleClass 段未指定品类时的默认值（可空，取 CARRY）
     * @param defaultRobotId      段未指定车辆时的默认车辆（可空，则 RCS 自主选车）
     */
    public Map<String, Object> processMultiSegment(String taskNo,
                                                   java.util.List<com.warehouse.wcs.service.orchestration.SegmentSpec> segments,
                                                   String defaultVehicleClass, String defaultRobotId,
                                                   String taskType) {
        return taskCommandService.processMultiSegment(taskNo, segments, defaultVehicleClass,
                defaultRobotId, taskType, TaskSource.SYSTEM);
    }

    // ================= LIFO 倒库链任务（P2） =================

    /**
     * LIFO 倒库链任务：WMS 只传最终动作，WCS 自动拆解倒库链（遮挡支架倒出 → 目标搬运 → 回迁）。
     *
     * @param directionCode LIFO_OUTBOUND / LIFO_MOVE / LIFO_INBOUND
     * @param fromCode      源位置（出库=目标库位，移库=源库位，入库=来源位）
     * @param toCode        出库=发货位/目标位；移库/入库=目标栈编码
     */
    public Map<String, Object> processLifoTask(String directionCode, String taskNo,
                                               String fromCode, String toCode) {
        return processLifoTask(directionCode, taskNo, fromCode, toCode, TaskSource.WMS);
    }

    public Map<String, Object> processLifoTask(String directionCode, String taskNo,
                                               String fromCode, String toCode, TaskSource source) {
        return taskCommandService.processLifoChain(directionCode, taskNo, fromCode, toCode, source);
    }

    /**
     * 批量 LIFO 建单：同源栈多个源位合并为一条任务链（WCS 自动一轮解阻）。
     *
     * @param directionCode LIFO_OUTBOUND / LIFO_INBOUND
     * @param fromCodes     同源栈源位列表（内部码）
     * @param toCodes       目标（出库取首个共用；入库长度 1 广播或与 fromCodes 一一对应）
     */
    public Map<String, Object> processLifoBatch(String directionCode, String taskNo,
                                                java.util.List<String> fromCodes, java.util.List<String> toCodes) {
        return taskCommandService.processLifoChainBatch(directionCode, taskNo, fromCodes, toCodes, TaskSource.WMS);
    }

    // ================= 任务取消 =================

    public Map<String, Object> cancelTask(String taskNo) {
        return taskCommandService.cancelTask(taskNo);
    }

    public String getCancelRejectReason(TaskPlan plan) {
        return taskCommandService.getCancelRejectReason(plan);
    }
}
