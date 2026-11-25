package com.warehouse.wcs.controller;

import com.warehouse.wcs.constant.DirectionRegistry;
import com.warehouse.wcs.constant.TaskDirection;
import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.service.orchestration.SegmentSpec;
import com.warehouse.wcs.service.wms.WmsTaskService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 运营前端任务创建接口 — 供 WCS 桌面端在网格视图上直接创建任务。
 *
 * 路径前缀 /api/ops/task，与 /api/wms（WMS 对接）隔离。
 * 所有通过此接口创建的任务 source 固定为 SYSTEM，不会回调 WMS。
 */
@RestController
@RequestMapping("/api/ops/task")
public class OpsTaskController {

    private static final Logger log = LoggerFactory.getLogger(OpsTaskController.class);

    private final WmsTaskService wmsTaskService;

    public OpsTaskController(WmsTaskService wmsTaskService) {
        this.wmsTaskService = wmsTaskService;
    }

    /** 默认优先级（数值越小越优先），未传 priority 时使用 */
    private static final int DEFAULT_PRIORITY = 99;

    /**
     * 创建任务（入库 / 出库 / 移库）。
     *
     * <pre>
     * 入库: { "taskType": "INBOUND", "fromCode": "...", "toCode": "...", "maxHeight": 3000, "priority": 1 }（maxHeight/priority 可选）
     * 出库: { "taskType": "OUTBOUND", "fromCode": "...", "toCode": "...", "priority": 1 }（toCode 可选；priority 可选）
     * 移库: { "taskType": "MOVE", "fromCode": "...", "toCode": "...", "maxHeight": 3000 }（maxHeight 可选）
     * </pre>
     *
     * priority 为蓄单池编排优先级，数值越小越优先，未传默认 99（仅入库/出库入池生效）。
     */
    @PostMapping("/create")
    public Map<String, Object> createTask(@RequestBody Map<String, Object> params) {
        String taskType = asString(params.get("taskType"));
        String fromCode = asString(params.get("fromCode"));
        String toCode = asString(params.get("toCode"));
        String maxHeightStr = asString(params.get("maxHeight"));
        String priorityStr = asString(params.get("priority"));

        if (isEmpty(taskType)) {
            return error("taskType 不能为空");
        }

        String taskNo = "SYS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        // 原语任务（AGV 移动/取货/卸货）：无起点语义（RCS 请求不传 sourceCode），
        // toCode=目标点位、robotId 必填，不走 fromCode 必填校验
        String taskTypeUpper = taskType.trim().toUpperCase(java.util.Locale.ROOT);
        if ("AGV_MOVE".equals(taskTypeUpper) || "AGV_LOAD".equals(taskTypeUpper)
                || "AGV_UNLOAD".equals(taskTypeUpper)) {
            return createPrimitiveTask(taskTypeUpper, taskNo, toCode,
                    asString(params.get("robotId")),
                    asString(params.get("unloadState")),
                    asString(params.get("palletCode")));
        }

        if (isEmpty(fromCode)) {
            return error("fromCode 不能为空");
        }

        Integer maxHeight = null;
        if (!isEmpty(maxHeightStr)) {
            try {
                maxHeight = Integer.parseInt(maxHeightStr.trim());
            } catch (NumberFormatException e) {
                return error("maxHeight 格式不正确（需要整数）: " + maxHeightStr);
            }
        }

        int priority = DEFAULT_PRIORITY;
        if (!isEmpty(priorityStr)) {
            try {
                priority = Integer.parseInt(priorityStr.trim());
            } catch (NumberFormatException e) {
                return error("priority 格式不正确（需要整数）: " + priorityStr);
            }
            if (priority < 0 || priority > 999) {
                return error("priority 必须为 0~999 的整数: " + priorityStr);
            }
        }

        try {
            Map<String, Object> result;

            // 方向类任务：由 DirectionRegistry 注册表驱动（新增方向注册后此处自动支持）
            TaskDirection direction = DirectionRegistry.get(taskType);
            if (direction != null) {
                if (!direction.isUserCreatable()) {
                    return error("任务方向 " + direction.getCode() + "（" + direction.getDisplayName()
                            + "）为系统内部任务，不支持手工创建");
                }
                // 支持自动分配目标位时，toCode 允许为空（与 TaskCommandService.processByDirection 一致）
                if (direction.isRequiresTargetCode() && !direction.isSupportsAutoTarget() && isEmpty(toCode)) {
                    return error(direction.getDisplayName() + "任务缺少 toCode（目标库位）");
                }
                log.info("[Ops-创建任务] {} taskNo={}, from={}, to={}, maxHeight={}, priority={}",
                        direction.getDisplayName(), taskNo, fromCode, toCode, maxHeight, priority);
                result = wmsTaskService.processDirectionTask(direction.getCode(), taskNo, fromCode, toCode,
                        maxHeight, priority, TaskSource.SYSTEM);
            } else {
                // 指定车直连模式（非方向注册表成员）
                switch (taskType.toUpperCase()) {
                    case "P2P":
                        if (isEmpty(toCode)) {
                            return error("点对点任务缺少 toCode（目标库位）");
                        }
                        String robotId = asString(params.get("robotId"));
                        if (isEmpty(robotId)) {
                            return error("点对点任务缺少 robotId（指定车辆）");
                        }
                        log.info("[Ops-创建任务] P2P taskNo={}, from={}, to={}, robotId={}",
                                taskNo, fromCode, toCode, robotId);
                        result = wmsTaskService.processP2P(taskNo, fromCode, toCode, robotId, TaskSource.SYSTEM);
                        break;

                    case "MULTI_POINT": {
                        // 多点任务（S4）：waypoints 逗号分隔字符串（"ST-A01-01-1,JT-01"）或 JSON 数组
                        // （["ST-A01-01-1","JT-01"]），fromCode 作为首点
                        String mpVehicleClass = asString(params.get("vehicleClass"));
                        String mpRobotId = asString(params.get("robotId"));
                        java.util.List<String> waypoints = new java.util.ArrayList<>();
                        waypoints.add(fromCode.trim());
                        if (!isEmpty(asString(params.get("waypoints")))) {
                            for (String p : asString(params.get("waypoints")).split(",")) {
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
                        result = wmsTaskService.processMultiPoint(taskNo, waypoints, mpVehicleClass, mpRobotId);
                        break;
                    }

                    case "MULTI_SEGMENT": {
                        // 多段任务（P3-1）：segments 为段模板数组，每段可独立指定车型/车辆/步骤种类。
                        // 示例：
                        // {"taskType":"MULTI_SEGMENT","fromCode":"ST-A01-01-1","segments":[
                        //    {"toPosition":"JT-01","vehicleClass":"LATENT"},
                        //    {"toPosition":"ST-A02-01-1","vehicleClass":"CARRY"}]}
                        java.util.List<SegmentSpec> segments = parseSegments(params, fromCode);
                        String msVehicleClass = asString(params.get("vehicleClass"));
                        String msRobotId = asString(params.get("robotId"));
                        String msTaskType = asString(params.get("subTaskType"));
                        log.info("[Ops-创建任务] MULTI_SEGMENT taskNo={}, start={}, segments={}",
                                taskNo, fromCode, segments);
                        result = wmsTaskService.processMultiSegment(taskNo, segments,
                                msVehicleClass, msRobotId, msTaskType);
                        break;
                    }

                    default:
                        return error("不支持的任务类型: " + taskType + "（支持 "
                                + String.join(" / ", DirectionRegistry.supportedCodes())
                                + " / P2P / MULTI_POINT / MULTI_SEGMENT）");
                }
            }

            result.put("taskNo", taskNo);
            return result;

        } catch (Exception e) {
            log.error("[Ops-创建任务] 失败 taskNo={}, type={}, from={}, to={}",
                    taskNo, taskType, fromCode, toCode, e);
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("success", false);
            err.put("message", e.getMessage());
            err.put("taskNo", taskNo);
            return err;
        }
    }

    /**
     * 创建原语任务（AGV 移动 / 取货 / 卸货，单步直连指定车辆）。
     *
     * <pre>
     * 移动: { "taskType": "AGV_MOVE",   "toCode": "充电桩/任意点位", "robotId": "80001" }
     * 取货: { "taskType": "AGV_LOAD",   "toCode": "ST-A01-01-1",   "robotId": "80001" }（目标位须有货）
     * 卸货: { "taskType": "AGV_UNLOAD", "toCode": "ST-A02-01-1",   "robotId": "80001",
     *            "unloadState": "HAS_RACK_GOODS", "palletCode": "P00123" }（unloadState/palletCode 可选）
     * </pre>
     *
     * <p>RCS 请求契约：type=MOVE/LOAD/UNLOAD，targetCode=toCode，robotId 必填，
     * 不传 sourceCode 与 robotTags。任务 source=SYSTEM，不回调 WMS。</p>
     */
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
        String rcsType = taskTypeUpper.substring("AGV_".length());
        log.info("[Ops-创建任务] {} taskNo={}, target={}, robotId={}, unloadState={}, palletCode={}",
                taskTypeUpper, taskNo, toCode, robotId, unloadState, palletCode);
        try {
            Map<String, Object> result = wmsTaskService.processPrimitive(taskNo, rcsType, toCode,
                    robotId, unloadState, palletCode, TaskSource.SYSTEM);
            result.put("taskNo", taskNo);
            return result;
        } catch (Exception e) {
            log.error("[Ops-创建任务] 原语任务失败 taskNo={}, type={}, target={}",
                    taskNo, taskTypeUpper, toCode, e);
            return error(e.getMessage());
        }
    }

    /**
     * 解析多段任务的段模板数组（P3-1）。
     *
     * <p>字段别名：{@code fromPosition}/{@code from}、{@code toPosition}/{@code to}；
     * 首段 fromPosition 留空时取外层 {@code fromCode}（兼容统一入口的 fromCode 必填校验）。</p>
     *
     * @throws IllegalArgumentException 格式非法（外层 catch 统一转成 success=false）
     */
    @SuppressWarnings("unchecked")
    private static java.util.List<SegmentSpec> parseSegments(Map<String, Object> params, String fromCode) {
        Object raw = params.get("segments");
        if (!(raw instanceof java.util.Collection)) {
            throw new IllegalArgumentException("多段任务缺少 segments（段模板数组）");
        }
        java.util.List<SegmentSpec> segments = new java.util.ArrayList<>();
        int idx = 0;
        for (Object o : (java.util.Collection<Object>) raw) {
            idx++;
            if (!(o instanceof Map)) {
                throw new IllegalArgumentException("segments 第 " + idx + " 项格式不正确（需要对象）");
            }
            Map<String, Object> m = (Map<String, Object>) o;

            SegmentSpec spec = new SegmentSpec();
            String kind = asString(m.get("stepKind"));
            if (!isEmpty(kind)) {
                try {
                    spec.setStepKind(StepKind.valueOf(kind.trim().toUpperCase()));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("segments 第 " + idx + " 项 stepKind 非法: " + kind);
                }
            }

            String from = asString(m.get("fromPosition"));
            if (isEmpty(from)) {
                from = asString(m.get("from"));
            }
            if (isEmpty(from) && idx == 1) {
                from = fromCode;
            }
            spec.setFromPosition(from);
            String to = asString(m.get("toPosition"));
            if (isEmpty(to)) {
                to = asString(m.get("to"));
            }
            spec.setToPosition(to);

            spec.setVehicleClass(asString(m.get("vehicleClass")));
            spec.setRobotId(asString(m.get("robotId")));
            spec.setStepConfig(asString(m.get("stepConfig")));
            spec.setStorageAisleCode(asString(m.get("storageAisleCode")));

            String maxHeight = asString(m.get("maxHeight"));
            if (!isEmpty(maxHeight)) {
                try {
                    spec.setMaxHeight(Integer.valueOf(maxHeight.trim()));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("segments 第 " + idx + " 项 maxHeight 格式不正确: " + maxHeight);
                }
            }
            String carry = asString(m.get("carryState"));
            if (!isEmpty(carry)) {
                try {
                    spec.setCarryState(PositionState.valueOf(carry.trim().toUpperCase()));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("segments 第 " + idx + " 项 carryState 非法: " + carry);
                }
            }
            segments.add(spec);
        }
        if (segments.isEmpty()) {
            throw new IllegalArgumentException("多段任务 segments 不能为空数组");
        }
        return segments;
    }

    private Map<String, Object> error(String msg) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", false);
        result.put("message", msg);
        return result;
    }

    private static boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }

    /**
     * 入参值转字符串：兼容 String 与 List（JSON 数组，如 waypoints: ["A","B"]，数组以逗号拼接）。
     */
    private static String asString(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof java.util.Collection) {
            java.util.Collection<?> c = (java.util.Collection<?>) v;
            StringBuilder sb = new StringBuilder();
            for (Object o : c) {
                if (o == null) {
                    continue;
                }
                String s = String.valueOf(o).trim();
                if (!s.isEmpty()) {
                    if (sb.length() > 0) {
                        sb.append(',');
                    }
                    sb.append(s);
                }
            }
            return sb.length() > 0 ? sb.toString() : null;
        }
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }
}
