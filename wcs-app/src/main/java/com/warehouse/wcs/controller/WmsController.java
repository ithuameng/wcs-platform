package com.warehouse.wcs.controller;

import com.warehouse.wcs.constant.TaskSource;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.service.position.PositionService;
import com.warehouse.wcs.service.wms.WmsTaskService;
import com.warehouse.wcs.spi.LocationCodeMappingProvider;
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
    private final LocationCodeMappingProvider mappingProvider;

    /** 默认优先级（数值越小越优先），未传 priority 时使用 */
    private static final int DEFAULT_PRIORITY = 99;

    public WmsController(PositionService positionService,
                         WmsTaskService wmsTaskService,
                         LocationCodeMappingProvider mappingProvider) {
        this.positionService = positionService;
        this.wmsTaskService = wmsTaskService;
        this.mappingProvider = mappingProvider;
    }

    // ==================== 绑定/解绑接口 ====================

    @PostMapping("/positions/bind-rack")
    public Map<String, Object> bindRack(@RequestBody Map<String, String> body) {
        String externalCode = require(body, "positionCode");
        String positionCode = toInternal(externalCode);
        Position pos = positionService.bindRack(positionCode);
        if (pos == null)
            throw new RuntimeException("绑定失败: 仓位 " + externalCode + " 不存在或状态不是 FREE");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "空架绑定成功");
        result.put("positionCode", externalCode);
        result.put("currentState", pos.getState().name());
        return result;
    }

    @PostMapping("/positions/bind-pallet")
    public Map<String, Object> bindPallet(@RequestBody Map<String, String> body) {
        String externalCode = require(body, "positionCode");
        String positionCode = toInternal(externalCode);
        String palletCode = require(body, "palletCode");
        Position pos = positionService.bindPallet(positionCode, palletCode);
        if (pos == null)
            throw new RuntimeException("绑定失败: 仓位 " + externalCode + " 不存在或状态不是 HAS_RACK");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "托盘绑定成功");
        result.put("positionCode", externalCode);
        result.put("palletCode", palletCode);
        result.put("currentState", pos.getState().name());
        return result;
    }

    @PostMapping("/positions/unbind-rack")
    public Map<String, Object> unbindRack(@RequestBody Map<String, String> body) {
        String externalCode = require(body, "positionCode");
        String positionCode = toInternal(externalCode);
        Position pos = positionService.unbindRack(positionCode);
        if (pos == null)
            throw new RuntimeException("解绑失败: 仓位 " + externalCode + " 不存在或状态不是 HAS_RACK");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "空架解绑成功");
        result.put("positionCode", externalCode);
        result.put("currentState", pos.getState().name());
        return result;
    }

    @PostMapping("/positions/unbind-pallet")
    public Map<String, Object> unbindPallet(@RequestBody Map<String, String> body) {
        String externalCode = require(body, "positionCode");
        String positionCode = toInternal(externalCode);
        String palletCode = body.get("palletCode"); // 可选
        Position pos = positionService.unbindPallet(positionCode, palletCode);
        if (pos == null)
            throw new RuntimeException("解绑失败: 仓位 " + externalCode +
                    " 不存在或状态不是 HAS_RACK_GOODS" +
                    (palletCode != null ? " 或托盘不匹配" : ""));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "托盘解绑成功");
        result.put("positionCode", externalCode);
        result.put("currentState", pos.getState().name());
        return result;
    }

    // ==================== 任务接口 ====================

    /**
     * 统一任务入口：无需指定 taskType，系统根据 fromCode/toCode 所属区域自动判定任务类型。
     *
     * <pre>
     * 出库: { "taskNo": "...", "fromCode": "存储位", "toCode": "可选，不传则自动分配", "priority": 1(可选) }
     * 入库: { "taskNo": "...", "fromCode": "缓存区", "toCode": "存储位", "maxHeight": 3000(可选), "priority": 1(可选) }
     * 移库: { "taskNo": "...", "fromCode": "存储位", "toCode": "存储位", "maxHeight": 3000(可选) }
     * </pre>
     *
     * priority 为蓄单池编排优先级，数值越小越优先，未传默认 99（可选，仅入库/出库/统一入口生效）。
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
        String fromCode = toInternal(require(body, "fromCode"));
        // toCode 可选：出库不传则系统自动分配目标
        String toCode = optionalCode(body.get("toCode"));
        return externalize(wmsTaskService.processTask(taskNo, fromCode, toCode,
                parseMaxHeight(body.get("maxHeight")), parsePriority(body.get("priority"))));
    }

    @PostMapping("/tasks/inbound")
    public Map<String, Object> inboundTask(@RequestBody Map<String, String> body) {
        String taskNo    = require(body, "taskNo");
        String fromCode  = toInternal(require(body, "fromCode"));
        String toCode    = toInternal(require(body, "toCode"));
        // maxHeight 可选：入库最大堆高，未传则 null（不限制）
        return externalize(wmsTaskService.processDirectionTask("INBOUND", taskNo, fromCode, toCode,
                parseMaxHeight(body.get("maxHeight")), parsePriority(body.get("priority")), TaskSource.WMS));
    }

    @PostMapping("/tasks/outbound")
    public Map<String, Object> outboundTask(@RequestBody Map<String, String> body) {
        String taskNo   = require(body, "taskNo");
        String fromCode = toInternal(require(body, "fromCode"));
        // toCode 可选：WMS 指定目标位置，不传则系统自动分配
        String toCode = optionalCode(body.get("toCode"));
        return externalize(wmsTaskService.processDirectionTask("OUTBOUND", taskNo, fromCode, toCode,
                null, parsePriority(body.get("priority")), TaskSource.WMS));
    }

    @PostMapping("/tasks/move")
    public Map<String, Object> moveTask(@RequestBody Map<String, String> body) {
        String taskNo   = require(body, "taskNo");
        String fromCode = toInternal(require(body, "fromCode"));
        String toCode   = toInternal(require(body, "toCode"));
        // maxHeight 可选：移库最大堆高，未传则 null
        return externalize(wmsTaskService.processDirectionTask("MOVE", taskNo, fromCode, toCode,
                parseMaxHeight(body.get("maxHeight")), DEFAULT_PRIORITY, TaskSource.WMS));
    }

    // ==================== LIFO 倒库链任务接口（P2） ====================

    /**
     * LIFO 出库：WMS 只传最终动作，WCS 自动拆解倒库链。
     *
     * <pre>
     * { "taskNo": "...", "fromCode": "地堆栈位", "toCode": "发货位库位码" }
     * { "taskNo": "...", "fromCode": "地堆栈位", "toStackCode": "发货位栈编码" }
     * </pre>
     *
     * 目标二选一：toCode 为精确发货位；toStackCode 时由 WCS 在目标栈内选最外空位
     * （发货位同为地堆堆放时使用）。响应额外携带 chainNo / totalSteps。
     */
    @PostMapping("/tasks/lifo/outbound")
    public Map<String, Object> lifoOutboundTask(@RequestBody Map<String, String> body) {
        String taskNo   = require(body, "taskNo");
        String fromCode = toInternal(require(body, "fromCode"));
        String toCode   = optionalCode(body.get("toCode"));
        if (toCode == null) {
            toCode = toInternal(require(body, "toStackCode"));
        }
        return externalize(wmsTaskService.processLifoTask("LIFO_OUTBOUND", taskNo, fromCode, toCode));
    }

    /**
     * LIFO 移库：源端解阻 → 目标栈最外空位。
     *
     * <pre>
     * { "taskNo": "...", "fromCode": "源栈位", "toStackCode": "目标栈编码" }
     * </pre>
     */
    @PostMapping("/tasks/lifo/move")
    public Map<String, Object> lifoMoveTask(@RequestBody Map<String, String> body) {
        String taskNo      = require(body, "taskNo");
        String fromCode    = toInternal(require(body, "fromCode"));
        String toStackCode = toInternal(require(body, "toStackCode"));
        return externalize(wmsTaskService.processLifoTask("LIFO_MOVE", taskNo, fromCode, toStackCode));
    }

    /**
     * LIFO 入库：目标栈最外 FREE 空位（不允许插入已有支架内侧）。
     *
     * <pre>
     * { "taskNo": "...", "fromCode": "来源位", "toStackCode": "目标栈编码" }
     * </pre>
     */
    @PostMapping("/tasks/lifo/inbound")
    public Map<String, Object> lifoInboundTask(@RequestBody Map<String, String> body) {
        String taskNo      = require(body, "taskNo");
        String fromCode    = toInternal(require(body, "fromCode"));
        String toStackCode = toInternal(require(body, "toStackCode"));
        return externalize(wmsTaskService.processLifoTask("LIFO_INBOUND", taskNo, fromCode, toStackCode));
    }

    /**
     * LIFO 批量出库：同源栈多个目标位一次解阻（遮挡位只倒出 / 回迁各一次）。
     *
     * <pre>
     * { "taskNo": "...", "fromCodes": ["栈位1","栈位2",...], "toStackCode": "发货位栈编码" }
     * { "taskNo": "...", "fromCodes": ["栈位1","栈位2",...], "toCode": "精确发货位" }
     * </pre>
     *
     * <p>与单源位 {@code /tasks/lifo/outbound} 的区别：逐支架建单时同栈遮挡位会被每个目标各倒出
     * 一次，本接口只做一轮解阻。响应携带 chainNo / totalSteps / sourceCount。</p>
     */
    @PostMapping("/tasks/lifo/outbound/batch")
    public Map<String, Object> lifoOutboundBatch(@RequestBody Map<String, Object> body) {
        String taskNo = requireBatch(body, "taskNo");
        List<String> fromCodes = toInternalList(body.get("fromCodes"));
        Object toObj = body.get("toCode") != null ? body.get("toCode") : body.get("toStackCode");
        String toCode = toInternal(String.valueOf(toObj));
        return externalize(wmsTaskService.processLifoBatch("LIFO_OUTBOUND", taskNo, fromCodes,
                Collections.singletonList(toCode)));
    }

    /**
     * LIFO 批量入库：同源栈多个来源位一次解阻。
     *
     * <pre>
     * { "taskNo": "...", "fromCodes": ["来源位1","来源位2",...], "toStackCodes": ["目标栈1","目标栈2"] }
     * { "taskNo": "...", "fromCodes": ["来源位1","来源位2",...], "toStackCode": "统一目标栈" }
     * </pre>
     */
    @PostMapping("/tasks/lifo/inbound/batch")
    public Map<String, Object> lifoInboundBatch(@RequestBody Map<String, Object> body) {
        String taskNo = requireBatch(body, "taskNo");
        List<String> fromCodes = toInternalList(body.get("fromCodes"));
        List<String> toStackCodes = new ArrayList<>();
        if (body.get("toStackCodes") != null) {
            for (String raw : rawStringList(body.get("toStackCodes"))) {
                toStackCodes.add(toInternal(raw));
            }
        } else {
            toStackCodes.add(toInternal(requireBatch(body, "toStackCode")));
        }
        return externalize(wmsTaskService.processLifoBatch("LIFO_INBOUND", taskNo, fromCodes, toStackCodes));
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
        String fromCode = toInternal(require(body, "fromCode"));
        String toCode   = toInternal(require(body, "toCode"));
        String robotId  = require(body, "robotId");
        return externalize(wmsTaskService.processP2P(taskNo, fromCode, toCode, robotId));
    }

    @PostMapping("/tasks/cancel")
    public Map<String, Object> cancelTask(@RequestBody Map<String, String> body) {
        String taskNo = require(body, "taskNo");
        return wmsTaskService.cancelTask(taskNo);
    }

    // ==================== 库位占用查询（对账巡检用，只读） ====================

    /**
     * 按 LIFO 栈查询该栈全部库位的占用集合（B 方案：WMS 侧占用对账巡检的只读入口）。
     *
     * <p>用途：WMS 侧定期按 stackCode 拉取 WCS 的库位占用状态，与其自身台账（支架所在库位推算）
     * 比对，发现账实不一致时告警。本接口不修改任何状态，也无需新增持久化。</p>
     *
     * <p>注意：WCS 仅在库位处于 {@code HAS_RACK_GOODS} 时记录 {@code palletCode}，空架
     * {@code HAS_RACK} 不记录支架码——因此本接口可用于「占用与否」的对账，不能用于支架身份比对
     * （身份级对账由任务终态的 locationChanges 清单保证）。</p>
     *
     * @param body 可选 {@code stackCode}：传入只返回该栈；不传返回所有 LIFO 栈（stack_code 非空的库位），
     *             便于 WMS 一次拉全量做整体对账
     * @return 库位列表：{code(外部码), state, palletCode, depthIndex, stackCode, zoneType}
     */
    @PostMapping("/positions/occupancy")
    public Map<String, Object> positionOccupancy(@RequestBody(required = false) Map<String, String> body) {
        String stackCode = body == null ? null : body.get("stackCode");
        boolean stackFilter = stackCode != null && !stackCode.trim().isEmpty();
        List<Map<String, Object>> positions = new ArrayList<>();
        for (Position p : positionService.getAllPositions().values()) {
            if (p.getStackCode() == null || p.getStackCode().isEmpty()) {
                continue;
            }
            if (stackFilter && !stackCode.equals(p.getStackCode())) {
                continue;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", toExternal(p.getPositionCode()));
            m.put("state", p.getState().name());
            m.put("palletCode", p.getPalletCode());
            m.put("depthIndex", p.getDepthIndex());
            m.put("stackCode", p.getStackCode());
            m.put("zoneType", p.getZoneType() != null ? p.getZoneType().name() : null);
            positions.add(m);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("stackCode", stackFilter ? stackCode : null);
        result.put("count", positions.size());
        result.put("positions", positions);
        return result;
    }

    // ==================== 工具方法 ====================

    /** WMS 外部编码 → WCS 内部库位码（未配置映射时原样返回） */
    private String toInternal(String externalCode) {
        return mappingProvider.toInternalOrDefault(LocationCodeMappingProvider.SYSTEM_WMS, externalCode);
    }

    /** WCS 内部库位码 → WMS 外部编码（未配置映射时原样返回） */
    private String toExternal(String locationCode) {
        return mappingProvider.toExternalOrDefault(LocationCodeMappingProvider.SYSTEM_WMS, locationCode);
    }

    /** 可选编码字段：空串按未传处理，其余转内部码 */
    private String optionalCode(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        return toInternal(raw);
    }

    /** 建单响应里的 fromCode / toCode 是内部码，回给 WMS 前转回外部码 */
    private Map<String, Object> externalize(Map<String, Object> result) {
        if (result == null) {
            return result;
        }
        Object from = result.get("fromCode");
        if (from instanceof String && !((String) from).isEmpty()) {
            result.put("fromCode", toExternal((String) from));
        }
        Object to = result.get("toCode");
        if (to instanceof String && !((String) to).isEmpty()) {
            result.put("toCode", toExternal((String) to));
        }
        return result;
    }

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

    /** 解析可选的 priority 参数（蓄单池编排优先级，数值越小越优先），未传或为空返回默认 99 */
    private static int parsePriority(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return DEFAULT_PRIORITY;
        }
        try {
            int priority = Integer.parseInt(raw.trim());
            if (priority < 0 || priority > 999) {
                throw new IllegalArgumentException("priority 必须为 0~999 的整数: " + raw);
            }
            return priority;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("priority 必须为整数: " + raw);
        }
    }

    private static String require(Map<String, String> body, String key) {
        String val = body.get(key);
        if (val == null || val.isEmpty())
            throw new IllegalArgumentException("缺少必要字段: " + key);
        return val;
    }

    /** 批量接口用：请求体为 Map&lt;String,Object&gt; 时的必填校验 */
    private static String requireBatch(Map<String, Object> body, String key) {
        Object val = body.get(key);
        if (val == null || String.valueOf(val).isEmpty())
            throw new IllegalArgumentException("缺少必要字段: " + key);
        return String.valueOf(val);
    }

    /** 把请求体里的字符串数组转成 List（兼容 String / List 两种写法） */
    private static List<String> rawStringList(Object raw) {
        List<String> list = new ArrayList<>();
        if (raw == null) {
            return list;
        }
        if (raw instanceof Collection) {
            for (Object item : (Collection<?>) raw) {
                if (item != null && !String.valueOf(item).trim().isEmpty()) {
                    list.add(String.valueOf(item).trim());
                }
            }
        } else {
            String s = String.valueOf(raw).trim();
            if (!s.isEmpty()) {
                list.add(s);
            }
        }
        return list;
    }

    /** 批量接口用：外部库位码数组 → 内部码数组（空列表直接报错，避免下游空指针） */
    private List<String> toInternalList(Object raw) {
        List<String> rawList = rawStringList(raw);
        if (rawList.isEmpty()) {
            throw new IllegalArgumentException("缺少必要字段: fromCodes（非空数组）");
        }
        List<String> list = new ArrayList<>(rawList.size());
        for (String code : rawList) {
            list.add(toInternal(code));
        }
        return list;
    }
}
