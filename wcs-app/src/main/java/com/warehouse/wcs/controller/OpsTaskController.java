package com.warehouse.wcs.controller;

import com.warehouse.wcs.model.PositionState;
import com.warehouse.wcs.model.StepKind;
import com.warehouse.wcs.service.orchestration.SegmentSpec;
import com.warehouse.wcs.service.task.OpsTaskRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 运营前端任务创建接口 — 供 WCS 桌面端在网格视图上直接创建任务。
 *
 * <p>路径前缀 /api/ops/task，与 /api/wms（WMS 对接）隔离。
 * 所有通过此接口创建的任务 source 固定为 SYSTEM，不会回调 WMS。</p>
 *
 * <p>本类只做 HTTP/JSON 适配与异常降级；任务类型分发、方向校验、LIFO 路由等规则
 * 已下沉至 {@link OpsTaskRouter}。</p>
 */
@RestController
@RequestMapping("/api/ops/task")
public class OpsTaskController {

    private static final Logger log = LoggerFactory.getLogger(OpsTaskController.class);

    private final OpsTaskRouter opsTaskRouter;

    public OpsTaskController(OpsTaskRouter opsTaskRouter) {
        this.opsTaskRouter = opsTaskRouter;
    }

    /**
     * 创建任务（方向任务 / P2P / MULTI_POINT / MULTI_SEGMENT / AGV_MOVE|LOAD|UNLOAD）。
     *
     * <pre>
     * 入库: { "taskType": "INBOUND", "fromCode": "...", "toCode": "...", "maxHeight": 3000, "priority": 1 }
     * 出库: { "taskType": "OUTBOUND", "fromCode": "...", "toCode": "...", "priority": 1 }（toCode 可选）
     * 移库: { "taskType": "MOVE", "fromCode": "...", "toCode": "...", "maxHeight": 3000 }
     * 原语: { "taskType": "AGV_UNLOAD", "toCode": "...", "robotId": "80001",
     *         "unloadState": "HAS_RACK_GOODS", "palletCode": "P00123" }
     * </pre>
     *
     * priority 为蓄单池编排优先级，数值越小越优先，未传默认 99（仅入库/出库入池生效）。
     */
    @PostMapping("/create")
    public Map<String, Object> createTask(@RequestBody Map<String, Object> params) {
        String taskType = asString(params.get("taskType"));
        String fromCode = asString(params.get("fromCode"));
        String toCode = asString(params.get("toCode"));
        String taskNo = "SYS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        try {
            String taskTypeUpper = taskType == null ? "" : taskType.trim().toUpperCase(Locale.ROOT);
            java.util.List<SegmentSpec> segments = "MULTI_SEGMENT".equals(taskTypeUpper)
                    ? parseSegments(params, fromCode) : null;
            OpsTaskRouter.Command cmd = OpsTaskRouter.Command.builder()
                    .taskType(taskType)
                    .taskNo(taskNo)
                    .fromCode(fromCode)
                    .toCode(toCode)
                    .maxHeightRaw(asString(params.get("maxHeight")))
                    .priorityRaw(asString(params.get("priority")))
                    .robotId(asString(params.get("robotId")))
                    .unloadState(asString(params.get("unloadState")))
                    .palletCode(asString(params.get("palletCode")))
                    .waypointsRaw(asString(params.get("waypoints")))
                    .vehicleClass(asString(params.get("vehicleClass")))
                    .subTaskType(asString(params.get("subTaskType")))
                    .segments(segments)
                    .build();
            return opsTaskRouter.route(cmd);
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
     * 解析多段任务的段模板数组（P3-1）。
     *
     * <p>字段别名：{@code fromPosition}/{@code from}、{@code toPosition}/{@code to}；
     * 首段 fromPosition 留空时取外层 {@code fromCode}。</p>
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
            if (!OpsTaskRouter.isEmpty(kind)) {
                try {
                    spec.setStepKind(StepKind.valueOf(kind.trim().toUpperCase()));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("segments 第 " + idx + " 项 stepKind 非法: " + kind);
                }
            }

            String from = asString(m.get("fromPosition"));
            if (OpsTaskRouter.isEmpty(from)) {
                from = asString(m.get("from"));
            }
            if (OpsTaskRouter.isEmpty(from) && idx == 1) {
                from = fromCode;
            }
            spec.setFromPosition(from);
            String to = asString(m.get("toPosition"));
            if (OpsTaskRouter.isEmpty(to)) {
                to = asString(m.get("to"));
            }
            spec.setToPosition(to);

            spec.setVehicleClass(asString(m.get("vehicleClass")));
            spec.setRobotId(asString(m.get("robotId")));
            spec.setStepConfig(asString(m.get("stepConfig")));
            spec.setStorageAisleCode(asString(m.get("storageAisleCode")));

            String maxHeight = asString(m.get("maxHeight"));
            if (!OpsTaskRouter.isEmpty(maxHeight)) {
                try {
                    spec.setMaxHeight(Integer.valueOf(maxHeight.trim()));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("segments 第 " + idx + " 项 maxHeight 格式不正确: " + maxHeight);
                }
            }
            String carry = asString(m.get("carryState"));
            if (!OpsTaskRouter.isEmpty(carry)) {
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
