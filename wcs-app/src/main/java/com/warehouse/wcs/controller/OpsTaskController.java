package com.warehouse.wcs.controller;

import com.warehouse.wcs.constant.TaskSource;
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

    /**
     * 创建任务（入库 / 出库 / 移库）。
     *
     * <pre>
     * 入库: { "taskType": "INBOUND", "fromCode": "...", "toCode": "...", "maxHeight": 3000 }
     * 出库: { "taskType": "OUTBOUND", "fromCode": "..." }
     * 移库: { "taskType": "MOVE", "fromCode": "...", "toCode": "...", "maxHeight": 3000 }
     * </pre>
     */
    @PostMapping("/create")
    public Map<String, Object> createTask(@RequestBody Map<String, String> params) {
        String taskType = params.get("taskType");
        String fromCode = params.get("fromCode");
        String toCode = params.get("toCode");
        String maxHeightStr = params.get("maxHeight");

        if (isEmpty(taskType)) {
            return error("taskType 不能为空");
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

        String taskNo = "SYS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        try {
            Map<String, Object> result;
            switch (taskType.toUpperCase()) {
                case "INBOUND":
                    if (isEmpty(toCode)) {
                        return error("入库任务缺少 toCode（目标库位）");
                    }
                    if (isEmpty(maxHeightStr)) {
                        return error("入库任务缺少 maxHeight（限高）");
                    }
                    log.info("[Ops-创建任务] INBOUND taskNo={}, from={}, to={}, maxHeight={}",
                            taskNo, fromCode, toCode, maxHeight);
                    result = wmsTaskService.processInbound(taskNo, fromCode, toCode, maxHeight, TaskSource.SYSTEM);
                    break;

                case "OUTBOUND":
                    log.info("[Ops-创建任务] OUTBOUND taskNo={}, from={}", taskNo, fromCode);
                    result = wmsTaskService.processOutbound(taskNo, fromCode, TaskSource.SYSTEM);
                    break;

                case "MOVE":
                    if (isEmpty(toCode)) {
                        return error("移库任务缺少 toCode（目标库位）");
                    }
                    log.info("[Ops-创建任务] MOVE taskNo={}, from={}, to={}, maxHeight={}",
                            taskNo, fromCode, toCode, maxHeight);
                    result = wmsTaskService.processMove(taskNo, fromCode, toCode, maxHeight, TaskSource.SYSTEM);
                    break;

                default:
                    return error("不支持的任务类型: " + taskType + "（支持 INBOUND / OUTBOUND / MOVE）");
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

    private Map<String, Object> error(String msg) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", false);
        result.put("message", msg);
        return result;
    }

    private static boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }
}
