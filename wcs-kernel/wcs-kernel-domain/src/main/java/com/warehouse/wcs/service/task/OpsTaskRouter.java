package com.warehouse.wcs.service.task;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.constant.TaskDirection;
import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.service.orchestration.SegmentSpec;
import lombok.Builder;
import lombok.Getter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 运营建单路由 — 与 HTTP 无关的任务类型分发规则。
 *
 * <p>覆盖：原语任务快捷分支、入参规则（maxHeight/priority）、方向元数据校验
 * （userCreatable/requiresTargetCode）、方向任务（含 LIFO 倒库链）、P2P、
 * MULTI_POINT、MULTI_SEGMENT。宿主 Web 层只负责 JSON → {@link Command} 适配与异常降级。</p>
 *
 * <p>本服务创建的任务 source 固定为 {@link TaskSource#SYSTEM}。</p>
 */
@Service
public class OpsTaskRouter {

    private static final Logger log = LoggerFactory.getLogger(OpsTaskRouter.class);

    /** 默认优先级（数值越小越优先） */
    public static final int DEFAULT_PRIORITY = TaskCommandService.DEFAULT_PRIORITY;
    private static final String AGV_PREFIX = "AGV_";

    private final TaskEntryService taskEntryService;
    private final TaskCommandService taskCommandService;
    private final DirectionRegistry directionRegistry;

    public OpsTaskRouter(TaskEntryService taskEntryService,
                         TaskCommandService taskCommandService,
                         DirectionRegistry directionRegistry) {
        this.taskEntryService = taskEntryService;
        this.taskCommandService = taskCommandService;
        this.directionRegistry = directionRegistry;
    }

    /** 路由一次建单请求；返回与 TaskCommandService 一致的 {success,message,...} 结构。 */
    public Map<String, Object> route(Command cmd) {
        String taskType = cmd.getTaskType();
        String taskNo = cmd.getTaskNo();
        String fromCode = cmd.getFromCode();
        String toCode = cmd.getToCode();

        if (isEmpty(taskType)) {
            return error("taskType 不能为空");
        }
        String taskTypeUpper = taskType.trim().toUpperCase(Locale.ROOT);

        // 原语任务（AGV 移动/取货/卸货）：无起点语义，toCode=目标点位、robotId 必填
        if (isPrimitiveType(taskTypeUpper)) {
            return createPrimitiveTask(taskTypeUpper, taskNo, toCode, cmd.getRobotId(),
                    cmd.getUnloadState(), cmd.getPalletCode());
        }

        if (isEmpty(fromCode)) {
            return error("fromCode 不能为空");
        }

        Integer maxHeight = null;
        if (!isEmpty(cmd.getMaxHeightRaw())) {
            try {
                maxHeight = Integer.parseInt(cmd.getMaxHeightRaw().trim());
            } catch (NumberFormatException e) {
                return error("maxHeight 格式不正确（需要整数）: " + cmd.getMaxHeightRaw());
            }
        }

        int priority = DEFAULT_PRIORITY;
        if (!isEmpty(cmd.getPriorityRaw())) {
            try {
                priority = Integer.parseInt(cmd.getPriorityRaw().trim());
            } catch (NumberFormatException e) {
                return error("priority 格式不正确（需要整数）: " + cmd.getPriorityRaw());
            }
            if (priority < 0 || priority > 999) {
                return error("priority 必须为 0~999 的整数: " + cmd.getPriorityRaw());
            }
        }

        Map<String, Object> result;

        // 方向类任务：由 DirectionRegistry 注册表驱动（新增方向注册后自动支持）
        TaskDirection direction = directionRegistry.get(taskType);
        if (direction != null) {
            if (!direction.isUserCreatable()) {
                return error("任务方向 " + direction.getCode() + "（" + direction.getDisplayName()
                        + "）为系统内部任务，不支持手工创建");
            }
            // 支持自动分配目标位时，toCode 允许为空
            if (direction.isRequiresTargetCode() && !direction.isSupportsAutoTarget() && isEmpty(toCode)) {
                return error(direction.getDisplayName() + "任务缺少 toCode（目标库位）");
            }
            log.info("[Ops-创建任务] {} taskNo={}, from={}, to={}, maxHeight={}, priority={}",
                    direction.getDisplayName(), taskNo, fromCode, toCode, maxHeight, priority);
            result = taskEntryService.createByDirection(direction.getCode(), taskNo, fromCode, toCode,
                    maxHeight, priority, TaskSource.SYSTEM, false);
        } else {
            // 指定车直连模式（非方向注册表成员）
            switch (taskTypeUpper) {
                case "P2P":
                    if (isEmpty(toCode)) {
                        return error("点对点任务缺少 toCode（目标库位）");
                    }
                    String robotId = cmd.getRobotId();
                    if (isEmpty(robotId)) {
                        return error("点对点任务缺少 robotId（指定车辆）");
                    }
                    log.info("[Ops-创建任务] P2P taskNo={}, from={}, to={}, robotId={}",
                            taskNo, fromCode, toCode, robotId);
                    result = taskCommandService.processP2P(taskNo, fromCode, toCode, robotId, TaskSource.SYSTEM);
                    break;

                case "MULTI_POINT": {
                    // 多点任务：waypoints 逗号分隔字符串，fromCode 作为首点
                    String mpVehicleClass = cmd.getVehicleClass();
                    String mpRobotId = cmd.getRobotId();
                    List<String> waypoints = new ArrayList<>();
                    waypoints.add(fromCode.trim());
                    if (!isEmpty(cmd.getWaypointsRaw())) {
                        for (String p : cmd.getWaypointsRaw().split(",")) {
                            if (!isEmpty(p)) {
                                waypoints.add(p.trim());
                            }
                        }
                    }
                    if (waypoints.size() < 2) {
                        return error("多点任务至少需要 2 个位置点（fromCode + waypoints）");
                    }
                    log.info("[Ops-创建任务] MULTI_POINT taskNo={}, points={}, vehicleClass={}, robotId={}",
                            taskNo, String.join("→", waypoints), mpVehicleClass, mpRobotId);
                    result = taskCommandService.processMultiPoint(taskNo, waypoints,
                            mpVehicleClass, mpRobotId, TaskSource.SYSTEM);
                    break;
                }

                case "MULTI_SEGMENT": {
                    // 多段任务：segments 为段模板列表，每段可独立指定车型/车辆/步骤种类
                    String msVehicleClass = cmd.getVehicleClass();
                    String msRobotId = cmd.getRobotId();
                    String msTaskType = cmd.getSubTaskType();
                    log.info("[Ops-创建任务] MULTI_SEGMENT taskNo={}, start={}, segments={}",
                            taskNo, fromCode, cmd.getSegments());
                    result = taskCommandService.processMultiSegment(taskNo, cmd.getSegments(),
                            msVehicleClass, msRobotId, msTaskType, TaskSource.SYSTEM);
                    break;
                }

                default:
                    return error("不支持的任务类型: " + taskType + "（支持 "
                            + String.join(" / ", directionRegistry.supportedCodes())
                            + " / P2P / MULTI_POINT / MULTI_SEGMENT）");
            }
        }

        result.put("taskNo", taskNo);
        return result;
    }

    private Map<String, Object> createPrimitiveTask(String taskTypeUpper, String taskNo,
                                                    String toCode, String robotId,
                                                    String unloadState, String palletCode) {
        if (isEmpty(toCode)) {
            return error(taskTypeUpper + " 任务缺少 toCode（目标点位）");
        }
        if (isEmpty(robotId)) {
            return error(taskTypeUpper + " 任务缺少 robotId（原语任务必须指定车辆）");
        }
        // AGV_MOVE/AGV_LOAD/AGV_UNLOAD → RCS 原语类型 MOVE/LOAD/UNLOAD
        String rcsType = taskTypeUpper.substring(AGV_PREFIX.length());
        log.info("[Ops-创建任务] {} taskNo={}, target={}, robotId={}, unloadState={}, palletCode={}",
                taskTypeUpper, taskNo, toCode, robotId, unloadState, palletCode);
        try {
            Map<String, Object> result = taskCommandService.processPrimitive(taskNo, rcsType, toCode,
                    robotId, unloadState, palletCode, TaskSource.SYSTEM);
            result.put("taskNo", taskNo);
            return result;
        } catch (Exception e) {
            log.error("[Ops-创建任务] 原语任务失败 taskNo={}, type={}, target={}",
                    taskNo, taskTypeUpper, toCode, e);
            return error(e.getMessage());
        }
    }

    private static boolean isPrimitiveType(String taskTypeUpper) {
        return "AGV_MOVE".equals(taskTypeUpper) || "AGV_LOAD".equals(taskTypeUpper)
                || "AGV_UNLOAD".equals(taskTypeUpper);
    }

    public static Map<String, Object> error(String msg) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", false);
        result.put("message", msg);
        return result;
    }

    public static boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }

    /**
     * 运营建单请求（Web 层归一化后的值，不含 HTTP/Servlet 类型）。
     */
    @Getter
    @Builder
    public static class Command {
        private final String taskType;
        private final String taskNo;
        private final String fromCode;
        private final String toCode;
        private final String maxHeightRaw;
        private final String priorityRaw;
        private final String robotId;
        private final String unloadState;
        private final String palletCode;
        /** 逗号分隔的点位串（JSON 数组已由 Web 层归一化） */
        private final String waypointsRaw;
        private final String vehicleClass;
        private final String subTaskType;
        private final List<SegmentSpec> segments;
    }
}
