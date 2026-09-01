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
 *   5. POST /api/wms/tasks                   统一任务入口（免 taskType，按区域自动判定）
 *   6. POST /api/wms/tasks/inbound           接收入库任务
 *   7. POST /api/wms/tasks/outbound          接收出库任务
 *   8. POST /api/wms/tasks/move              接收移库任务
 *   9. POST /api/wms/tasks/cancel            取消任务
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

    /**
     * 统一任务入口：无需指定 taskType，系统根据 fromCode/toCode 所属区域自动判定任务类型。
     *
     * <pre>
     * 出库: { "taskNo": "...", "fromCode": "存储位", "toCode": "可选，不传则自动分配" }
     * 入库: { "taskNo": "...", "fromCode": "缓存区", "toCode": "存储位", "maxHeight": 3000(可选) }
     * 移库: { "taskNo": "...", "fromCode": "存储位", "toCode": "存储位", "maxHeight": 3000(可选) }
     * </pre>
     *
     * 允许的区域组合（来自场景任务流向规则）：
     *   STORAGE → (空|OUTBOUND_BUFFER|OUTBOUND_RACK_BUFFER)  出库
     *   INBOUND_BUFFER/OUTBOUND_BUFFER/OUTBOUND_RACK_BUFFER → STORAGE  入库
     *   STORAGE → STORAGE  移库
     * 其余组合一律拒绝。
     */
    @PostMapping("/tasks")
    public Map<String, Object> createTask(@RequestBody Map<String, String> body) {
        String taskNo   = require(body, "taskNo");
        String fromCode = require(body, "fromCode");
        // toCode 可选：出库不传则系统自动分配目标
        String toCode = body.get("toCode");
        if (toCode != null && toCode.trim().isEmpty()) {
            toCode = null;
        }
        return wmsTaskService.processTask(taskNo, fromCode, toCode, parseMaxHeight(body.get("maxHeight")));
    }

    @PostMapping("/tasks/inbound")
    public Map<String, Object> inboundTask(@RequestBody Map<String, String> body) {
        String taskNo    = require(body, "taskNo");
        String fromCode  = require(body, "fromCode");
        String toCode    = require(body, "toCode");
        // maxHeight 可选：入库最大堆高，未传则 null（不限制）
        return wmsTaskService.processInbound(taskNo, fromCode, toCode, parseMaxHeight(body.get("maxHeight")));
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
        return wmsTaskService.processMove(taskNo, fromCode, toCode, parseMaxHeight(body.get("maxHeight")));
    }

    /**
     * 点对点指定车任务：指定某台 AGV 从 A 搬运到 B（任意区域，单步直达）。
     *
     * <pre>
     * { "taskNo": "...", "fromCode": "A", "toCode": "B", "robotId": "CARRY-01" }
     * </pre>
     */
    @PostMapping("/tasks/p2p")
    public Map<String, Object> p2pTask(@RequestBody Map<String, String> body) {
        String taskNo   = require(body, "taskNo");
        String fromCode = require(body, "fromCode");
        String toCode   = require(body, "toCode");
        String robotId  = require(body, "robotId");
        return wmsTaskService.processP2P(taskNo, fromCode, toCode, robotId);
    }

    @PostMapping("/tasks/cancel")
    public Map<String, Object> cancelTask(@RequestBody Map<String, String> body) {
        String taskNo = require(body, "taskNo");
        return wmsTaskService.cancelTask(taskNo);
    }

    // ==================== 工具方法 ====================

    /** 解析可选的 maxHeight 参数，未传或为空返回 null */
    private static Integer parseMaxHeight(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("maxHeight 必须为整数: " + raw);
        }
    }

    private static String require(Map<String, String> body, String key) {
        String val = body.get(key);
        if (val == null || val.isEmpty())
            throw new IllegalArgumentException("缺少必要字段: " + key);
        return val;
    }
}
