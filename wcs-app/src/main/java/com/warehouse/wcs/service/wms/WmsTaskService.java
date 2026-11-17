package com.warehouse.wcs.service.wms;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.task.TaskCommandService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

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

    /** 方向 → WMS 建单处理器（新增 WMS 可建单的方向时通过 {@link #registerDirectionHandler} 扩展） */
    @FunctionalInterface
    public interface WmsDirectionHandler {
        Map<String, Object> handle(String taskNo, String fromCode, String toCode,
                                   Integer maxHeight, int priority, TaskSource source);
    }

    private final Map<String, WmsDirectionHandler> directionHandlers = new ConcurrentHashMap<>();

    /** 注册方向建单处理器（方向需已在 {@link DirectionRegistry} 注册） */
    public void registerDirectionHandler(String directionCode, WmsDirectionHandler handler) {
        String code = directionCode == null ? "" : directionCode.trim().toUpperCase(Locale.ROOT);
        directionHandlers.put(code, handler);
        log.info("[WMS-Task] 注册方向建单处理器: {}", code);
    }

    public WmsTaskService(TaskCommandService taskCommandService,
                          WmsTaskTypeResolver taskTypeResolver) {
        this.taskCommandService = taskCommandService;
        this.taskTypeResolver = taskTypeResolver;
        registerDirectionHandler(DirectionRegistry.INBOUND,
                (taskNo, fromCode, toCode, maxHeight, priority, source) ->
                        processInbound(taskNo, fromCode, toCode, maxHeight, priority, source));
        registerDirectionHandler(DirectionRegistry.OUTBOUND,
                (taskNo, fromCode, toCode, maxHeight, priority, source) ->
                        processOutbound(taskNo, fromCode, toCode, priority, source));
        registerDirectionHandler(DirectionRegistry.MOVE,
                (taskNo, fromCode, toCode, maxHeight, priority, source) ->
                        processMove(taskNo, fromCode, toCode, maxHeight, source));
        log.debug("[WMS-Task] 薄壳初始化，编排逻辑委托 TaskCommandService");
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
        String code = directionCode == null ? "" : directionCode.trim().toUpperCase(Locale.ROOT);
        WmsDirectionHandler handler = directionHandlers.get(code);
        if (handler == null) {
            throw new IllegalArgumentException("任务方向 " + directionCode + " 未注册 WMS 建单处理器");
        }
        return handler.handle(taskNo, fromCode, toCode, maxHeight, priority, source);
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

    // ================= 任务取消 =================

    public Map<String, Object> cancelTask(String taskNo) {
        return taskCommandService.cancelTask(taskNo);
    }

    public String getCancelRejectReason(TaskPlan plan) {
        return taskCommandService.getCancelRejectReason(plan);
    }
}
