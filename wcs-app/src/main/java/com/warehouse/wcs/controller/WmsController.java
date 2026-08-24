package com.warehouse.wcs.controller;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.wms.WmsTaskService;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * WMS 接口层 — 提供给上游 WMS 调用的 REST API
 *
 * 统一路径前缀 /api/wms，与内部 /api/tasks 隔离，便于对接和日志区分。
 *
 * 接口清单：
 *   1. POST /api/wms/positions/bind-rack     空架绑定仓位 (FREE → HAS_RACK)
 *   2. POST /api/wms/positions/bind-pallet   托盘绑定空架 (HAS_RACK → HAS_RACK_GOODS)
 *   3. POST /api/wms/positions/unbind-rack   空架解绑仓位 (HAS_RACK → FREE)
 *   4. POST /api/wms/positions/unbind-pallet 托盘解绑空架 (HAS_RACK_GOODS → HAS_RACK)
 *   5. POST /api/wms/tasks/inbound           接收入库任务
 *   6. POST /api/wms/tasks/outbound          接收出库任务
 *   7. POST /api/wms/tasks/move              接收移库任务
 *   8. POST /api/wms/tasks/cancel            取消任务
 *
 * 业务编排逻辑委托给 {@link WmsTaskService}，Controller 仅做参数校验与路由。
 */
@RestController
@RequestMapping("/api/wms")
public class WmsController {

    private final PositionService positionService;
    private final WmsTaskService wmsTaskService;

    public WmsController(PositionService positionService,
                         WmsTaskService wmsTaskService) {
        this.positionService = positionService;
        this.wmsTaskService = wmsTaskService;
    }

    // ==================== 绑定/解绑接口 ====================

    @PostMapping("/positions/bind-rack")
    public Map<String, Object> bindRack(@RequestBody Map<String, String> body) {
        String positionCode = require(body, "positionCode");
        Position pos = positionService.bindRack(positionCode);
        if (pos == null)
            throw new RuntimeException("绑定失败: 仓位 " + positionCode + " 不存在或状态不是 FREE");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "空架绑定成功");
        result.put("positionCode", positionCode);
        result.put("currentState", pos.getState().name());
        return result;
    }

    @PostMapping("/positions/bind-pallet")
    public Map<String, Object> bindPallet(@RequestBody Map<String, String> body) {
        String positionCode = require(body, "positionCode");
        String palletCode = require(body, "palletCode");
        Position pos = positionService.bindPallet(positionCode, palletCode);
        if (pos == null)
            throw new RuntimeException("绑定失败: 仓位 " + positionCode + " 不存在或状态不是 HAS_RACK");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "托盘绑定成功");
        result.put("positionCode", positionCode);
        result.put("palletCode", palletCode);
        result.put("currentState", pos.getState().name());
        return result;
    }

    @PostMapping("/positions/unbind-rack")
    public Map<String, Object> unbindRack(@RequestBody Map<String, String> body) {
        String positionCode = require(body, "positionCode");
        Position pos = positionService.unbindRack(positionCode);
        if (pos == null)
            throw new RuntimeException("解绑失败: 仓位 " + positionCode + " 不存在或状态不是 HAS_RACK");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "空架解绑成功");
        result.put("positionCode", positionCode);
        result.put("currentState", pos.getState().name());
        return result;
    }

    @PostMapping("/positions/unbind-pallet")
    public Map<String, Object> unbindPallet(@RequestBody Map<String, String> body) {
        String positionCode = require(body, "positionCode");
        String palletCode = body.get("palletCode"); // 可选
        Position pos = positionService.unbindPallet(positionCode, palletCode);
        if (pos == null)
            throw new RuntimeException("解绑失败: 仓位 " + positionCode +
                    " 不存在或状态不是 HAS_RACK_GOODS" +
                    (palletCode != null ? " 或托盘不匹配" : ""));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "托盘解绑成功");
        result.put("positionCode", positionCode);
        result.put("currentState", pos.getState().name());
        return result;
    }

    // ==================== 任务接口 ====================

    @PostMapping("/tasks/inbound")
    public Map<String, Object> inboundTask(@RequestBody Map<String, String> body) {
        String taskNo    = require(body, "taskNo");
        String fromCode  = require(body, "fromCode");
        String toCode    = require(body, "toCode");
        // maxHeight 可选：入库最大堆高，未传则 null（不限制）
        Integer maxHeight = null;
        String maxHeightRaw = body.get("maxHeight");
        if (maxHeightRaw != null && !maxHeightRaw.trim().isEmpty()) {
            try {
                maxHeight = Integer.parseInt(maxHeightRaw.trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("maxHeight 必须为整数: " + maxHeightRaw);
            }
        }
        return wmsTaskService.processInbound(taskNo, fromCode, toCode, maxHeight);
    }

    @PostMapping("/tasks/outbound")
    public Map<String, Object> outboundTask(@RequestBody Map<String, String> body) {
        String taskNo   = require(body, "taskNo");
        String fromCode = require(body, "fromCode");
        // toCode 可选：WMS 指定目标位置，不传则系统自动分配
        String toCode = body.get("toCode");
        if (toCode != null && toCode.trim().isEmpty()) {
            toCode = null;
        }
        return wmsTaskService.processOutbound(taskNo, fromCode, toCode);
    }

    @PostMapping("/tasks/move")
    public Map<String, Object> moveTask(@RequestBody Map<String, String> body) {
        String taskNo   = require(body, "taskNo");
        String fromCode = require(body, "fromCode");
        String toCode   = require(body, "toCode");
        // maxHeight 可选：移库最大堆高，未传则 null
        Integer maxHeight = null;
        String maxHeightRaw = body.get("maxHeight");
        if (maxHeightRaw != null && !maxHeightRaw.trim().isEmpty()) {
            try {
                maxHeight = Integer.parseInt(maxHeightRaw.trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("maxHeight 必须为整数: " + maxHeightRaw);
            }
        }
        return wmsTaskService.processMove(taskNo, fromCode, toCode, maxHeight);
    }

    @PostMapping("/tasks/cancel")
    public Map<String, Object> cancelTask(@RequestBody Map<String, String> body) {
        String taskNo = require(body, "taskNo");
        return wmsTaskService.cancelTask(taskNo);
    }

    // ==================== 工具方法 ====================

    private static String require(Map<String, String> body, String key) {
        String val = body.get(key);
        if (val == null || val.isEmpty())
            throw new IllegalArgumentException("缺少必要字段: " + key);
        return val;
    }
}
