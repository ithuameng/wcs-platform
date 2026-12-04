package com.warehouse.wcs.controller;

import com.warehouse.wcs.model.AisleDockConfig;
import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.ZoneType;
import com.warehouse.wcs.service.config.AisleDockConfigService;
import com.warehouse.wcs.service.position.PositionService;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 巷道指定接驳位配置 REST API
 *
 * 路径前缀：/api/aisle-dock-config
 */
@RestController
@RequestMapping("/api/aisle-dock-config")
public class AisleDockConfigController {

    private final AisleDockConfigService service;
    private final PositionService positionService;

    public AisleDockConfigController(AisleDockConfigService service, PositionService positionService) {
        this.service = service;
        this.positionService = positionService;
    }

    /**
     * 获取所有巷道接驳位配置列表
     */
    @GetMapping("/list")
    public Map<String, Object> list() {
        List<AisleDockConfig> configs = service.listAll();
        List<Map<String, Object>> data = new ArrayList<>();
        for (AisleDockConfig c : configs) {
            data.add(toMap(c));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", data);
        return result;
    }

    /**
     * 获取指定巷道的配置
     */
    @GetMapping("/{aisleCode}")
    public Map<String, Object> getByAisle(@PathVariable String aisleCode) {
        AisleDockConfig config = service.getByAisle(aisleCode);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", toMap(config));
        return result;
    }

    /**
     * 获取所有可用的 DOCK 接驳位（按巷道分组）。
     * 供前端配置页面使用，展示每个巷道下有哪些接驳位可选。
     */
    @GetMapping("/available-docks")
    public Map<String, Object> getAvailableDocks() {
        Map<String, Position> all = positionService.getAllPositions();
        // 按巷道分组：aisleCode → [{code, state}, ...]
        Map<String, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
        for (Position pos : all.values()) {
            if (pos.getZoneType() != ZoneType.DOCK) continue;
            // 无巷道的接驳位归一为空串分组键：TreeMap 不接受 null key，且前端以 "" 显示"无巷道"
            String aisle = pos.getAisleCode() == null ? "" : pos.getAisleCode();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", pos.getPositionCode());
            item.put("state", pos.getState().name());
            item.put("rowNo", pos.getRowNo());
            item.put("columnNo", pos.getColumnNo());
            item.put("layerNo", pos.getLayerNo());
            grouped.computeIfAbsent(aisle, k -> new ArrayList<>()).add(item);
        }
        // 同巷道的接驳位按排、列自然排序
        grouped.forEach((aisle, list) -> list.sort(Comparator.comparing((Map<String, Object> m) -> (Integer) m.get("rowNo"), Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing((Map<String, Object> m) -> (Integer) m.get("columnNo"), Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing((Map<String, Object> m) -> (Integer) m.get("layerNo"), Comparator.nullsLast(Comparator.naturalOrder()))));
        // 按巷道编码排序
        TreeMap<String, List<Map<String, Object>>> sorted = new TreeMap<>(grouped);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", sorted);
        return result;
    }

    /**
     * 获取所有已配置的巷道编码
     */
    @GetMapping("/configured-aisles")
    public Map<String, Object> getConfiguredAisles() {
        Set<String> aisles = service.getConfiguredAisles();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", aisles);
        return result;
    }

    /**
     * 保存配置（支持新增和更新）
     */
    @PostMapping("/save")
    public Map<String, Object> save(@RequestBody Map<String, Object> body) {
        String aisleCode = (String) body.get("aisleCode");
        Boolean inboundEnabled = (Boolean) body.getOrDefault("inboundEnabled", false);
        Boolean outboundEnabled = (Boolean) body.getOrDefault("outboundEnabled", false);

        @SuppressWarnings("unchecked")
        List<String> inboundCodes = (List<String>) body.get("inboundDockCodes");
        @SuppressWarnings("unchecked")
        List<String> outboundCodes = (List<String>) body.get("outboundDockCodes");

        // 排级配置：{ "1": ["DOCK_A01_1", "DOCK_A01_2"], "2": ["DOCK_A01_3"] }
        @SuppressWarnings("unchecked")
        Map<String, List<String>> inboundByRowRaw = (Map<String, List<String>>) body.get("inboundDockCodesByRow");
        @SuppressWarnings("unchecked")
        Map<String, List<String>> outboundByRowRaw = (Map<String, List<String>>) body.get("outboundDockCodesByRow");

        // 转换为 Map<Integer, Set<String>>
        Map<Integer, Set<String>> inboundByRow = parseRowConfig(inboundByRowRaw);
        Map<Integer, Set<String>> outboundByRow = parseRowConfig(outboundByRowRaw);

        AisleDockConfig config = AisleDockConfig.builder()
                .aisleCode(aisleCode)
                .inboundEnabled(Boolean.TRUE.equals(inboundEnabled))
                .inboundDockCodes(inboundCodes != null ? new LinkedHashSet<>(inboundCodes) : Collections.emptySet())
                .outboundEnabled(Boolean.TRUE.equals(outboundEnabled))
                .outboundDockCodes(outboundCodes != null ? new LinkedHashSet<>(outboundCodes) : Collections.emptySet())
                .inboundDockCodesByRow(inboundByRow)
                .outboundDockCodesByRow(outboundByRow)
                .build();

        AisleDockConfig saved = service.save(config);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("data", toMap(saved));
        result.put("message", "保存成功");
        return result;
    }

    /**
     * 删除指定巷道的配置
     */
    @PostMapping("/delete/{aisleCode}")
    public Map<String, Object> delete(@PathVariable String aisleCode) {
        boolean ok = service.delete(aisleCode);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", ok);
        result.put("message", ok ? "删除成功" : "配置不存在");
        return result;
    }

    /**
     * 刷新缓存（从数据库重新加载）
     */
    @PostMapping("/reload")
    public Map<String, Object> reload() {
        service.reloadCache();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("message", "缓存已刷新");
        return result;
    }

    // ==================== 工具方法 ====================

    private Map<String, Object> toMap(AisleDockConfig config) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("aisleCode", config.getAisleCode());
        map.put("inboundEnabled", config.isInboundEnabled());
        map.put("inboundDockCodes", new ArrayList<>(config.getInboundDockCodes()));
        map.put("inboundActive", config.isInboundActive());
        map.put("outboundEnabled", config.isOutboundEnabled());
        map.put("outboundDockCodes", new ArrayList<>(config.getOutboundDockCodes()));
        map.put("outboundActive", config.isOutboundActive());
        // 排级配置（级别按方向独立：入库排级 + 出库巷道级 是合法组合）
        map.put("hasRowLevelConfig", config.hasRowLevelConfig());
        map.put("inboundRowLevel", config.hasInboundRowLevelConfig());
        map.put("outboundRowLevel", config.hasOutboundRowLevelConfig());
        map.put("inboundDockCodesByRow", convertRowConfigForApi(config.getInboundDockCodesByRow()));
        map.put("outboundDockCodesByRow", convertRowConfigForApi(config.getOutboundDockCodesByRow()));
        return map;
    }

    /**
     * Map<Integer, Set<String>> → JSON 兼容格式 Map<String, List<String>>
     */
    private Map<String, List<String>> convertRowConfigForApi(Map<Integer, Set<String>> rowConfig) {
        if (rowConfig == null || rowConfig.isEmpty()) return Collections.emptyMap();
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (Map.Entry<Integer, Set<String>> entry : rowConfig.entrySet()) {
            result.put(String.valueOf(entry.getKey()), new ArrayList<>(entry.getValue()));
        }
        return result;
    }

    /**
     * 前端传的 { "1": [...] } → Map<Integer, Set<String>>
     */
    private Map<Integer, Set<String>> parseRowConfig(Map<String, List<String>> raw) {
        if (raw == null || raw.isEmpty()) return Collections.emptyMap();
        Map<Integer, Set<String>> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : raw.entrySet()) {
            try {
                Integer rowNo = Integer.parseInt(entry.getKey());
                List<String> codes = entry.getValue();
                result.put(rowNo, codes != null ? new LinkedHashSet<>(codes) : Collections.emptySet());
            } catch (NumberFormatException ignored) {
                // ignore invalid keys
            }
        }
        return result;
    }
}
