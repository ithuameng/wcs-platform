package com.warehouse.wcs.service.wms;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.service.orchestration.TaskPlan;
import com.warehouse.wcs.service.task.TaskCommandService;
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

    private final TaskCommandService taskCommandService;
    private final WmsTaskTypeResolver taskTypeResolver;

    public WmsTaskService(TaskCommandService taskCommandService,
                          WmsTaskTypeResolver taskTypeResolver) {
        this.taskCommandService = taskCommandService;
        this.taskTypeResolver = taskTypeResolver;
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
        WmsTaskTypeResolver.Resolution resolution = taskTypeResolver.resolve(fromCode, toCode);
        if (!resolution.isAllowed()) {
            log.warn("[WMS-统一入口] 流向校验拒绝: taskNo={}, reason={}", taskNo, resolution.getReason());
            throw new IllegalArgumentException("流向校验失败: " + resolution.getReason());
        }
        return switch (resolution.getTaskType()) {
            case INBOUND -> {
                log.info("[WMS-统一入口] 判定为入库 taskNo={}, from={}, to={}, maxHeight={}",
                        taskNo, fromCode, toCode, maxHeight);
                yield processInbound(taskNo, fromCode, toCode, maxHeight);
            }
            case OUTBOUND -> {
                log.info("[WMS-统一入口] 判定为出库 taskNo={}, from={}, to={}", taskNo, fromCode, toCode);
                yield processOutbound(taskNo, fromCode, toCode);
            }
            case MOVE -> {
                log.info("[WMS-统一入口] 判定为移库 taskNo={}, from={}, to={}, maxHeight={}",
                        taskNo, fromCode, toCode, maxHeight);
                yield processMove(taskNo, fromCode, toCode, maxHeight);
            }
        };
    }

    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode) {
        return taskCommandService.processInbound(taskNo, fromCode, toCode);
    }

    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode, Integer maxHeight) {
        return taskCommandService.processInbound(taskNo, fromCode, toCode, maxHeight);
    }

    public Map<String, Object> processInbound(String taskNo, String fromCode, String toCode, Integer maxHeight, TaskSource source) {
        return taskCommandService.processInbound(taskNo, fromCode, toCode, maxHeight, source);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode) {
        return taskCommandService.processOutbound(taskNo, fromCode);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode, String toCode) {
        return taskCommandService.processOutbound(taskNo, fromCode, toCode);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode, TaskSource source) {
        return taskCommandService.processOutbound(taskNo, fromCode, source);
    }

    public Map<String, Object> processOutbound(String taskNo, String fromCode, String toCode, TaskSource source) {
        return taskCommandService.processOutbound(taskNo, fromCode, toCode, source);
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

    // ================= 任务取消 =================

    public Map<String, Object> cancelTask(String taskNo) {
        return taskCommandService.cancelTask(taskNo);
    }

    public String getCancelRejectReason(TaskPlan plan) {
        return taskCommandService.getCancelRejectReason(plan);
    }
}
